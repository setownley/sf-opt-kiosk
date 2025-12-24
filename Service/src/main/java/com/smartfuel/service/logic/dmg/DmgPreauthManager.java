package com.smartfuel.service.logic.dmg;

import android.content.Context;

import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.OPTService;
import com.smartfuel.service.logger.Log;
import com.smartfuel.service.models.forecourt.GradePrice;
import com.smartfuel.service.models.forecourt.GradePrices;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.repository.ITransactionRepository;
import com.smartfuel.service.security.SecureConfigStore;
import com.smartfuel.service.sqlite.models.DmgPayment;
import com.smartfuel.service.sqlite.models.Transaction;
import com.smartfuel.service.sqlite.models.FuelTransaction;
import com.smartfuel.service.models.transaction.DmgCardAcquirerData;

import android.util.Base64;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.Semaphore;


import au.com.dmg.fusion.SaleToPOI;
import au.com.dmg.fusion.client.FusionClient;
import au.com.dmg.fusion.data.ErrorCondition;
import au.com.dmg.fusion.data.MessageCategory;
import au.com.dmg.fusion.data.PaymentType;
import au.com.dmg.fusion.response.Response;
import au.com.dmg.fusion.data.TerminalEnvironment;
import au.com.dmg.fusion.exception.FusionException;
import au.com.dmg.fusion.request.SaleTerminalData;
import au.com.dmg.fusion.request.aborttransactionrequest.AbortTransactionRequest;
import au.com.dmg.fusion.request.loginrequest.LoginRequest;
import au.com.dmg.fusion.request.loginrequest.SaleSoftware;
import au.com.dmg.fusion.request.paymentrequest.AmountsReq;
import au.com.dmg.fusion.request.paymentrequest.PaymentData;
import au.com.dmg.fusion.request.paymentrequest.PaymentRequest;
import au.com.dmg.fusion.request.paymentrequest.PaymentTransaction;
import au.com.dmg.fusion.request.paymentrequest.SaleData;
import au.com.dmg.fusion.request.paymentrequest.SaleItem;
import au.com.dmg.fusion.request.paymentrequest.SaleTransactionID;
import au.com.dmg.fusion.request.transactionstatusrequest.MessageReference;
import au.com.dmg.fusion.request.transactionstatusrequest.TransactionStatusRequest;
import au.com.dmg.fusion.request.SaleToPOIRequest;
import au.com.dmg.fusion.request.displayrequest.DisplayRequest;
import au.com.dmg.fusion.MessageHeader;

import au.com.dmg.fusion.response.SaleToPOIResponse;

import au.com.dmg.fusion.response.paymentresponse.PaymentResponse;
import au.com.dmg.fusion.response.paymentresponse.PaymentResult;
import au.com.dmg.fusion.response.TransactionStatusResponse;
import au.com.dmg.fusion.util.MessageHeaderUtil;

import au.com.dmg.fusion.response.ResponseResult;
import au.com.dmg.fusion.data.UnitOfMeasure;
import au.com.dmg.fusion.data.EntryMode;
import au.com.dmg.fusion.request.paymentrequest.PaymentInstrumentData;
import au.com.dmg.fusion.request.paymentrequest.carddata.CardData;
import au.com.dmg.fusion.request.paymentrequest.carddata.PaymentToken;
import au.com.dmg.fusion.request.paymentrequest.OriginalPOITransaction;
import au.com.dmg.fusion.request.paymentrequest.POITransactionID;
import au.com.dmg.fusion.request.paymentrequest.CustomField;
import au.com.dmg.fusion.data.CustomFieldType;
import au.com.dmg.fusion.request.reversalrequest.ReversalRequest;
import au.com.dmg.fusion.response.reversalresponse.ReversalResponse;
import au.com.dmg.fusion.data.ReversalReason;

/**
 * DMG Fusion Cloud Pre-Authorisation (FirstReservation) implementation.
 *
 * Spec: sf-spec/opt/SF-39_DMG_integration.md
 *   - "Android SDK mapping (kiosk app)" → Pre‑authorisation
 *   - "Persistence and recovery hooks (txn_in_progress)"
 *   - "Power failure and crash recovery (Fusion Cloud)"
 *
 * DMG Docs:
 *   - Getting started: https://datameshgroup.github.io/fusion/docs/getting-started#pre-authorisation
 *   - Payment API: https://datameshgroup.github.io/fusion/docs/api-reference/fusion-cloud#payment
 *   - Error handling: https://datameshgroup.github.io/fusion/docs/api-reference/fusion-cloud#error-handling
     *
     * How it works (summary):
     * - startPreauth(pumpNo, gradeId, amountCents) builds FirstReservation PaymentRequest
     * - Persists idempotency flags (dmg.txn.*) with ServiceID, then sends the request
     * - Listens for PaymentResponse; on timeout/exception runs transactionStatusLoop(serviceId)
     * - On success: persists token, POITransactionID (id+timestamp), authorized_amount; clears in_progress; calls OPTService.onDmgPreauthApproved
     * - Abort path: AbortTransactionRequest followed by status reconciliation
     *
     * Persistence keys used:
     * - dmg.txn.in_progress, dmg.txn.op, dmg.txn.service_id, dmg.txn.sale_txn_id, dmg.txn.sale_ref_id, dmg.txn.pump_no, dmg.txn.amount
     * - dmg.txn.token_value, dmg.txn.poi_transaction_id, dmg.txn.poi_transaction_ts, dmg.txn.authorized_amount
     *
     * Fuel mapping:
     * - SaleItem.productCode = secureStore.decryptString("product_code.FG_XX") for selected grade; fallback FG_XX/gradeId
     * - SaleItem.CustomFields[{ Key="FuelProductCodeShellCard", Type="String", Value=secureStore.decryptString("dmg.fuelcode.FG_XX") }] when configured
     *
     * UI flow hooks: IServiceEvents.cardTransactionInProgress/Declined and OPTService.onDmgPreauthApproved

 */
public class DmgPreauthManager {

    private final Context context;
    private final IConfigurationRepository configRepo;
    // Updated: allow swapping UI callback target when activity rebinds
    private volatile IServiceEvents serviceEvents;
    private final SecureConfigStore secureStore;
    private final IDmgPaymentRepository dmgRepo;
    private final java.util.concurrent.Executor executor;

    // Last generated SaleReferenceID (UUID) for the in-flight preauth, stored so we can persist it in DmgPayment
    private volatile String lastGeneratedSaleReferenceId;

    // Max attempts override for transactionStatusLoop (thread-local for safety)
    private final ThreadLocal<Integer> statusMaxAttempts = new ThreadLocal<>();

    // Optional override to reuse a single FusionClient (thread-local)
    private final ThreadLocal<FusionClient> clientOverride = new ThreadLocal<>();

    // Cross-thread abort signal so UI cancel can be handled by the in-flight op using the SAME client
    private final AtomicBoolean abortRequested = new AtomicBoolean(false);
    private final AtomicReference<String> abortReasonRef = new AtomicReference<>("User Cancelled");

    // Ensure we only schedule one background Abort+Status loop per in-flight transaction
    private final AtomicBoolean abortLoopScheduled = new AtomicBoolean(false);

    // Serialize all DMG conversations to a single lane per POIID
    private final Semaphore dmgOperationLock = new Semaphore(1);

    // Simple flag to mirror DMG spec txn_in_progress in local persistent storage
    private void setTxnInProgress(boolean inProgress) {
        try { putCfg("dmg.txn.in_progress", inProgress ? "true" : "false"); } catch (Throwable ignored) {}
    }

    // Convenience helpers to persist and load the last DMG txn metadata for startup recovery
    private void setTxnMeta(String op, String serviceId, String saleTxnId, String saleRefId, String pumpNo, Long amountCents) {
        try { if (op != null) putCfg("dmg.txn.op", op); } catch (Throwable ignored) {}
        try { if (serviceId != null) putCfg("dmg.txn.service_id", serviceId); } catch (Throwable ignored) {}
        try { if (saleTxnId != null) putCfg("dmg.txn.sale_txn_id", saleTxnId); } catch (Throwable ignored) {}
        try { if (saleRefId != null) putCfg("dmg.txn.sale_ref_id", saleRefId); } catch (Throwable ignored) {}
        try { if (pumpNo != null) putCfg("dmg.txn.pump_no", pumpNo); } catch (Throwable ignored) {}
        try { if (amountCents != null) putCfg("dmg.txn.amount", String.valueOf(amountCents)); } catch (Throwable ignored) {}
    }

    private String getTxnServiceId() {
        try { return getCfg("dmg.txn.service_id"); } catch (Throwable ignored) { return null; }
    }

    private String getTxnOp() {
        try { return getCfg("dmg.txn.op"); } catch (Throwable ignored) { return null; }
    }


    // Overload to allow custom max attempts (e.g., 9 → 90s) for power failure handling
    public void transactionStatusLoop(String serviceId, int maxAttempts) throws FusionException {
        try { statusMaxAttempts.set(maxAttempts); transactionStatusLoop(serviceId); }
        finally { statusMaxAttempts.remove(); }
    }

    public DmgPreauthManager(Context context,
                             IConfigurationRepository configRepo,
                             IServiceEvents serviceEvents,
                             SecureConfigStore secureStore,
                             IDmgPaymentRepository dmgRepo) {
        this(context, configRepo, serviceEvents, secureStore, dmgRepo, runnable -> new Thread(runnable).start());
    }

    public DmgPreauthManager(Context context,
                             IConfigurationRepository configRepo,
                             IServiceEvents serviceEvents,
                             SecureConfigStore secureStore,
                             IDmgPaymentRepository dmgRepo,
                             java.util.concurrent.Executor executor) {
        this.context = context;
        this.configRepo = configRepo;
        this.serviceEvents = serviceEvents;
        this.secureStore = secureStore;
        this.dmgRepo = dmgRepo;
        this.executor = (executor != null) ? executor : (r -> new Thread(r).start());
    }

    // Allow OPTService to refresh the callback target when a new Activity registers
    public void setServiceEvents(IServiceEvents serviceEvents) {
        this.serviceEvents = serviceEvents;
    }

    private boolean isTestEnv() {
        try {
            String env = getCfg("dmg.environment.current");
            if (env == null || env.isEmpty()) env = getCfg("dmg.environment");
            return env != null && (env.equalsIgnoreCase("Test") || env.equalsIgnoreCase("Sandbox") || env.equalsIgnoreCase("Dev"));
        } catch (Exception e) {
            Log.w("DMGEnv", e);
            return true;
        }
    }

    private String getCfg(String name) { try { return configRepo.getConfigurationByName(name) != null ? configRepo.getConfigurationByName(name).getValue() : null; } catch (Exception e){ return null; } }
    private void putCfg(String name, String value) { try { configRepo.addConfiguration(new com.smartfuel.service.sqlite.models.Configuration(name, value)); } catch (Exception e) { Log.w("DmgPreauthManager", e);} }

	    private DmgCredentials loadCredentials() throws Exception {

	        String saleId = secureStore.decryptString("dmg.sale_id");
	        String poiId = secureStore.decryptString("dmg.poi_id");
	        String kek = secureStore.decryptString("dmg.kek");

	        // Workaround for devices where AndroidKeyStore is unavailable or wiped:
	        // fall back to plain config values when secure storage returns null/empty.
	        if (saleId == null || saleId.isEmpty()) {
	            String plainSale = getCfg("dmg.sale_id");
	            if (plainSale != null && !plainSale.isEmpty()) {
	                saleId = plainSale;
	            }
	        }
	        if (poiId == null || poiId.isEmpty()) {
	            String plainPoi = getCfg("dmg.poi_id");
	            if (plainPoi != null && !plainPoi.isEmpty()) {
	                poiId = plainPoi;
	            }
	        }
	        if (kek == null || kek.isEmpty()) {
	            String plainKek = getCfg("dmg.kek");
	            if (plainKek != null && !plainKek.isEmpty()) {
	                kek = plainKek;
	            }
	        }
	        return new DmgCredentials(saleId, poiId, kek, isTestEnv());
	    }
    // Create a FusionClient and send Login best-effort (ignore failures); returns the client regardless
    private FusionClient createAndLoginBestEffort() throws Exception {
        DmgCredentials creds = loadCredentials();
        FusionClient client = DmgFusionClientFactory.create(creds);
        try {
            LoginRequest login = buildLoginRequest();
            // Debug: log any operator-related fields present on LoginRequest
            try {
                java.lang.reflect.Method[] ms = login.getClass().getMethods();
                for (java.lang.reflect.Method m : ms) {
                    String n = m.getName();
                    if (n != null) {
                        String ln = n.toLowerCase();
                        if (ln.startsWith("get") && (ln.contains("operator") || ln.contains("cashier") || ln.contains("clerk"))) {
                            try { Object v = m.invoke(login); Log.i("DMG", "Login." + n + "=" + String.valueOf(v)); } catch (Throwable ignored) {}
                        }
                    }
                }
            } catch (Throwable ignored) {}
            String loginServiceId = MessageHeaderUtil.generateServiceID();
            client.sendMessage(login, loginServiceId);
            // Best-effort wait for LoginResponse and handle Display/Input during this window
            long deadline = System.currentTimeMillis() + 10_000L; // up to 10s
            while (System.currentTimeMillis() < deadline) {
                try {
                    SaleToPOI m = client.readMessage();
                    if (m == null) continue;
                    deadline = System.currentTimeMillis() + 10_000L;
                    try { if (handleDisplayIfAny(m, client)) { continue; } } catch (Throwable ignored) {}
                    try { if (handleInputIfAny(m, client)) { continue; } } catch (Throwable ignored) {}
                    if (m instanceof SaleToPOIResponse) {
                        SaleToPOIResponse s2pr = (SaleToPOIResponse) m;
                        Object lr = null; try { lr = s2pr.getLoginResponse(); } catch (Throwable ignored) {}
                        if (lr != null) { try { Log.i("DMG-Login", "LoginResponse received"); } catch (Throwable ignored) {} break; }
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            Log.w("DMG-Login", t);
        }
        return client;
    }
    // Public helper to perform a best-effort Login on service startup
    // Note: we no longer send an explicit Logout here; logoutExplicit() is reserved
    // for service shutdown (OPTService.onDestroy). This avoids overlapping
    // Login/Logout sequences on cold start while still validating credentials.
    public void ensureLoggedInOnStartup() {
        try {
            executor.execute(() -> {
                try {
                    Log.i("DMG", "Attempting Login on startup (ensureLoggedInOnStartup)");
                    createAndLoginBestEffort();
                } catch (Throwable t) {
                    Log.w("DMG-Login", t);
                }
            });
        } catch (Throwable t) {
            Log.w("DMG-Login", t);
        }
    }


    /**
     * Resolve DMG FuelProductCode for a POS grade ID using secure config mapping.
     * Falls back to "FUEL" when unavailable.
     */
    private String getFuelProductCodeForGrade(String gradeId) {
        try {
            if (gradeId == null || gradeId.isEmpty()) return "FUEL";
            String digits = gradeId.replaceAll("[^0-9]", "");
            if (digits.isEmpty()) return "FUEL";
            int n = Integer.parseInt(digits);
            String key = String.format("dmg.fuelcode.FG_%02d", n);
            String code = secureStore.decryptString(key);
            return (code == null || code.isEmpty()) ? "FUEL" : code;
        } catch (Exception e) {
            return "FUEL";
        }
    }
    /**
     * Resolve Shell Card specific fuel code for CustomFields from config (dmg.fuelcode.FG_xx).
     * Currently uses the same mapping as getFuelProductCodeForGrade.
     */
    private String getShellCardFuelCodeForGrade(String gradeId) {
        return getFuelProductCodeForGrade(gradeId);
    }

    /**
     * Resolve local system ProductCode for a POS grade ID from config (FG_xx).
     * ProductCode is the product description from POSMaster (e.g., "Premium 98", "Diesel").
     * Falls back to FG_XX or gradeId when unavailable.
     */
    private String getLocalProductCodeForGrade(String gradeId) {
        try {
            if (gradeId == null || gradeId.isEmpty()) return gradeId;
            String digits = gradeId.replaceAll("[^0-9]", "");
            String key;
            if (!digits.isEmpty()) {
                key = String.format("FG_%02d", Integer.parseInt(digits));
            } else {
                key = gradeId; // last resort — attempt direct lookup
            }
            // Try configRepo (plain storage) - this is where POSMaster stores FG_XX product descriptions
            try {
                com.smartfuel.service.sqlite.models.Configuration cfg = configRepo.getConfigurationByName(key);
                if (cfg != null && cfg.getValue() != null && !cfg.getValue().isEmpty()) {
                    return cfg.getValue();
                }
            } catch (Throwable ignored) {}
            // Fallback to secureStore (encrypted) in case it's stored there
            String code = secureStore.decryptString(key);
            if (code != null && !code.isEmpty()) return code;
            // Last resort: return FG_XX format
            if (!digits.isEmpty()) return String.format("FG_%02d", Integer.parseInt(digits));
            return gradeId;
        } catch (Exception e) {
            return gradeId;
        }
    }
    /**
     * Resolve unit price (dollars per litre) for the given grade using the current
     * forecourt configuration exposed by OPTService.
     *
     * Controllers expose GradePrice.Price in different units (cents-per-litre vs dollars-per-litre).
     * We normalise using a simple heuristic:
     *   - If Price > 20, assume it's cents-per-litre (e.g. 150.0 = 150.0 c/L → $1.50/L)
     *   - Otherwise, assume it's already dollars-per-litre.
     *
     * Returns null if context is not an OPTService or no matching grade/price is available.
     */
    private BigDecimal getUnitPricePerLitreForGrade(String gradeId) {
        try {
            if (!(context instanceof OPTService)) return null;
            OPTService svc = (OPTService) context;
            GradePrices grades = svc.getConfiguredGradePrices();
            if (grades == null || grades.getGradePrices() == null) return null;

            for (GradePrice gp : grades.getGradePrices()) {
                if (gradeId != null && gradeId.equals(gp.getId())) {
                    Float p = gp.getPrice();
                    if (p == null) return null;

                    // Use String constructor to avoid binary float rounding artefacts.
                    BigDecimal raw = new BigDecimal(Float.toString(p));
                    // Heuristic: values larger than 20 are treated as cents-per-litre.
                    if (raw.compareTo(new BigDecimal("20")) > 0) {
                        // 150.0 c/L → 1.50 $/L
                        return raw.movePointLeft(2);
                    }
                    // Otherwise assume already $/L.
                    return raw;
                }
            }
        } catch (Throwable t) {
            Log.w("DMG-PreAuthPrice", t);
        }
        return null;
    }
    /**
     * Resolve display label for a POS fuel grade from POSMaster configuration (FG_XX).
     * Falls back to gradeId/FG_XX when not configured.
     */
    private String getGradeDisplayName(String gradeId) {
        try {
            if (gradeId == null || gradeId.isEmpty()) return gradeId;
            String digits = gradeId.replaceAll("[^0-9]", "");
            String key;
            if (!digits.isEmpty()) {
                key = String.format("FG_%02d", Integer.parseInt(digits));
            } else {
                key = gradeId; // last resort — attempt direct lookup
            }
            try {
                com.smartfuel.service.sqlite.models.Configuration cfg = configRepo.getConfigurationByName(key);
                if (cfg != null && cfg.getValue() != null && !cfg.getValue().isEmpty()) {
                    return cfg.getValue();
                }
            } catch (Throwable ignored) {}
            if (!digits.isEmpty()) return String.format("FG_%02d", Integer.parseInt(digits));
            return gradeId;
        } catch (Exception e) {
            return gradeId;
        }
    }


    /**
     * Add a DMG Fuel extension CustomField to the SaleItem.Builder using SDK 3.0.4 directly.
     * CustomField is used for fuel-specific data like FuelProductCodeShellCard.
     */
    private void tryAddCustomField(au.com.dmg.fusion.request.paymentrequest.SaleItem.Builder builder,
                                   String key, String typeStr, String value) {
        try {
            // Map string type to CustomFieldType enum
            CustomFieldType fieldType;
            switch (typeStr.toLowerCase()) {
                case "integer": fieldType = CustomFieldType.Integer; break;
                case "number": fieldType = CustomFieldType.Number; break;
                case "boolean": fieldType = CustomFieldType.Boolean; break;
                case "array": fieldType = CustomFieldType.Array; break;
                case "object": fieldType = CustomFieldType.Object; break;
                default: fieldType = CustomFieldType.String; break;
            }

            // Build CustomField using SDK 3.0.4
            CustomField customField = new CustomField.Builder()
                    .key(key)
                    .type(fieldType)
                    .value(value)
                    .build();

            // Attach to SaleItem.Builder
            builder.addCustomField(customField);
            Log.i("DMG-CF", "Added CustomField: key=" + key + ", type=" + fieldType + ", value=" + value);
        } catch (Throwable t) {
            Log.w("DMG-CF", "Failed to add CustomField: " + t.getMessage());
            Log.w("DMG-CF", t);
        }
    }
    // Helper container for POITransactionID
    private static class PoiTxn { final String id; final String ts; PoiTxn(String id, String ts){ this.id=id; this.ts=ts; } }

    // Safe reflection helpers (kept for fallback/utility where SDK doesn't expose getters)
    private Object tryCall(Object target, String method) { try { return target.getClass().getMethod(method).invoke(target); } catch (Throwable ignored) { return null; } }
    private Object tryCallAny(Object target, String... methods) { if (target==null) return null; for (String m : methods) { Object r = tryCall(target, m); if (r != null) return r; } return null; }
    private String toStringSafe(Object obj) { return obj != null ? obj.toString() : null; }

    // Extract POITransactionID from PaymentResponse using SDK 3.0.4 directly
    // POITransactionID is located in PaymentResponse.POIData.POITransactionID per DMG Fusion spec
    private PoiTxn extractPoiTxn(PaymentResponse paymentResponse, SaleToPOIResponse saleToPoiResponseOrNull, TransactionStatusResponse txnStatusResponseOrNull) {
        try {
            // Primary: PaymentResponse.POIData.POITransactionID using SDK directly
            if (paymentResponse != null) {
                Log.i("DMG-ExtractPOI", "Extracting POI from PaymentResponse using SDK");
                au.com.dmg.fusion.request.paymentrequest.POIData poiData = paymentResponse.getPoiData();
                if (poiData != null) {
                    POITransactionID poiTxn = poiData.getPOITransactionID();
                    if (poiTxn != null) {
                        String id = poiTxn.getTransactionID();
                        String ts = poiTxn.getTimestamp() != null ? poiTxn.getTimestamp().toString() : null;
                        if (id != null || ts != null) {
                            Log.i("DMG-ExtractPOI", "Extracted POI Transaction from PaymentResponse.POIData: id=" + id + ", ts=" + ts);
                            return new PoiTxn(id, ts);
                        }
                    }
                }
            }
            // Fallback: TransactionStatusResponse may contain the PaymentResponse in RepeatedResponseMessageBody
            if (txnStatusResponseOrNull != null) {
                try {
                    au.com.dmg.fusion.response.RepeatedMessageResponse rep = txnStatusResponseOrNull.getRepeatedMessageResponse();
                    if (rep != null) {
                        au.com.dmg.fusion.response.RepeatedResponseMessageBody body = rep.getRepeatedResponseMessageBody();
                        if (body != null) {
                            PaymentResponse pr = body.getPaymentResponse();
                            if (pr != null) {
                                au.com.dmg.fusion.request.paymentrequest.POIData poiData = pr.getPoiData();
                                if (poiData != null) {
                                    POITransactionID poiTxn = poiData.getPOITransactionID();
                                    if (poiTxn != null) {
                                        String id = poiTxn.getTransactionID();
                                        String ts = poiTxn.getTimestamp() != null ? poiTxn.getTimestamp().toString() : null;
                                        if (id != null || ts != null) {
                                            Log.i("DMG-ExtractPOI", "Extracted POI Transaction from TransactionStatusResponse.RepeatedResponseMessageBody.PaymentResponse: id=" + id + ", ts=" + ts);
                                            return new PoiTxn(id, ts);
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (Throwable t) { Log.w("DMG-ExtractPOI", "TransactionStatus fallback failed: " + t.getMessage()); }
            }
            // Note: SaleToPOIResponse.MessageHeader does NOT contain POITransactionID in SDK 3.0.4
            // The POITransactionID is in PaymentResponse.POIData, which we extract above
        } catch (Throwable t) { Log.w("DMG-POI-TXN", t); }
        return null;
    }

    private Integer toIntSafe(Object obj) {
        try {
            if (obj == null) return null;
            if (obj instanceof Number) return ((Number) obj).intValue();
            String s = obj.toString();
            if (s == null) return null;
            s = s.replaceAll("[^0-9-]", "");
            if (s.isEmpty()) return null;
            return Integer.parseInt(s);
        } catch (Throwable ignored) { return null; }
    }

    // Extract card and acquirer data from PaymentResult using SDK 3.0.4 directly
    private DmgCardAcquirerData extractDmgCardData(PaymentResult payRes, Response resp) {
        DmgCardAcquirerData data = new DmgCardAcquirerData();
        try {
            // Card data
            au.com.dmg.fusion.response.paymentresponse.PaymentInstrumentData pid = payRes.getPaymentInstrumentData();
            if (pid != null) {
                au.com.dmg.fusion.response.paymentresponse.PaymentResponseCardData cardData = pid.getCardData();
                if (cardData != null) {
                    data.setCardSignature(cardData.getMaskedPAN());
                    data.setCardExpiryDate(cardData.getExpiry());
                    // Note: SDK doesn't expose CVM, PAN sequence number, or EMV data (AID, ATC, App Label)
                    // These would need to be extracted from receipts or via reflection if needed
                }
            }

            // Acquirer data
            au.com.dmg.fusion.response.paymentresponse.PaymentAcquirerData acq = payRes.getPaymentAcquirerData();
            if (acq != null) {
                data.setAuthorisationId(acq.getApprovalCode());
                String stanStr = acq.getStan();
                String rrnStr = acq.getRrn();
                data.setStanStr(stanStr);
                data.setRrnStr(rrnStr);
                data.setStan(toIntSafe(stanStr));
                data.setRrn(toIntSafe(rrnStr));
                data.setTid(acq.getAcquirerPOIID());
                data.setResponseCode(acq.getResponseCode());
            }

            // Host response from Response object; default to "00" (approved) for successful responses
            if (resp != null) {
                String additionalResponse = resp.getAdditionalResponse();
                data.setHostResponse(additionalResponse != null && !additionalResponse.isEmpty() ? additionalResponse : "00");
            } else {
                data.setHostResponse("00");
            }
        } catch (Throwable ignored) { }
        return data;
    }

    // Extract and attach DMG native receipts (XHTML) to the DmgPayment record using SDK 3.0.4
    // Stores receipts in pre-auth or completion fields based on current operation (rec.getOp())
    // Pre-auth receipts are stored separately so both can be included in email
    private void attachReceiptsFromPaymentResponse(PaymentResponse paymentResponseOrNull, DmgPayment rec) {
        if (paymentResponseOrNull == null || rec == null) return;
        try {
            java.util.List<au.com.dmg.fusion.response.paymentresponse.PaymentReceipt> receipts = paymentResponseOrNull.getPaymentReceipt();
            if (receipts != null) {
                // Determine if this is a pre-auth or completion based on current operation
                String op = rec.getOp();
                boolean isPreAuth = "PREAUTH".equalsIgnoreCase(op);
                Log.i("DMG-ReceiptParse", "Attaching receipts for op=" + op + ", isPreAuth=" + isPreAuth);

                for (au.com.dmg.fusion.response.paymentresponse.PaymentReceipt receipt : receipts) {
                    au.com.dmg.fusion.data.DocumentQualifier docQual = receipt.getDocumentQualifier();
                    Boolean reqSig = receipt.getRequiredSignatureFlag();
                    // Use SDK's getReceiptContentAsHtml() which handles Base64 decoding
                    String decoded = receipt.getReceiptContentAsHtml();
                    if (decoded != null && !decoded.isEmpty()) {
                        if (docQual == au.com.dmg.fusion.data.DocumentQualifier.CashierReceipt) {
                            // Store in pre-auth or completion field based on operation
                            if (isPreAuth) {
                                try { rec.setMerchantReceiptXhtmlPreAuth(decoded); } catch (Throwable ignored) {}
                            } else {
                                try { rec.setMerchantReceiptXhtml(decoded); } catch (Throwable ignored) {}
                            }
                            if (reqSig != null) { try { rec.setRequiresSignature(reqSig); } catch (Throwable ignored) {} }
                        } else if (docQual == au.com.dmg.fusion.data.DocumentQualifier.SaleReceipt) {
                            // Store in pre-auth or completion field based on operation
                            if (isPreAuth) {
                                try { rec.setCustomerReceiptXhtmlPreAuth(decoded); } catch (Throwable ignored) {}
                                Log.i("DMG-ReceiptParse", "Stored pre-auth customer receipt (" + decoded.length() + " chars)");
                            } else {
                                try { rec.setCustomerReceiptXhtml(decoded); } catch (Throwable ignored) {}
                                Log.i("DMG-ReceiptParse", "Stored completion customer receipt (" + decoded.length() + " chars)");
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) { Log.w("DMG-ReceiptParse", t); }
    }

    // Build PaymentInstrumentData with CardData.EntryMode=File and PaymentToken(Customer, token)
    // Per DMG SDK (v3.0.4):
    // - PaymentInstrumentData: au.com.dmg.fusion.request.paymentrequest.PaymentInstrumentData (Builder)
    // - CardData: au.com.dmg.fusion.request.paymentrequest.carddata.CardData (Builder with paymentToken())
    // - PaymentToken: au.com.dmg.fusion.request.paymentrequest.carddata.PaymentToken (Constructor: String, String, String)
    // - EntryMode: au.com.dmg.fusion.data.EntryMode (enum)
    private PaymentInstrumentData buildPaymentInstrumentDataWithToken(String token) {
        try {
            if (token == null || token.isEmpty()) {
                Log.w("DMG-PID-Build", "Token is null or empty");
                return null;
            }
            Log.i("DMG-PID-Build", "Building PaymentInstrumentData with token: " + token);

            // Create PaymentToken: (tokenRequestedType, tokenValue, expiryDateTime)
            PaymentToken paymentToken = new PaymentToken("Customer", token, null);
            Log.i("DMG-PID-Build", "Built PaymentToken: tokenRequestedType=Customer, tokenValue=" + token);

            // Build CardData with EntryMode.File and PaymentToken
            CardData cardData = new CardData.Builder()
                    .entryMode(EntryMode.File)
                    .paymentToken(paymentToken)
                    .build();
            Log.i("DMG-PID-Build", "Built CardData with EntryMode.File and PaymentToken");

            // Build PaymentInstrumentData with CardData
            PaymentInstrumentData pid = new PaymentInstrumentData.Builder()
                    .cardData(cardData)
                    .build();
            Log.i("DMG-PID-Build", "Built PaymentInstrumentData: " + pid);
            return pid;
        } catch (Throwable t) {
            Log.w("DMG-PID-Build", "Failed to build PaymentInstrumentData: " + t.getMessage());
            return null;
        }
    }

    // Attach PaymentInstrumentData with token to PaymentData.Builder
    // Per DMG SDK: PaymentRequest.PaymentData.PaymentInstrumentData
    private void tryAttachPaymentInstrumentToken(au.com.dmg.fusion.request.paymentrequest.PaymentData.Builder paymentDataBuilder, String token) {
        if (token == null || token.isEmpty()) {
            Log.w("DMG-PID", "No token provided for PaymentInstrumentData");
            return;
        }
        try {
            PaymentInstrumentData pid = buildPaymentInstrumentDataWithToken(token);
            if (pid == null) {
                Log.w("DMG-PID", "Failed to build PaymentInstrumentData for token");
                return;
            }
            Log.i("DMG-PID", "Built PaymentInstrumentData: " + pid);
            paymentDataBuilder.paymentInstrumentData(pid);
            Log.i("DMG-PID", "Successfully attached PaymentInstrumentData to PaymentData");
        } catch (Throwable t) { Log.w("DMG-PID", "Error attaching PaymentInstrumentData: " + t.getMessage()); }
    }
    // NOTE: PaymentAcquirerData attachment methods removed - SDK 3.0.4 doesn't support attaching
    // PaymentAcquirerData to request objects (PaymentData, PaymentTransaction, PaymentRequest).
    // PaymentAcquirerData is a response-only object returned by the terminal.
    // Add SaleItem[] based on FuelTransaction linked to the Transaction ID
    private void tryAddFuelSaleItemForCompletion(au.com.dmg.fusion.request.paymentrequest.PaymentTransaction.Builder ptBuilder, long transactionId, BigDecimal requestedAmount) {
        try {
            if (!(context instanceof OPTService)) return;
            ITransactionRepository txRepo = ((OPTService) context).transactionRepository;
            if (txRepo == null) return;
            Transaction trx = txRepo.getTransactionById(transactionId);
            if (trx == null) return;
            FuelTransaction ftx = txRepo.getFuelTransactionById(trx.getFuelTransactionId());
            if (ftx == null) return;

            String gradeId = ftx.getGradeId();
            // FuelTransaction persisted units:
            // - volume: centilitres (divide by 100 for litres)
            // - money: cents (divide by 100 for dollars)
            // - price: controller-specific raw value (may be in 1/10-cent or other units)
            //
            // To avoid controller-specific scaling bugs (e.g. 1963 -> 196.3 $/L when the
            // real price is 1.963 $/L), we always derive the DMG UnitPrice from the
            // final amount and volume instead of using ftx.getPrice(). This guarantees
            // that Quantity * UnitPrice (rounded to 2dp) == ItemAmount.
            BigDecimal qtyLitres = new BigDecimal(ftx.getVolume()).movePointLeft(2); // centilitres → litres
            BigDecimal itemAmount = new BigDecimal(ftx.getMoney()).movePointLeft(2); // cents → dollars

            // Use requestedAmount (capture amount) if provided; DMG requires ItemAmount
            // to match the captured amount, not necessarily the raw controller money.
            if (requestedAmount != null && requestedAmount.compareTo(BigDecimal.ZERO) > 0) {
                itemAmount = requestedAmount.setScale(2, RoundingMode.HALF_UP);
            } else {
                itemAmount = itemAmount.setScale(2, RoundingMode.HALF_UP);
            }

            BigDecimal unitPrice = BigDecimal.ZERO;
            if (qtyLitres.compareTo(BigDecimal.ZERO) > 0 && itemAmount.compareTo(BigDecimal.ZERO) > 0) {
                // Derive price per litre from amount and quantity (e.g. 15.70 / 8.000 -> 1.963 $/L)
                unitPrice = itemAmount.divide(qtyLitres, 3, RoundingMode.HALF_UP);
            }

            // Validate: ItemAmount should equal Quantity * UnitPrice (rounded to nearest cent)
            if (qtyLitres.compareTo(BigDecimal.ZERO) > 0 && unitPrice.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal calculatedAmount = qtyLitres.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
                Log.i("DMG-CompletionItem", "Fuel: qty=" + qtyLitres + "L, unitPrice=" + unitPrice + "$/L, itemAmt=" + itemAmount + ", calc=" + calculatedAmount + ", rawPrice=" + ftx.getPrice());
            }

            au.com.dmg.fusion.request.paymentrequest.SaleItem.Builder itemBuilder = new au.com.dmg.fusion.request.paymentrequest.SaleItem.Builder()
                    .itemID(0)
                    .productCode(getLocalProductCodeForGrade(gradeId))
                    .quantity(qtyLitres)
                    .unitPrice(unitPrice)
                    .unitOfMeasure(UnitOfMeasure.Litre)
                    .itemAmount(itemAmount)
                    .productLabel(getGradeDisplayName(gradeId));
            String shellCardCode = getShellCardFuelCodeForGrade(gradeId);
            if (shellCardCode != null && !shellCardCode.isEmpty()) {
                tryAddCustomField(itemBuilder, "FuelProductCodeShellCard", "String", shellCardCode);
            }
            au.com.dmg.fusion.request.paymentrequest.SaleItem saleItem = itemBuilder.build();
            ptBuilder.addSaleItem(saleItem);
        } catch (Throwable t) { Log.w("DMG-CompletionItem", t); }
    }

    public void startPreauth(String pumpNo, String gradeId, long amountCents) {
        executor.execute(() -> {
            dmgOperationLock.acquireUninterruptibly();
            abortRequested.set(false);
            abortReasonRef.set("User Cancelled");
            abortLoopScheduled.set(false);
            String serviceId = null;
            FusionClient client = null;
            try {
                DmgCredentials creds = loadCredentials();
                try { client = createAndLoginBestEffort(); } catch (Exception e) { client = DmgFusionClientFactory.create(creds); }

                // 2) Build PaymentRequest (FirstReservation)
                serviceId = MessageHeaderUtil.generateServiceID();
                PaymentRequest req = buildFirstReservationRequest(amountCents, gradeId);

                // Persist per-ServiceID record for recovery and concurrency before send
                try {
                    if (dmgRepo != null) {
                        DmgPayment rec = new DmgPayment();
                        rec.setServiceId(serviceId);
                        try { rec.setPumpNumber(Integer.parseInt(pumpNo)); } catch (Exception ignore) {}
                        rec.setAuthorisedAmount(amountCents);
                        // Persist last generated SaleReferenceID for this preauth if available
                        try { rec.setSaleReferenceId(lastGeneratedSaleReferenceId); } catch (Throwable ignored) {}
                        rec.setOp("PREAUTH");
                        rec.setState("IN_PROGRESS");
                        rec.setCreatedAt(System.currentTimeMillis());
                        dmgRepo.upsert(rec);
                    }
                } catch (Throwable t) { Log.w("DMG-Persist", t); }

                // Mirror DMG spec txn_in_progress + metadata for startup recovery
                setTxnMeta("PREAUTH", serviceId, null, lastGeneratedSaleReferenceId, pumpNo, amountCents);
                setTxnInProgress(true);

                Log.i("DMG", "Sending Preauth FirstReservation, SID=" + serviceId + ", Pump=" + pumpNo + ", Amt=" + amountCents + ", Grade=" + gradeId);
                // DEBUG: Log full PreAuth request JSON
                try {
                    String json = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(req);
                    Log.i("DMG-JSON-PREAUTH-REQ", "===PRE-AUTH REQUEST JSON START===");
                    for (int i = 0; i < json.length(); i += 3000) {
                        Log.i("DMG-JSON-PREAUTH-REQ", json.substring(i, Math.min(i + 3000, json.length())));
                    }
                    Log.i("DMG-JSON-PREAUTH-REQ", "===PRE-AUTH REQUEST JSON END===");
                } catch (Throwable t) { Log.e("DMG-JSON", "Failed to serialize preauth request: " + t); }
                client.sendMessage(req, serviceId);

                // Notify UI that transaction has started (move to processing screen)
                try { serviceEvents.cardTransactionInProgress(pumpNo, amountCents); } catch (Exception ignored) {}

                // 3) Listener loop until PaymentResponse received or timeout
                long deadline = System.currentTimeMillis() + 60_000L; // 60s per DMG; resets on each response
                while (System.currentTimeMillis() < deadline) {

                    // Operator cancel requested: send Abort on the same client (no new socket)
                    if (abortRequested.getAndSet(false)) {
                        try { abortByServiceId(client, serviceId, abortReasonRef.get()); } catch (Exception ignored) {}
                    }



                    SaleToPOI msg = client.readMessage();
                    if (msg == null) continue;
                    deadline = System.currentTimeMillis() + 60_000L;

                        try {
                            String cls = (msg != null ? msg.getClass().getName() : "null");
                            MessageHeader mh = null;
                            if (msg instanceof SaleToPOIRequest) mh = ((SaleToPOIRequest) msg).getMessageHeader();
                            else if (msg instanceof SaleToPOIResponse) mh = ((SaleToPOIResponse) msg).getMessageHeader();
                            String catS = (mh != null && mh.getMessageCategory() != null) ? mh.getMessageCategory().toString() : null;
                            Log.i("DMG", "Inbound msg class=" + cls + " category=" + catS);
                        } catch (Throwable ignoredD) {}

                        // Handle DMG DisplayRequest (status/error text) if present
                        try { if (handleDisplayIfAny(msg, client)) { continue; } } catch (Throwable ignored) {}
                        try { if (handleInputIfAny(msg, client)) { continue; } } catch (Throwable ignored) {}

                    if (msg instanceof SaleToPOIResponse) {
                        SaleToPOIResponse s2pr = (SaleToPOIResponse) msg;


                        Object lr = s2pr.getLoginResponse();
                        if (lr != null) {
                            // no-op: login status can be logged
                        }
                        PaymentResponse pr = s2pr.getPaymentResponse();
                        if (pr != null) {
                            // DEBUG: Log full PreAuth response JSON
                            try {
                                String json = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(pr);
                                Log.i("DMG-JSON-PREAUTH-RESP", "===PRE-AUTH RESPONSE JSON START===");
                                for (int i = 0; i < json.length(); i += 3000) {
                                    Log.i("DMG-JSON-PREAUTH-RESP", json.substring(i, Math.min(i + 3000, json.length())));
                                }
                                Log.i("DMG-JSON-PREAUTH-RESP", "===PRE-AUTH RESPONSE JSON END===");
                            } catch (Throwable t) { Log.e("DMG-JSON", "Failed to serialize preauth response: " + t); }
                            try { Log.i("DMG-Preauth", "PaymentResponse received: pr=" + (pr != null)); } catch (Throwable ignored) {}
                            Response r = pr.getResponse();
                            try { Log.i("DMG-Preauth", "Response object: r=" + (r != null) + ", result=" + (r != null ? r.getResult() : "null")); } catch (Throwable ignored) {}
                            if (r != null && r.getResult() == ResponseResult.Success) {
                                try { Log.i("DMG-Preauth", "SUCCESS path: proceeding to call onDmgPreauthApproved"); } catch (Throwable ignored) {}
                                PaymentResult payRes = pr.getPaymentResult();
                                long authCents = amountCents;
                                try {
                                    if (payRes != null && payRes.getAmountsResp() != null && payRes.getAmountsResp().getAuthorizedAmount() != null) {
                                        authCents = payRes.getAmountsResp().getAuthorizedAmount().movePointRight(2).longValue();
                                    }
                                } catch (Exception ignore) {}
                                String token = null;
                                try {
                                    if (payRes != null
                                            && payRes.getPaymentInstrumentData()!=null
                                            && payRes.getPaymentInstrumentData().getCardData()!=null
                                            && payRes.getPaymentInstrumentData().getCardData().getPaymentToken()!=null) {
                                        token = payRes.getPaymentInstrumentData().getCardData().getPaymentToken().getTokenValue();
                                    }
                                } catch (Exception ignore) {}
                                String cardSig = null;
                                try {
                                    if (payRes != null
                                            && payRes.getPaymentInstrumentData()!=null
                                            && payRes.getPaymentInstrumentData().getCardData()!=null
                                            && payRes.getPaymentInstrumentData().getCardData().getMaskedPAN()!=null) {
                                        cardSig = payRes.getPaymentInstrumentData().getCardData().getMaskedPAN();
                                    }
                                } catch (Exception ignore) {}
                                String poiTxnId = null, poiTs = null;
                                try {
                                    PoiTxn pt = extractPoiTxn(pr, s2pr, null);
                                    if (pt != null) { poiTxnId = pt.id; poiTs = pt.ts; }
                                } catch (Throwable ignore) {}
                                Log.i("DMG-PreAuth-POI", "Extracted POI Transaction ID from pre-auth response: poiTxnId=" + poiTxnId + ", poiTs=" + poiTs);
                                if (token != null) { try { secureStore.storeEncrypted("dmg.token." + serviceId, token); } catch (Throwable ignore) {} }
                                try {
                                    if (dmgRepo != null) {
                                        DmgPayment rec = dmgRepo.getByServiceId(serviceId);
                                        if (rec != null) {
                                            rec.setPoiTxnId(poiTxnId);
                                            rec.setPoiTxnTs(poiTs);
                                            rec.setAuthorisedAmount(authCents);
                                            rec.setState("AUTHORIZED");
                                            try { attachReceiptsFromPaymentResponse(pr, rec); } catch (Throwable ignored) {}
                                            dmgRepo.upsert(rec);
                                            Log.i("DMG-PreAuth-POI", "Persisted POI Transaction ID to DmgPayment: id=" + rec.getId() + ", poiTxnId=" + rec.getPoiTxnId() + ", poiTs=" + rec.getPoiTxnTs());
                                        }
                                    }
                                } catch (Throwable t) { Log.w("DMG-Persist", t); }
                                setTxnInProgress(false);

                                try {
                                    DmgCardAcquirerData cd = extractDmgCardData(payRes, r);
                                    // Store RRN and STAN in DmgPayment for later use in completion request
                                    try {
                                        Log.i("DMG-RRN-STAN-Persist", "Starting RRN/STAN persistence: cd=" + (cd != null) + ", dmgRepo=" + (dmgRepo != null) + ", serviceId=" + serviceId);
                                        if (cd != null && dmgRepo != null) {
                                            DmgPayment rec = dmgRepo.getByServiceId(serviceId);
                                            Log.i("DMG-RRN-STAN-Persist", "Retrieved DmgPayment: " + (rec != null) + ", rrnStr=" + (cd.getRrnStr()) + ", stanStr=" + (cd.getStanStr()));
                                            if (rec != null) {
                                                if (cd.getRrnStr() != null && !cd.getRrnStr().trim().isEmpty()) {
                                                    rec.setRrn(cd.getRrnStr().trim());
                                                    Log.i("DMG-RRN-STAN-Persist", "Set RRN: " + rec.getRrn());
                                                }
                                                if (cd.getStanStr() != null && !cd.getStanStr().trim().isEmpty()) {
                                                    rec.setStan(cd.getStanStr().trim());
                                                    Log.i("DMG-RRN-STAN-Persist", "Set STAN: " + rec.getStan());
                                                }
                                                dmgRepo.upsert(rec);
                                                Log.i("DMG-RRN-STAN-Persist", "Upserted DmgPayment successfully");
                                            } else {
                                                Log.w("DMG-RRN-STAN-Persist", "DmgPayment record not found for serviceId: " + serviceId);
                                            }
                                        } else {
                                            Log.w("DMG-RRN-STAN-Persist", "cd or dmgRepo is null");
                                        }
                                    } catch (Throwable t) { Log.w("DMG-RRN-STAN-Persist", "Exception: " + t.getMessage()); Log.w("DMG-RRN-STAN-Persist", t); }
                                    try { Log.i("DMG-Preauth", "Calling onDmgPreauthApproved: serviceId=" + serviceId + ", pumpNo=" + pumpNo + ", authCents=" + authCents); } catch (Throwable ignored) {}
                                    ((OPTService) context).onDmgPreauthApproved(serviceId, pumpNo, authCents, cardSig, cd);
                                } catch (Throwable t) { Log.w("DMG-Preauth", t); }
                                return;
                            } else {
                                // Failure + InProgress: terminal still processing — keep waiting (do not enter status loop unless 60s silence triggers error handling)
                                if (r != null && r.getErrorCondition()== ErrorCondition.InProgress) {
                                    try { Log.i("DMG-Preauth", "PaymentResponse InProgress — continuing to wait (no error handling)"); } catch (Throwable ignoredL) {}
                                    continue;
                                }
                                String declineMsg = buildUserFacingDecline(r, (pr != null ? pr.getPaymentResult() : null));
                                try {
                                    if (dmgRepo != null) {
                                        DmgPayment rec = dmgRepo.getByServiceId(serviceId);
        					                if (rec != null) { rec.setState("DECLINED"); dmgRepo.upsert(rec); }
                                    }
                                } catch (Throwable t) { Log.w("DMG-Persist", t); }
                                setTxnInProgress(false);

                                try {
                                    if (serviceEvents != null) {
                                        serviceEvents.cardTransactionDeclined(declineMsg, "");
                                    } else {
                                        Log.w("DMG-Preauth", "serviceEvents is null in decline path, message=" + declineMsg);
                                    }
                                } catch (Exception e) {
                                    Log.w("DMG-Preauth", "Failed to notify decline to UI: " + e);
                                }
                                return;
                            }
                        }
                        TransactionStatusResponse tsr = s2pr.getTransactionStatusResponse();
                        if (tsr != null && tsr.getRepeatedMessageResponse()!=null && tsr.getRepeatedMessageResponse().getRepeatedResponseMessageBody()!=null) {
                            PaymentResponse pr2 = tsr.getRepeatedMessageResponse().getRepeatedResponseMessageBody().getPaymentResponse();
                            if (pr2 != null) {
                                // Handle as above
                                Response r2 = pr2.getResponse();
                                if (r2 != null && r2.getResult() == ResponseResult.Success) {
                                    PaymentResult payRes = pr2.getPaymentResult();
                                    long authCents = amountCents;
                                    try {
                                        if (payRes != null && payRes.getAmountsResp() != null && payRes.getAmountsResp().getAuthorizedAmount() != null) {
                                            authCents = payRes.getAmountsResp().getAuthorizedAmount().movePointRight(2).longValue();
                                        }
                                    } catch (Exception ignore) {}
                                    String token = null;
                                    try {
                                        if (payRes != null
                                                && payRes.getPaymentInstrumentData()!=null
                                                && payRes.getPaymentInstrumentData().getCardData()!=null
                                                && payRes.getPaymentInstrumentData().getCardData().getPaymentToken()!=null) {
                                            token = payRes.getPaymentInstrumentData().getCardData().getPaymentToken().getTokenValue();
                                        }
                                    } catch (Exception ignore) {}
                                    String cardSig = null;
                                    try {
                                        if (payRes != null
                                                && payRes.getPaymentInstrumentData()!=null
                                                && payRes.getPaymentInstrumentData().getCardData()!=null
                                                && payRes.getPaymentInstrumentData().getCardData().getMaskedPAN()!=null) {
                                            cardSig = payRes.getPaymentInstrumentData().getCardData().getMaskedPAN();
                                        }
                                    } catch (Exception ignore) {}
                                    String poiTxnId = null, poiTs = null;
                                    try {
                                        PoiTxn pt = extractPoiTxn(pr2, null, tsr);
                                        if (pt != null) { poiTxnId = pt.id; poiTs = pt.ts; }
                                    } catch (Throwable ignore) {}
                                    if (token != null) { try { secureStore.storeEncrypted("dmg.token." + serviceId, token); } catch (Throwable ignore) {} }
                                    try {
                                        if (dmgRepo != null) {
                                            DmgPayment rec = dmgRepo.getByServiceId(serviceId);
                                            if (rec != null) {
                                                rec.setPoiTxnId(poiTxnId);
                                                rec.setPoiTxnTs(poiTs);
                                                rec.setAuthorisedAmount(authCents);
                                                rec.setState("AUTHORIZED");
                                                try { attachReceiptsFromPaymentResponse(pr2, rec); } catch (Throwable ignored) {}
                                                dmgRepo.upsert(rec);
                                            }
                                        }
                                    } catch (Throwable t) { Log.w("DMG-Persist", t); }
                                    setTxnInProgress(false);

                                    try {
                                        DmgCardAcquirerData cd = extractDmgCardData(payRes, r2);
                                        ((OPTService) context).onDmgPreauthApproved(serviceId, pumpNo, authCents, cardSig, cd);
                                    } catch (Throwable t) { Log.w("DMG-Preauth", t); }
                                    return;
                                } else {
                                    // If still InProgress, keep waiting
                                    if (r2 != null && r2.getErrorCondition() == ErrorCondition.InProgress) {
                                        try { Log.i("DMG-Preauth", "Repeated PaymentResponse InProgress — continuing to wait"); } catch (Throwable ignoredL) {}
                                        continue;
                                    }
                                    String declineMsg = buildUserFacingDecline(r2, (pr2 != null ? pr2.getPaymentResult() : null));

                                    setTxnInProgress(false);

                                    try {
                                        if (serviceEvents != null) {
                                            serviceEvents.cardTransactionDeclined(declineMsg, "");
                                        } else {
                                            Log.w("DMG-Preauth", "serviceEvents is null in decline path, message=" + declineMsg);
                                        }
                                    } catch (Exception e) {
                                        Log.w("DMG-Preauth", "Failed to notify decline to UI: " + e);
                                    }
                                    return;
                                }
                            }
                        }
                    }
                }
                // Timeout → treat as inactivity cancel and drive Abort + TransactionStatus via shared helper
                try { Log.w("DMG-Preauth", "60s silence detected — treating as inactivity cancel (Abort + TransactionStatus loop via helper)"); } catch (Throwable ignoredL) {}
                try {
                    // Use same Abort+Status reconciliation lane as operator cancel, but targeting this ServiceID.
                    if (abortLoopScheduled.compareAndSet(false, true)) {
                        scheduleAbortAndStatus(serviceId, "Timeout", 18);
                    } else {
                        try { Log.i("DMG-Abort", "Abort+Status already scheduled; suppressing 60s-silence Abort loop"); } catch (Throwable ignoredI) {}
                    }
                } catch (Throwable ignored) {}
                return;
            } catch (FusionException fe) {
                Log.e("DMG-Preauth", fe);
                if (serviceId == null && dmgRepo != null) {
                    try {
                        DmgPayment rec = dmgRepo.latestByState("IN_PROGRESS");
                        if (rec != null) serviceId = rec.getServiceId();
                    } catch (Throwable ignored) {}
                }
                if (serviceId != null && !serviceId.isEmpty()) {
                    try { abortByServiceId(client, serviceId, "Network Error"); } catch (Exception ignored) {}
                    try { transactionStatusLoop(client, serviceId, 18); } catch (Exception ignored) {}
                } else {
                    // No ServiceID means we failed before sending anything: surface a friendly error
                    try { serviceEvents.systemError("DMG failed to connect", fe); } catch (Throwable ignored) {}
                }

            } catch (Exception e) {
                Log.e("DMG-Preauth", e);
                if (serviceId != null && !serviceId.isEmpty()) {
                    try { abortByServiceId(client, serviceId, "Other Exception"); } catch (Exception ignored) {}
                    try { transactionStatusLoop(client, serviceId, 18); } catch (Exception ignored) {}
                } else {
                    // No ServiceID: likely configuration or immediate failure
                    String msg = "DMG payment failed to start";
                    String simple = e.getClass().getSimpleName();
                    if (simple.contains("UnknownHost") || simple.contains("Connect")) { msg = "DMG failed to connect"; }
                    try { serviceEvents.systemError(msg, e); } catch (Throwable ignored) {}
                }

            } finally {
                if (client != null) {
                    try { client.disconnect(); } catch (Exception ignored) {}
                }
                dmgOperationLock.release();
            }
        });
    }

    public void abortCurrentTransaction(String reason) {
        String effectiveReason = (reason != null && !reason.isEmpty()) ? reason : "User Cancelled";
        // Distinctive log text so we can verify which build is on the device
        try { Log.i("DMG-Abort", "AbortCurrentTransaction requested (kiosk/terminal) reason=" + effectiveReason); } catch (Throwable ignored) {}
        abortReasonRef.set(effectiveReason);
        abortRequested.set(true);

        // Drive Abort + Status on a background lane so that cancel from kiosk/terminal
        // takes effect even if the main listener is blocked in readMessage(). Guard with
        // a flag so we only schedule one background reconciliation per in-flight txn.
        if (abortLoopScheduled.compareAndSet(false, true)) {
            scheduleAbortAndStatus(null, effectiveReason, 6);
        } else {
            try { Log.i("DMG-Abort", "Abort already scheduled; suppressing duplicate Abort+Status loop"); } catch (Throwable ignored) {}
        }
    }

    // Shared helper: schedule AbortTransactionRequest + TransactionStatusLoop
    // for a given ServiceID (or the latest IN_PROGRESS DMG payment if sid is null).
    private void scheduleAbortAndStatus(String explicitServiceId, String reason, int maxAttempts) {
        if (executor == null) return;
        final String effectiveReason = (reason != null && !reason.isEmpty()) ? reason : "User Cancelled";
        executor.execute(() -> {
            try {
                String sid = explicitServiceId;
                try {
                    if ((sid == null || sid.isEmpty()) && dmgRepo != null) {
                        DmgPayment rec = null;
                        try { rec = dmgRepo.latestByState("IN_PROGRESS"); } catch (Throwable t) { Log.w("DMG-Abort", t); }
                        if (rec == null) {
                            try { Log.w("DMG-Abort", "Abort requested but no IN_PROGRESS DMG payment found"); } catch (Throwable ignored) {}
                        } else {
                            // Always use the original preauth ServiceID for abort, not capture or reversal ServiceIDs
                            sid = rec.getServiceId();
                            if (sid == null || sid.isEmpty()) {
                                try { Log.w("DMG-Abort", "Abort requested but original preauth ServiceID is null/empty on DMG payment"); } catch (Throwable ignored) {}
                            }
                        }
                    }
                } catch (Throwable t) { Log.w("DMG-Abort", t); }

                if (sid == null || sid.isEmpty()) {
                    try { Log.w("DMG-Abort", "Abort requested but no ServiceID found on DMG payment"); } catch (Throwable ignored) {}
                    return;
                }

                // Do not acquire dmgOperationLock here: Abort/Status are allowed in parallel with the main payment lane.
                try { abortByServiceId(sid, effectiveReason); } catch (Throwable t) { Log.w("DMG-Abort", t); }

                // Bounded reconciliation to drive a final outcome to the kiosk.
                try {
                    transactionStatusLoop(sid, maxAttempts);
                } catch (FusionException fe) {
                    Log.w("DMG-Abort", fe);
                } catch (Throwable t) {
                    Log.w("DMG-Abort", t);
                }
            } catch (Throwable tOuter) {
                Log.e("DMG-Abort", tOuter);
            } finally {
                abortLoopScheduled.set(false);
            }
        });
    }

    // Abort a specific ServiceID with a reason (used for power failure handling)
    public void abortByServiceId(String sid, String reason) {

        Log.i("DMG-Abort", "Abort by SID: " + sid + ", reason=" + reason);
        if (sid == null || sid.isEmpty()) return;
        try {
            DmgCredentials creds = loadCredentials();
            FusionClient client;
            try { client = createAndLoginBestEffort(); } catch (Exception e) { client = DmgFusionClientFactory.create(creds); }
            MessageReference mr = new MessageReference.Builder()
                    .messageCategory(MessageCategory.Abort)
                    .serviceID(sid)
                    .build();
            try { Log.i("DMG-Abort", "Abort MR: SaleID=" + creds.saleId + " POIID=" + creds.poiId + " ServiceID=" + sid + " reason=" + (reason != null ? reason : "User Cancelled")); } catch (Throwable ignoredL) {}
            AbortTransactionRequest abort = new AbortTransactionRequest(mr, reason != null ? reason : "User Cancelled");
            // Log MessageReference using SDK getters
            try {
                Log.i("DMG-Abort", "Abort MR.category=" + mr.getMessageCategory() + " serviceID=" + mr.getServiceID());
            } catch (Throwable ignoredCat) {}
            // Best-effort payload snapshot
            try {
                String s = String.valueOf(abort);
                if (s != null) {
                    if (s.length() > 600) s = s.substring(0, 600) + "...";
                    Log.i("DMG-Abort", "Abort payload: " + s);
                }
            } catch (Throwable ignoredToStr) {}

            client.sendMessage(abort);
            try { Log.i("DMG-Abort", "Abort sent for ServiceID=" + sid); } catch (Throwable ignoredL) {}
        } catch (Exception e) {
            Log.e("DMG-Abort", e);
        }
    }
    // Overload: Abort using a provided client (no status loop)
    public void abortByServiceId(FusionClient client, String sid, String reason) {
        Log.i("DMG-Abort", "Abort by SID (reused client): " + sid + ", reason=" + reason);
        if (sid == null || sid.isEmpty() || client == null) return;
        try {
            DmgCredentials creds = loadCredentials();
            MessageReference mr = new MessageReference.Builder()
                    .messageCategory(MessageCategory.Abort)
                    .serviceID(sid)
                    .build();
            try { Log.i("DMG-Abort", "Abort MR: SaleID=" + creds.saleId + " POIID=" + creds.poiId + " ServiceID=" + sid + " reason=" + (reason != null ? reason : "User Cancelled")); } catch (Throwable ignoredL) {}
            AbortTransactionRequest abort = new AbortTransactionRequest(mr, reason != null ? reason : "User Cancelled");
            // Log MessageReference using SDK getters
            try {
                Log.i("DMG-Abort", "Abort MR.category=" + mr.getMessageCategory() + " serviceID=" + mr.getServiceID());
            } catch (Throwable ignoredCat) {}
            // Best-effort payload snapshot
            try {
                String s = String.valueOf(abort);
                if (s != null) {
                    if (s.length() > 600) s = s.substring(0, 600) + "...";
                    Log.i("DMG-Abort", "Abort payload: " + s);
                }
            } catch (Throwable ignoredToStr) {}
            client.sendMessage(abort);
            try { Log.i("DMG-Abort", "Abort sent for ServiceID=" + sid); } catch (Throwable ignoredL) {}
        } catch (Exception e) {
            Log.e("DMG-Abort", e);
        }
    }
    // Explicit logout at shutdown (best-effort)
    public void logoutExplicit() {
        try {
            executor.execute(() -> {
                FusionClient client = null;
                try {
                    DmgCredentials creds = loadCredentials();

                    try { client = createAndLoginBestEffort(); } catch (Exception e) { client = DmgFusionClientFactory.create(creds); }
                    // Build MessageReference
                    MessageReference mr = new MessageReference.Builder()
                            .messageCategory(MessageCategory.Logout)
                            .POIID(creds.poiId)
                            .saleID(creds.saleId)
                            .build();

                    // Build LogoutRequest using SDK 3.0.4 directly
                    au.com.dmg.fusion.request.logoutrequest.LogoutRequest logoutReq =
                            new au.com.dmg.fusion.request.logoutrequest.LogoutRequest(true);

                    Log.i("DMG-Logout", "Sending LogoutRequest");
                    try {
                        client.sendMessage(logoutReq);
                    } catch (Throwable ex) {
                        Log.w("DMG-Logout", "Failed to send LogoutRequest: " + ex.getMessage());
                        Log.w("DMG-Logout", ex);
                    }

                } catch (Throwable t) {
                    Log.w("DMG-Logout", t);
                } finally {
                    if (client != null) {
                        /* client.close() removed: FusionClient has no close() API; rely on its internal lifecycle. */
                    }
                }
            });
        } catch (Throwable t) {
            Log.w("DMG-Logout", t);
        }
    }


    // Overload: transaction status using a provided client and max attempts
    public void transactionStatusLoop(FusionClient client, String serviceId, int maxAttempts) throws FusionException {
        try { statusMaxAttempts.set(maxAttempts); clientOverride.set(client); transactionStatusLoop(serviceId); }
        finally { clientOverride.remove(); statusMaxAttempts.remove(); }
    }

    // Startup recovery helper: reuse a single client to Abort then Status
    public void startupAbortAndStatus(String sid, int maxAttempts) {
        executor.execute(() -> {
            dmgOperationLock.acquireUninterruptibly();
            FusionClient client = null;
            try {
                client = createAndLoginBestEffort();
                abortByServiceId(client, sid, "Power Failure");
                transactionStatusLoop(client, sid, maxAttempts);
            } catch (Exception e) {
                Log.w("DMG-Recovery", e);
            } finally {
                if (client != null) {
                    /* client.close() removed: FusionClient has no close() API; rely on its internal lifecycle. */
                }
                dmgOperationLock.release();
            }
        });
    }



    // Build LoginRequest with environment-specific SaleSoftware (QA vs Prod via isTestEnv())
    private LoginRequest buildLoginRequest() {
        boolean isQa = isTestEnv(); // true for Test/Sandbox/Dev per config from OPT API
        // For now QA and Prod use the same values; structure allows future divergence
        String providerId = isQa ? "Triquestra" : "Triquestra";
        String appName = isQa ? "Triquestra" : "Triquestra";
        String certificationCode = isQa ? "338ca84c-ea44-488b-9921-9330e9875371" : "338ca84c-ea44-488b-9921-9330e9875371";

        SaleSoftware saleSoftware = new SaleSoftware.Builder()
                .providerIdentification(providerId)
                .applicationName(appName)
                .softwareVersion("1.0.0")
                .certificationCode(certificationCode)
                .build();

        SaleTerminalData saleTerminalData = new SaleTerminalData.Builder()
                .terminalEnvironment(TerminalEnvironment.SemiAttended)
                // Request the same SaleCapabilities as the official DMG demo so that
                // device-class Display/Input events are forwarded to the Sale system
                // (kiosk). This enables live prompts (Insert card, Enter PIN, etc.)
                // and keeps the 60s inactivity timer in sync with the terminal.
                .saleCapabilities(java.util.Arrays.asList(
                        au.com.dmg.fusion.data.SaleCapability.CashierStatus,
                        au.com.dmg.fusion.data.SaleCapability.CustomerAssistance,
                        au.com.dmg.fusion.data.SaleCapability.PrinterReceipt))
                .build();

        LoginRequest.Builder lb = new LoginRequest.Builder()
                .dateTime(new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss").format(new Date()))
                .saleSoftware(saleSoftware)
                .saleTerminalData(saleTerminalData)
                .operatorLanguage("en");
        // Add operator/shift from pos_id if available - SDK 3.0.4 has operatorID(String) method
        try {
            com.smartfuel.service.sqlite.models.Configuration cfg = configRepo.getConfigurationByName("pos_id");
            if (cfg != null && cfg.getValue() != null && !cfg.getValue().isEmpty()) {
                String opId = cfg.getValue();
                lb.operatorID(opId);
                lb.shiftNumber(opId);
                Log.i("DMG", "Login: including operatorID=" + opId);
            }
        } catch (Throwable ignored) {}
        return lb.build();
    }

    // Core mapping for FirstReservation
    public PaymentRequest buildFirstReservationRequest(long amountCents, String gradeId) {
        // Convert cents to decimal dollars
        BigDecimal requestedAmount = new BigDecimal(amountCents).movePointLeft(2);
        // For fuel, DMG requires ItemAmount = RequestedAmount and
        // Quantity = ItemAmount / UnitPrice, where UnitPrice is a real price-per-litre.
        BigDecimal itemAmount = requestedAmount.setScale(2, RoundingMode.HALF_UP);

        // Attempt to resolve configured grade price → dollars per litre.
        BigDecimal unitPrice = getUnitPricePerLitreForGrade(gradeId);
        BigDecimal quantity;
        if (unitPrice != null && unitPrice.compareTo(BigDecimal.ZERO) > 0) {
            // Quantity in litres, rounded to 3 decimal places (DMG allows higher precision).
            quantity = itemAmount.divide(unitPrice, 3, RoundingMode.HALF_UP);
            try {
                BigDecimal calc = quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
                Log.i("DMG-PreAuthItem", "Fuel: qty=" + quantity + "L, unitPrice=" + unitPrice + "$/L, itemAmt=" + itemAmount + ", calc=" + calc);
            } catch (Throwable ignored) {}
        } else {
            // Fallback: if we cannot obtain a grade price (should be rare), still
            // send a consistent basket to satisfy DMG validation by modelling
            // this as "1 litre at itemAmount $/L". This ensures
            // ItemAmount = RequestedAmount while clearly logging the anomaly.
            Log.w("DMG-PreAuthItem", "No grade price available for gradeId=" + gradeId + "; using synthetic quantity=1 and unitPrice=itemAmount for pre-auth.");
            unitPrice = itemAmount;
            quantity = BigDecimal.ONE;
        }

        // Generate SaleReferenceID (UUID) per SF-39/DMG and remember it for persistence
        String saleReferenceId = java.util.UUID.randomUUID().toString();
        lastGeneratedSaleReferenceId = saleReferenceId;

        SaleTransactionID saleTransactionID = new SaleTransactionID.Builder()
                .transactionID("txn-" + new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss").format(new Date()))
                .timestamp(Instant.now())
                .build();

        // NOTE: tokenRequestedType removed per DMG instructions - not required for pre-auth
        SaleData.Builder sdBuilder = new SaleData.Builder()
                .operatorLanguage("en")
                .saleTransactionID(saleTransactionID)
                .saleReferenceID(saleReferenceId);
        Log.i("DMG-PreAuth", "SaleData.Builder: saleReferenceID=" + saleReferenceId);
        // Include operatorID on SaleData - SDK 3.0.4 has operatorID(String) method
        try {
            com.smartfuel.service.sqlite.models.Configuration cfg = configRepo.getConfigurationByName("pos_id");
            if (cfg != null && cfg.getValue() != null && !cfg.getValue().isEmpty()) {
                sdBuilder.operatorID(cfg.getValue());
            }
        } catch (Throwable ignored) {}
        SaleData saleData = sdBuilder.build();

        AmountsReq amountsReq = new AmountsReq.Builder()
                .currency("AUD")
                .requestedAmount(requestedAmount)
                .build();

        // Sale item for selected grade. ProductCode must be the local system product code;
        // ShellCard code goes to CustomFields. For fuel pre-auth we must provide a
        // fully-populated fuel line with:
        //   - UnitOfMeasure = Litre
        //   - UnitPrice     = price per litre (dollars)
        //   - Quantity      = ItemAmount / UnitPrice (litres)
        //   - ItemAmount    = RequestedAmount (total pre-authorised amount)
        au.com.dmg.fusion.request.paymentrequest.SaleItem.Builder itemBuilder = new au.com.dmg.fusion.request.paymentrequest.SaleItem.Builder()
                .itemID(0)
                .productCode(getLocalProductCodeForGrade(gradeId))
                .quantity(quantity)
                .unitPrice(unitPrice)
                .unitOfMeasure(UnitOfMeasure.Litre)
                .itemAmount(itemAmount)
                .productLabel(getGradeDisplayName(gradeId));
        // Attach DMG Fuel extension custom field: Key=FuelProductCodeShellCard
        String shellCardCode = getShellCardFuelCodeForGrade(gradeId);
        if (shellCardCode != null && !shellCardCode.isEmpty()) {
            tryAddCustomField(itemBuilder, "FuelProductCodeShellCard", "String", shellCardCode);
        }
        SaleItem saleItem = itemBuilder.build();

        PaymentData paymentData = new PaymentData.Builder()
                .paymentType(PaymentType.FirstReservation)
                .build();

        PaymentTransaction paymentTransaction = new PaymentTransaction.Builder()
                .amountsReq(amountsReq)
                .addSaleItem(saleItem)
                .build();

        return new PaymentRequest.Builder()
                .paymentTransaction(paymentTransaction)
                .paymentData(paymentData)
                .saleData(saleData)
                .build();
    }
    // Build Completion (Capture) PaymentRequest for a finalized amount and existing POI transaction
    public PaymentRequest buildCompletionRequest(long transactionId, long finalAmountCents, String poiTxnId, String poiTxnTs, String token) {
        BigDecimal requestedAmount = new BigDecimal(finalAmountCents).movePointLeft(2);
        SaleTransactionID saleTransactionID = new SaleTransactionID.Builder()
                .transactionID("cap-" + new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss").format(new Date()))
                .timestamp(Instant.now())
                .build();
        // Reuse stored SaleReferenceID from preauth if available
        String saleReferenceId = null;
        try {
            if (dmgRepo != null) {
                DmgPayment existing = dmgRepo.getByTransactionId(transactionId);
                if (existing != null && existing.getSaleReferenceId() != null) {
                    saleReferenceId = existing.getSaleReferenceId();
                }
            }
        } catch (Throwable ignored) {}
        // Get operatorID from config
        String opId = null;
        try {
            Object cfg = configRepo.getConfigurationByName("pos_id");
            if (cfg != null) { opId = ((com.smartfuel.service.sqlite.models.Configuration) cfg).getValue(); }
        } catch (Throwable ignored) {}
        SaleData.Builder sdBuilder = new SaleData.Builder()
                .operatorLanguage("en")
                .saleTransactionID(saleTransactionID);
        if (saleReferenceId != null) { sdBuilder.saleReferenceID(saleReferenceId); }
        if (opId != null && !opId.isEmpty()) { sdBuilder.operatorID(opId); }
        SaleData saleData = sdBuilder.build();
        Log.i("DMG-Completion", "SaleData: saleReferenceID=" + saleReferenceId + ", operatorID=" + opId);
        AmountsReq amountsReq = new AmountsReq.Builder()
                .currency("AUD")
                .requestedAmount(requestedAmount)
                .build();
	        PaymentData.Builder paymentDataBuilder = new PaymentData.Builder()
	                .paymentType(PaymentType.Completion);
	        // NOTE: Per updated DMG guidance, Completion requests must NOT include PaymentInstrumentData.
	        // Card/token context is provided via OriginalPOITransaction linking back to the pre-auth.
	        // Therefore we deliberately do not call tryAttachPaymentInstrumentToken() here.
	        // Note: PaymentAcquirerData attachment removed - SDK 3.0.4 doesn't support it on requests
	        PaymentData paymentData = paymentDataBuilder.build();
        PaymentTransaction.Builder ptBuilder = new PaymentTransaction.Builder()
                .amountsReq(amountsReq);
        // Attach OriginalPOITransaction for this completion
        tryAttachOriginalPOI(ptBuilder, poiTxnId, poiTxnTs);
        // Add SaleItem from dispensed fuel
        tryAddFuelSaleItemForCompletion(ptBuilder, transactionId, requestedAmount);

        PaymentTransaction paymentTransaction = ptBuilder.build();
        PaymentRequest.Builder prBuilder = new PaymentRequest.Builder()
                .paymentTransaction(paymentTransaction)
                .paymentData(paymentData)
                .saleData(saleData);
        // Note: OriginalPOITransaction is attached to PaymentTransaction via tryAttachOriginalPOI()
        // PaymentRequest doesn't have OriginalPOITransaction in SDK 3.0.4
        return prBuilder.build();
    }

    // Handle DisplayRequest messages and notify UI; returns true if handled
    private boolean handleDisplayIfAny(SaleToPOI msg, FusionClient client) {
        try {
            if (!(msg instanceof SaleToPOIRequest)) return false;
            SaleToPOIRequest req = (SaleToPOIRequest) msg;

            // Check message category
            MessageHeader mh = req.getMessageHeader();
            if (mh == null || mh.getMessageCategory() != MessageCategory.Display) return false;

            DisplayRequest dr = req.getDisplayRequest();
            if (dr == null) return false;

            // Extract display text and info qualify
            String text = dr.getDisplayText();
            String info = null;
            try {
                au.com.dmg.fusion.request.displayrequest.DisplayOutput dOut = dr.getDisplayOutput();
                if (dOut != null) {
                    // DisplayOutput doesn't have getInfoQualify() getter - use reflection
                    info = getPrivateFieldAsString(dOut, "infoQualify");
                }
            } catch (Throwable ignored) {}
            Log.i("DMG-Display", "info=" + info + " text=" + text);

            // Suppress benign advisories like: "Last log[out/on/in] ... undefined/unknown/not defined"
            // and any "Last logout/login/logged out/logged in ..." style terminal status messages
            // that confuse kiosk users. We still allow other DMG errors (declines, comms errors, etc.) through.
            if (text != null) {
                String t = text.toLowerCase(java.util.Locale.US);
                boolean mentionsLog = t.contains("logout") || t.contains("log out")
                        || t.contains("logon") || t.contains("log on")
                        || t.contains("login") || t.contains("log in")
                        || t.contains("logged out") || t.contains("logged in");
                boolean mentionsLast = t.contains("last");
                boolean mentionsUndefined = t.contains("undefined")
                        || t.contains("not defined") || t.contains("unknown");
                boolean warning = (info != null && "warning".equalsIgnoreCase(info));

                // Explicit "Last logout/login/logged ..." advisory (with or without timestamp).
                boolean lastLoginLogoutAdvisory = mentionsLast && mentionsLog;

                if ((mentionsLog && mentionsUndefined)
                        || (warning && (mentionsLog || mentionsLast) && mentionsUndefined)
                        || lastLoginLogoutAdvisory) {
                    Log.i("DMG-Display", "Suppressing benign terminal advisory: info=" + info + " text=" + text);
                    text = null;
                }
            }

            // Forward to UI
            if (text != null) {
                try { serviceEvents.dmgDisplayUpdate(text, info); } catch (Throwable ignored) {}
            }

            // Note: Per DMG demo app, we don't send DisplayResponse even if ResponseRequiredFlag is true
            return true;
        } catch (Throwable t) {
            Log.w("DMG-Display", t);
        }
        return false;
    }

    // Handle InputRequest messages: forward prompt to UI (to keep kiosk in sync); returns true if handled
    // Note: Per DMG demo app, we don't send InputResponse - the terminal handles input directly
    private boolean handleInputIfAny(SaleToPOI msg, FusionClient client) {
        try {
            if (!(msg instanceof SaleToPOIRequest)) return false;
            SaleToPOIRequest req = (SaleToPOIRequest) msg;

            // Check message category
            MessageHeader mh = req.getMessageHeader();
            if (mh == null || mh.getMessageCategory() != MessageCategory.Input) return false;

            au.com.dmg.fusion.request.inputrequest.InputRequest ir = req.getInputRequest();
            if (ir == null) return false;

            // Extract prompt from InputData (SDK doesn't expose getters, use reflection for fields)
            String prompt = null;
            try {
                au.com.dmg.fusion.request.inputrequest.InputData inputData = ir.getInputData();
                if (inputData != null) {
                    // InputData fields are private without getters - use reflection to access
                    String cmdStr = getPrivateFieldAsString(inputData, "inputCommand");
                    String devStr = getPrivateFieldAsString(inputData, "device");
                    String cl = cmdStr != null ? cmdStr.toLowerCase(java.util.Locale.US) : "";
                    String dl = devStr != null ? devStr.toLowerCase(java.util.Locale.US) : "";

                    if (cl.contains("card") || dl.contains("card") || dl.contains("customer")) {
                        prompt = "Present/Insert/Tap card on terminal";
                    } else if (cl.contains("password") || cl.contains("pin") || dl.contains("pin")) {
                        prompt = "Enter PIN on terminal";
                    } else if (cl.contains("confirm") || cl.contains("getanykey")) {
                        prompt = "Confirm on terminal";
                    } else if (cl.contains("getmenuentry")) {
                        prompt = "Select option on terminal";
                    } else if (cl.contains("string") || cl.contains("digit") || cl.contains("decimal")) {
                        prompt = "Enter value on terminal";
                    }
                }
            } catch (Throwable ignored) {}

            // Fallback prompt
            if (prompt == null || prompt.trim().isEmpty()) {
                prompt = "Please follow terminal prompts";
            }

            Log.i("DMG-Input", "prompt=" + prompt);
            try { serviceEvents.dmgDisplayUpdate(prompt, "Input"); } catch (Throwable ignored) {}

            // Note: Per DMG demo app, we don't send InputResponse - terminal handles input directly
            return true;
        } catch (Throwable t) {
            Log.w("DMG-Input", t);
        }
        return false;
    }

    // Helper to access private fields via reflection (for SDK classes without getters)
    private String getPrivateFieldAsString(Object obj, String fieldName) {
        try {
            java.lang.reflect.Field f = obj.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            Object val = f.get(obj);
            return val != null ? val.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }


    // Extract PaymentResponse from the expected SDK envelope (typed)
    private PaymentResponse extractPaymentResponse(SaleToPOI msg) {
        if (msg instanceof SaleToPOIResponse) {
            return ((SaleToPOIResponse) msg).getPaymentResponse();
        }
        return null;
    }

    // Workaround: relax FusionClient ServiceID validation for TransactionStatus so we can
    // process TS responses even if the SDK's internal lastTxnServiceID does not match.
    private void relaxFusionClientServiceIdValidationForStatus(FusionClient client) {
        if (client == null) return;
        try {
            java.lang.reflect.Field f = client.getClass().getDeclaredField("lastTxnServiceID");
            f.setAccessible(true);
            f.set(client, "");
        } catch (Throwable t) {
            try { Log.w("DMG-TS", "Unable to relax FusionClient ServiceID validation for TS: " + t); } catch (Throwable ignored) {}
        }
    }




    // Transaction status (reconciliation) loop per spec.
    public void transactionStatusLoop(String serviceId) throws FusionException {
        FusionClient client = null;
        boolean shouldClose = false;
        try {
            DmgCredentials creds = loadCredentials();
            try {
                FusionClient override = clientOverride.get();
                if (override != null) { client = override; shouldClose = false; }
                else { client = createAndLoginBestEffort(); shouldClose = true; }
            } catch (Exception e) { client = DmgFusionClientFactory.create(creds); shouldClose = true; }
            int attempts = 0;
            while (attempts < (statusMaxAttempts.get() != null ? statusMaxAttempts.get() : 18)) { // up to ~90s with 5s wait
                attempts++;
                MessageReference ref = new MessageReference.Builder()
                        .messageCategory(MessageCategory.Payment)
                        .POIID(creds.poiId)
                        .saleID(creds.saleId)
                        .serviceID(serviceId)
                        .build();
                TransactionStatusRequest tsr = new TransactionStatusRequest(ref);
                // Log MessageReference using SDK getters
                try {
                    Log.i("DMG-TS", "TS MR.category=" + ref.getMessageCategory() + " serviceID=" + ref.getServiceID());
                } catch (Throwable ignoredCat) {}
                try { Log.i("DMG-TS", "TS attempt " + attempts + "/" + (statusMaxAttempts.get() != null ? statusMaxAttempts.get() : 18) +
                        " sending: SaleID=" + creds.saleId + " POIID=" + creds.poiId + " ServiceID=" + serviceId); } catch (Throwable ignoredL) {}
                client.sendMessage(tsr);
                // Disable strict SDK ServiceID correlation for TS so responses are not discarded
                // when DMG uses the original payment ServiceID in the repeated message.
                relaxFusionClientServiceIdValidationForStatus(client);

                // Demo/spec-aligned behaviour: after sending one TS request, keep listening on
                // this client (processing Display/Input) until we see a TS response or a short
                // per-attempt timeout. This avoids overlapping TS requests and the SDK
                // ServiceID-mismatch problem.
                SaleToPOI msg = null;
                long attemptStart = System.currentTimeMillis();
                while (true) {
                    SaleToPOI candidate = client.readMessage();
                    try {
                        if (candidate == null) {
                            if (System.currentTimeMillis() - attemptStart > 5000L) {
                                try { Log.w("DMG-TS", "TS attempt " + attempts + ": no response within 5s, will retry if budget allows"); } catch (Throwable ignoredL) {}
                                break;
                            }
                            continue;
                        }

                        Log.i("DMG-TS", "TS listen attempt " + attempts + " recv: " + candidate.getClass().getName());
                        if (candidate instanceof SaleToPOIResponse) {
                            SaleToPOIResponse r0 = (SaleToPOIResponse) candidate;
                            if (r0.getEventNotification()!=null) {
                                try { Log.i("DMG-TS", "EventNotification: " + r0.getEventNotification().getEventToNotify() +
                                        " details=" + r0.getEventNotification().getEventDetails()); } catch (Throwable ignored2) {}
                            }
                            if (r0.getTransactionStatusResponse()!=null && r0.getTransactionStatusResponse().getResponse()!=null) {
                                Response rr = r0.getTransactionStatusResponse().getResponse();
                                try { Log.i("DMG-TS", "TS response: result=" + rr.getResult() + " error=" + rr.getErrorCondition()); } catch (Throwable ignored2) {}
                            }
                        }

                        // Handle DMG Display/Input during reconciliation loop and keep waiting for TS
                        boolean diHandled = false;
                        try { if (handleDisplayIfAny(candidate, client)) { diHandled = true; } } catch (Throwable ignored2) {}
                        if (!diHandled) {
                            try { if (handleInputIfAny(candidate, client)) { diHandled = true; } } catch (Throwable ignored2) {}
                        }
                        if (diHandled) {
                            attemptStart = System.currentTimeMillis();
                            continue;
                        }

                        msg = candidate;
                        break;
                    } catch (Throwable ignoredL) {
                        break;
                    }
                }

                if (msg instanceof SaleToPOIResponse) {
                    SaleToPOIResponse resp = (SaleToPOIResponse) msg;


                    TransactionStatusResponse ts = resp.getTransactionStatusResponse();
                    if (ts != null) {
                        if (ts.getRepeatedMessageResponse()!=null && ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody()!=null) {
                            PaymentResponse pr = ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody().getPaymentResponse();
                            if (pr != null) {
                                Response r = pr.getResponse();
                                if (r != null && r.getResult() == ResponseResult.Success) {
                                    PaymentResult payRes = pr.getPaymentResult();
                                    DmgPayment rec = null;
                                    boolean isCapture = false, isReversal = false;
                                    try {
                                        if (dmgRepo != null) {
                                            rec = dmgRepo.getByServiceId(serviceId);
                                            if (rec == null) { rec = dmgRepo.getByCaptureServiceId(serviceId); if (rec != null) isCapture = true; }
                                            if (rec == null) { rec = dmgRepo.getByReversalServiceId(serviceId); if (rec != null) isReversal = true; }
                                        }
                                    } catch (Throwable ignore) {}

                                    String pump = (rec != null && rec.getPumpNumber() != null) ? String.valueOf(rec.getPumpNumber()) : null;
                                    Long txIdObj = (rec != null) ? rec.getTransactionId() : null;
                                    long knownAuthCents = (rec != null && rec.getAuthorisedAmount() != null) ? rec.getAuthorisedAmount() : 0L;
                                    long amountCents = knownAuthCents;
                                    try {
                                        if (payRes != null && payRes.getAmountsResp()!=null && payRes.getAmountsResp().getAuthorizedAmount()!=null) {
                                            amountCents = payRes.getAmountsResp().getAuthorizedAmount().movePointRight(2).longValue();
                                        }
                                    } catch (Exception ignore) {}

                                    String token = null;
                                    try {
                                        if (!isCapture && !isReversal // only relevant for preauth
                                                && payRes != null
                                                && payRes.getPaymentInstrumentData()!=null
                                                && payRes.getPaymentInstrumentData().getCardData()!=null
                                                && payRes.getPaymentInstrumentData().getCardData().getPaymentToken()!=null) {
                                            token = payRes.getPaymentInstrumentData().getCardData().getPaymentToken().getTokenValue();
                                        }
                                    } catch (Exception ignore) {}

                                    String poiTxnId = null, poiTs = null;
                                    try {
                                        PoiTxn pt = extractPoiTxn(pr, null, ts);
                                        if (pt != null) { poiTxnId = pt.id; poiTs = pt.ts; }
                                    } catch (Throwable ignore) {}

                                    // Persist and callbacks depending on operation
                                    try {
                                        if (dmgRepo != null && rec != null) {
                                            if (isCapture) {
                                                Long newFinal = (amountCents > 0 ? Long.valueOf(amountCents) : rec.getFinalAmount());
                                                try { rec.setFinalAmount(newFinal); } catch (Throwable ignore) {}
                                                rec.setState("CAPTURED");
                                                rec.setOp("CAPTURE"); // Set op before attaching receipts so they go to completion fields
                                                rec.setCompletedAt(System.currentTimeMillis());
                                                try { attachReceiptsFromPaymentResponse(pr, rec); } catch (Throwable ignored) {}
                                                dmgRepo.upsert(rec);
                                                try {
                                                    String preSid = rec.getServiceId();
                                                    if (preSid != null) secureStore.deleteEncrypted("dmg.token." + preSid);
                                                } catch (Throwable t) { Log.w("DMG-TokenCleanup", t); }
                                                if (txIdObj != null) {
                                                    try { ((OPTService) context).onDmgCaptureComplete(txIdObj); } catch (Throwable t) { Log.w("DMG-TS", t); }
                                                }
                                            } else if (isReversal) {
                                                rec.setState("REVERSED");
                                                rec.setCompletedAt(System.currentTimeMillis());
                                                dmgRepo.upsert(rec);
                                                try { String preSid = rec.getServiceId(); if (preSid != null) secureStore.deleteEncrypted("dmg.token." + preSid); } catch (Throwable t) { Log.w("DMG-TokenCleanup", t); }
                                                if (txIdObj != null) { try { ((OPTService) context).onDmgVoidComplete(txIdObj); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                                            } else {
                                                if (token != null) { try { secureStore.storeEncrypted("dmg.token." + serviceId, token); } catch (Throwable ignore) {} }
                                                rec.setPoiTxnId(poiTxnId);
                                                rec.setPoiTxnTs(poiTs);
                                                rec.setAuthorisedAmount(amountCents);
                                                rec.setState("AUTHORIZED");
                                                try { attachReceiptsFromPaymentResponse(pr, rec); } catch (Throwable ignored) {}
                                                dmgRepo.upsert(rec);
                                                String cardSig = null;
                                                try {
                                                    if (payRes != null
                                                            && payRes.getPaymentInstrumentData()!=null
                                                            && payRes.getPaymentInstrumentData().getCardData()!=null
                                                            && payRes.getPaymentInstrumentData().getCardData().getMaskedPAN()!=null) {
                                                        cardSig = payRes.getPaymentInstrumentData().getCardData().getMaskedPAN();
                                                    }
                                                } catch (Exception ignore) {}
                                                if (pump != null) { try {
                                                    DmgCardAcquirerData cd = extractDmgCardData(payRes, r);
                                                    ((OPTService) context).onDmgPreauthApproved(serviceId, pump, amountCents, cardSig, cd);
                                                } catch (Throwable t) { Log.w("DMG-TS", t); } }
                                            }
                                        }
                                    } catch (Throwable t) { Log.w("DMG-Persist", t); }
                                    setTxnInProgress(false);

                                    return;
                                } else {
                                    // If terminal reports overall ErrorCondition.InProgress, keep waiting (don't mark decline)
                                    try {
                                        if (ts.getResponse()!=null && ts.getResponse().getErrorCondition()== ErrorCondition.InProgress) {
                                            int max = (statusMaxAttempts.get() != null ? statusMaxAttempts.get() : 18);
                                            if (attempts < max) { try { Thread.sleep(5_000L); } catch (InterruptedException ie) { /* ignore */ } continue; }
                                            else { break; }
                                        }
                                    } catch (Throwable ignored) {}

                                    String additional = (r != null && r.getAdditionalResponse()!=null) ? r.getAdditionalResponse() : "Declined";
                                    String declineMsg = buildUserFacingDecline(r, (pr != null ? pr.getPaymentResult() : null));
                                    try {
                                        if (dmgRepo != null) {
                                            DmgPayment rec = dmgRepo.getByServiceId(serviceId);
                                            boolean isCapture = false, isReversal = false;
                                            if (rec == null) { rec = dmgRepo.getByCaptureServiceId(serviceId); if (rec != null) isCapture = true; }
                                            if (rec == null) { rec = dmgRepo.getByReversalServiceId(serviceId); if (rec != null) isReversal = true; }
                                            if (rec != null) {
                                                if (isCapture) {
                                                    rec.setState("CAPTURE_FAILED");
                                                    dmgRepo.upsert(rec);
                                                    Long txId = rec.getTransactionId();
                                                    if (txId != null) { try { ((OPTService) context).onDmgCaptureFailed(txId, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                                                } else if (isReversal) {
                                                    rec.setState("REVERSAL_FAILED");
                                                    dmgRepo.upsert(rec);
                                                    Long txId = rec.getTransactionId();
                                                    if (txId != null) { try { ((OPTService) context).onDmgVoidFailed(txId, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                                                } else {
                                                    rec.setState("DECLINED");
                                                    dmgRepo.upsert(rec);
                                                    try {
                                                        if (serviceEvents != null) {
                                                            serviceEvents.cardTransactionDeclined(declineMsg, "");
                                                        } else {
                                                            Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + declineMsg);
                                                        }
                                                    } catch (Exception e) {
                                                        Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                                                    }
                                                }
                                            } else {
                                                try {
                                                    if (serviceEvents != null) {
                                                        serviceEvents.cardTransactionDeclined(declineMsg, "");
                                                    } else {
                                                        Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + declineMsg);
                                                    }
                                                } catch (Exception e) {
                                                    Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                                                }
                                            }
                                        }
                                    } catch (Throwable t) { Log.w("DMG-Persist", t); }
                                    setTxnInProgress(false);

                                    return;
                                }
                            } else {
                                // No PaymentResponse in repeated status → if InProgress keep waiting; otherwise treat as declined
                                Response r2 = ts.getResponse();
                                try {
                                    if (r2 != null && r2.getErrorCondition()== ErrorCondition.InProgress) {
                                        int max = (statusMaxAttempts.get() != null ? statusMaxAttempts.get() : 18);
                                        if (attempts < max) { try { Thread.sleep(5_000L); } catch (InterruptedException ie) { /* ignore */ } continue; }
                                        else { break; }
                                    }
                                } catch (Throwable ignored) {}

                                String additional = (r2 != null && r2.getAdditionalResponse()!=null) ? r2.getAdditionalResponse() : "Declined";
                                String declineMsg = buildUserFacingDecline(r2, null);
                                try {
                                    if (dmgRepo != null) {
                                        DmgPayment rec2 = dmgRepo.getByServiceId(serviceId);
                                        boolean isCapture2 = false, isReversal2 = false;
                                        if (rec2 == null) { rec2 = dmgRepo.getByCaptureServiceId(serviceId); if (rec2 != null) isCapture2 = true; }
                                        if (rec2 == null) { rec2 = dmgRepo.getByReversalServiceId(serviceId); if (rec2 != null) isReversal2 = true; }
                                        if (rec2 != null) {
                                            if (isCapture2) {
                                                rec2.setState("CAPTURE_FAILED");
                                                dmgRepo.upsert(rec2);
                                                Long txId = rec2.getTransactionId();
                                                if (txId != null) { try { ((OPTService) context).onDmgCaptureFailed(txId, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                                            } else if (isReversal2) {
                                                rec2.setState("REVERSAL_FAILED");
                                                dmgRepo.upsert(rec2);
                                                Long txId = rec2.getTransactionId();
                                                if (txId != null) { try { ((OPTService) context).onDmgVoidFailed(txId, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                                            } else {
                                                rec2.setState("DECLINED");
                                                dmgRepo.upsert(rec2);
                                                try {
                                                    if (serviceEvents != null) {
                                                        serviceEvents.cardTransactionDeclined(declineMsg, "");
                                                    } else {
                                                        Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + declineMsg);
                                                    }
                                                } catch (Exception e) {
                                                    Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                                                }
                                            }
                                        } else {
                                            try {
                                                if (serviceEvents != null) {
                                                    serviceEvents.cardTransactionDeclined(declineMsg, "");
                                                } else {
                                                    Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + declineMsg);
                                                }
                                            } catch (Exception e) {
                                                Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                                            }
                                        }
                                    }
                                } catch (Throwable t) { Log.w("DMG-Persist", t); }
                                    setTxnInProgress(false);

                                return;
                            }
                        } else if (ts.getResponse()!=null && ts.getResponse().getErrorCondition()== ErrorCondition.InProgress) {
                            try { Thread.sleep(5_000L); } catch (InterruptedException ie) { /* ignore */ }
                            continue;
                        } else {
                            Response r = ts.getResponse();
                            String additional = (r != null && r.getAdditionalResponse()!=null) ? r.getAdditionalResponse() : "Declined";
                            String declineMsg = buildUserFacingDecline(r, null);
                            try {
                                if (dmgRepo != null) {
                                    DmgPayment rec3 = dmgRepo.getByServiceId(serviceId);
                                    boolean isCapture = false, isReversal = false;
                                    if (rec3 == null) { rec3 = dmgRepo.getByCaptureServiceId(serviceId); if (rec3 != null) isCapture = true; }
                                    if (rec3 == null) { rec3 = dmgRepo.getByReversalServiceId(serviceId); if (rec3 != null) isReversal = true; }
                                    if (rec3 != null) {
                                        if (isCapture) {
                                            rec3.setState("CAPTURE_FAILED");
                                            dmgRepo.upsert(rec3);
                                            Long txId = rec3.getTransactionId();
                                            if (txId != null) { try { ((OPTService) context).onDmgCaptureFailed(txId, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                                        } else if (isReversal) {
                                            rec3.setState("REVERSAL_FAILED");
                                            dmgRepo.upsert(rec3);
                                            Long txId = rec3.getTransactionId();
                                            if (txId != null) { try { ((OPTService) context).onDmgVoidFailed(txId, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                                        } else {
                                            rec3.setState("DECLINED");
                                            dmgRepo.upsert(rec3);
                                            try {
                                                if (serviceEvents != null) {
                                                    serviceEvents.cardTransactionDeclined(declineMsg, "");
                                                } else {
                                                    Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + declineMsg);
                                                }
                                            } catch (Exception e) {
                                                Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                                            }
                                        }
                                    } else {
                                        try {
                                            if (serviceEvents != null) {
                                                serviceEvents.cardTransactionDeclined(declineMsg, "");
                                            } else {
                                                Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + declineMsg);
                                            }
                                        } catch (Exception e) {
                                            Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                                        }
                                    }
                                }
                            } catch (Throwable t) { Log.w("DMG-Persist", t); }
                            setTxnInProgress(false);

                            return;
                        }
                    }
                }
            }
            // Timeout reached (~90s): unattended per spec → check POI terminal history (last txn status) before marking
            boolean resolved = false;
            try {
                resolved = resolveViaLastTransactionStatus(serviceId);
            } catch (Throwable t) { Log.w("DMG-TS", t); }
            if (!resolved) {
                // Could not retrieve a conclusive history result; fall back to previous decline/failure mapping
                try {
                    if (dmgRepo != null) {
                        DmgPayment rec3 = dmgRepo.getByServiceId(serviceId);
                        boolean isCapture = false, isReversal = false;
                        if (rec3 == null) { rec3 = dmgRepo.getByCaptureServiceId(serviceId); if (rec3 != null) isCapture = true; }
                        if (rec3 == null) { rec3 = dmgRepo.getByReversalServiceId(serviceId); if (rec3 != null) isReversal = true; }
                        String additional = "Timeout after 90s";
                        if (rec3 != null) {
                            if (isCapture) {
                                rec3.setState("CAPTURE_FAILED");
                                dmgRepo.upsert(rec3);
                                Long txId = rec3.getTransactionId();
                                if (txId != null) { try { ((OPTService) context).onDmgCaptureFailed(txId, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                            } else if (isReversal) {
                                rec3.setState("REVERSAL_FAILED");
                                dmgRepo.upsert(rec3);
                                Long txId = rec3.getTransactionId();
                                if (txId != null) { try { ((OPTService) context).onDmgVoidFailed(txId, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                            } else {
                                rec3.setState("DECLINED");
                                dmgRepo.upsert(rec3);
                                try {
                                    if (serviceEvents != null) {
                                        serviceEvents.cardTransactionDeclined(additional, "");
                                    } else {
                                        Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + additional);
                                    }
                                } catch (Exception e) {
                                    Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                                }
                            }
                        } else {
                            try {
                                if (serviceEvents != null) {
                                    serviceEvents.cardTransactionDeclined(additional, "");
                                } else {
                                    Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + additional);
                                }
                            } catch (Exception e) {
                                Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                            }
                        }
                    }
                } catch (Throwable t) { Log.w("DMG-Persist", t); }
            }
            setTxnInProgress(false);
            return;



        } catch (FusionException fe) {
            throw fe;
        } catch (Exception e) {
            Log.e("DMG-TS", e);
        } finally {
            if (shouldClose && client != null) {
                /* client.close() removed: FusionClient has no close() API; rely on its internal lifecycle. */
            }
        }
    }

    /**
     * Attach OriginalPOITransaction to PaymentTransaction.Builder using SDK 3.0.4 directly.
     * Per DMG spec: Set PaymentRequest.PaymentTransaction.OriginalPOITransaction.POITransactionID
     * to the value returned in PaymentResponse.POIData.POITransactionID from the pre-auth response.
     */
    private void tryAttachOriginalPOI(PaymentTransaction.Builder ptBuilder, String poiTxnId, String poiTxnTs) {
        try {
            if (poiTxnId == null || poiTxnId.isEmpty()) {
                Log.w("DMG-OrigPOI", "poiTxnId is null/empty, skipping OriginalPOITransaction attachment");
                return;
            }
            Log.i("DMG-OrigPOI", "Attaching OriginalPOITransaction: poiTxnId=" + poiTxnId + ", poiTxnTs=" + poiTxnTs);

            // Parse timestamp - try ISO8601 format first, fallback to current time
            Instant timestamp;
            try {
                timestamp = (poiTxnTs != null && !poiTxnTs.isEmpty()) ? Instant.parse(poiTxnTs) : Instant.now();
            } catch (Exception e) {
                Log.w("DMG-OrigPOI", "Failed to parse poiTxnTs '" + poiTxnTs + "', using current time");
                timestamp = Instant.now();
            }

            // Build POITransactionID using SDK constructor
            POITransactionID poiTransactionId = new POITransactionID(poiTxnId, timestamp);

            // Build OriginalPOITransaction with required fields
            DmgCredentials creds = loadCredentials();
            OriginalPOITransaction originalPoi = new OriginalPOITransaction.Builder()
                    .saleID(creds.saleId)
                    .POIID(creds.poiId)
                    .POITransactionID(poiTransactionId)
                    .build();

            // Attach to PaymentTransaction.Builder
            ptBuilder.originalPOITransaction(originalPoi);
            Log.i("DMG-OrigPOI", "Successfully attached OriginalPOITransaction to PaymentTransaction.Builder");
        } catch (Throwable t) {
            Log.w("DMG-OrigPOI", "Exception attaching OriginalPOITransaction: " + t.getMessage());
            Log.w("DMG-OrigPOI", t);
        }
    }


    // After a 90s timeout, query the POI for its last transaction status and, if it
    // matches the unresolved ServiceID, mark the record accordingly. Returns true if handled.
    private boolean resolveViaLastTransactionStatus(String unresolvedServiceId) {
        try {
            DmgCredentials creds = loadCredentials();
            FusionClient client;
            try { client = createAndLoginBestEffort(); } catch (Exception e) { client = DmgFusionClientFactory.create(creds); }
            MessageReference ref = new MessageReference.Builder()
                    .messageCategory(MessageCategory.Payment)
                    .POIID(creds.poiId)
                    .saleID(creds.saleId)
                    .build();
            TransactionStatusRequest tsr = new TransactionStatusRequest(ref);
            client.sendMessage(tsr);
            SaleToPOI msg = client.readMessage();
            if (!(msg instanceof SaleToPOIResponse)) return false;
            SaleToPOIResponse resp = (SaleToPOIResponse) msg;
            TransactionStatusResponse ts = resp.getTransactionStatusResponse();
            if (ts == null) return false;

            String sid = extractServiceIdFromStatus(ts, resp);
            if (sid == null || !sid.equals(unresolvedServiceId)) return false;

            PaymentResponse pr = null;
            try {
                if (ts.getRepeatedMessageResponse()!=null && ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody()!=null) {
                    pr = ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody().getPaymentResponse();
                }
            } catch (Throwable ignore) {}

            Response r = (pr != null ? pr.getResponse() : ts.getResponse());
            ResponseResult res = (r != null ? r.getResult() : null);
            String additional = (r != null && r.getAdditionalResponse()!=null) ? r.getAdditionalResponse() : "Declined";

            DmgPayment rec = null;
            boolean isCapture = false, isReversal = false;
            try {
                if (dmgRepo != null) {
                    rec = dmgRepo.getByServiceId(unresolvedServiceId);
                    if (rec == null) { rec = dmgRepo.getByCaptureServiceId(unresolvedServiceId); if (rec != null) isCapture = true; }
                    if (rec == null) { rec = dmgRepo.getByReversalServiceId(unresolvedServiceId); if (rec != null) isReversal = true; }
                }
            } catch (Throwable ignore) {}
            if (rec == null) return false;

            if (res == ResponseResult.Success) {
                PaymentResult payRes = (pr != null ? pr.getPaymentResult() : null);
                long amountCents = (rec.getAuthorisedAmount() != null ? rec.getAuthorisedAmount() : 0L);
                try {
                    if (payRes != null && payRes.getAmountsResp()!=null && payRes.getAmountsResp().getAuthorizedAmount()!=null) {
                        amountCents = payRes.getAmountsResp().getAuthorizedAmount().movePointRight(2).longValue();
                    }
                } catch (Throwable ignored) {}
                String token = null;
                try {
                    if (!isCapture && !isReversal && payRes != null
                            && payRes.getPaymentInstrumentData()!=null
                            && payRes.getPaymentInstrumentData().getCardData()!=null
                            && payRes.getPaymentInstrumentData().getCardData().getPaymentToken()!=null) {
                        token = payRes.getPaymentInstrumentData().getCardData().getPaymentToken().getTokenValue();
                    }
                } catch (Throwable ignored) {}
                String poiTxnId = null, poiTs = null;
                try { PoiTxn pt = extractPoiTxn(pr, resp, ts); if (pt != null){ poiTxnId = pt.id; poiTs = pt.ts; } } catch (Throwable ignored) {}

                try {
                    if (isCapture) {
                        Long newFinal = (amountCents > 0 ? Long.valueOf(amountCents) : rec.getFinalAmount());
                        try { rec.setFinalAmount(newFinal); } catch (Throwable ignore) {}
                        rec.setState("CAPTURED");
                        rec.setOp("CAPTURE"); // Set op before attaching receipts so they go to completion fields
                        rec.setCompletedAt(System.currentTimeMillis());
                        try { attachReceiptsFromPaymentResponse(pr, rec); } catch (Throwable ignored) {}
                        dmgRepo.upsert(rec);
                        try { String preSid = rec.getServiceId(); if (preSid != null) secureStore.deleteEncrypted("dmg.token." + preSid); } catch (Throwable t) { Log.w("DMG-TokenCleanup", t); }
                        Long txIdObj = rec.getTransactionId();
                        if (txIdObj != null) { try { ((OPTService) context).onDmgCaptureComplete(txIdObj); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                    } else if (isReversal) {
                        rec.setState("REVERSED");
                        rec.setCompletedAt(System.currentTimeMillis());
                        dmgRepo.upsert(rec);
                        try { String preSid = rec.getServiceId(); if (preSid != null) secureStore.deleteEncrypted("dmg.token." + preSid); } catch (Throwable t) { Log.w("DMG-TokenCleanup", t); }
                        Long txIdObj = rec.getTransactionId();
                        if (txIdObj != null) { try { ((OPTService) context).onDmgVoidComplete(txIdObj); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                    } else {
                        if (token != null) { try { secureStore.storeEncrypted("dmg.token." + unresolvedServiceId, token); } catch (Throwable ignore) {} }
                        rec.setPoiTxnId(poiTxnId); rec.setPoiTxnTs(poiTs);
                        rec.setAuthorisedAmount(amountCents);
                        rec.setState("AUTHORIZED");
                        try { attachReceiptsFromPaymentResponse(pr, rec); } catch (Throwable ignored) {}
                        dmgRepo.upsert(rec);
                        String cardSig = null;
                        try {
                            if (payRes != null
                                    && payRes.getPaymentInstrumentData()!=null
                                    && payRes.getPaymentInstrumentData().getCardData()!=null
                                    && payRes.getPaymentInstrumentData().getCardData().getMaskedPAN()!=null) {
                                cardSig = payRes.getPaymentInstrumentData().getCardData().getMaskedPAN();
                            }
                        } catch (Exception ignore) {}
                        String pump = (rec.getPumpNumber() != null) ? String.valueOf(rec.getPumpNumber()) : null;
                        if (pump != null) { try {
                            DmgCardAcquirerData cd = extractDmgCardData(payRes, r);
                            ((OPTService) context).onDmgPreauthApproved(unresolvedServiceId, pump, amountCents, cardSig, cd);
                        } catch (Throwable t) { Log.w("DMG-TS", t); } }
                    }
                } catch (Throwable t) { Log.w("DMG-Persist", t); }
                return true;
            } else {
                // Declined/failed according to POI history
                try {
                    if (isCapture) {
                        rec.setState("CAPTURE_FAILED"); dmgRepo.upsert(rec);
                        Long txIdObj = rec.getTransactionId(); if (txIdObj != null) { try { ((OPTService) context).onDmgCaptureFailed(txIdObj, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                    } else if (isReversal) {
                        rec.setState("REVERSAL_FAILED"); dmgRepo.upsert(rec);
                        Long txIdObj = rec.getTransactionId(); if (txIdObj != null) { try { ((OPTService) context).onDmgVoidFailed(txIdObj, additional); } catch (Throwable t) { Log.w("DMG-TS", t); } }
                    } else {
                        rec.setState("DECLINED"); dmgRepo.upsert(rec);
                        String declineMsg = buildUserFacingDecline(r, (pr != null ? pr.getPaymentResult() : null));
                        try {
                            if (serviceEvents != null) {
                                serviceEvents.cardTransactionDeclined(declineMsg, "");
                            } else {
                                Log.w("DMG-TS", "serviceEvents is null in TS decline path, message=" + declineMsg);
                            }
                        } catch (Exception e) {
                            Log.w("DMG-TS", "Failed to notify decline to UI in TS: " + e);
                        }                    }
                } catch (Throwable t) { Log.w("DMG-Persist", t); }
                return true;
            }
        } catch (Exception e) { Log.w("DMG-TS", e); }
        return false;
    }

    private String extractServiceIdFromStatus(TransactionStatusResponse ts, SaleToPOIResponse resp) {
        // Prefer typed accessors to work reliably with mocks and SDK
        try {
            if (ts != null && ts.getRepeatedMessageResponse() != null && ts.getRepeatedMessageResponse().getMessageHeader() != null) {
                String sid = ts.getRepeatedMessageResponse().getMessageHeader().getServiceID();
                if (sid != null && !sid.isEmpty()) return sid;
            }
        } catch (Throwable ignored) {}
        try {
            if (resp != null && resp.getMessageHeader() != null) {
                String sid2 = resp.getMessageHeader().getServiceID();
                if (sid2 != null && !sid2.isEmpty()) return sid2;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Attempt to recover POI Transaction ID by querying TransactionStatus for a given ServiceID.
     * This is used when a DmgPayment record exists but the POI ID was not persisted (e.g., due to
     * app crash, network error, or parsing failure during the original pre-auth response).
     *
     * @param originalServiceId The ServiceID from the original pre-auth request
     * @return PoiTxn with id and timestamp if recovered, null otherwise
     */
    private PoiTxn tryRecoverPoiIdViaTransactionStatus(String originalServiceId) {
        if (originalServiceId == null || originalServiceId.isEmpty()) {
            Log.w("DMG-POI-Recovery", "Cannot recover POI ID: originalServiceId is null/empty");
            return null;
        }

        FusionClient client = null;
        try {
            Log.i("DMG-POI-Recovery", "Attempting to recover POI ID via TransactionStatus for ServiceID=" + originalServiceId);
            DmgCredentials creds = loadCredentials();
            try { client = createAndLoginBestEffort(); } catch (Exception e) { client = DmgFusionClientFactory.create(creds); }

            // Build TransactionStatusRequest for the original ServiceID
            MessageReference ref = new MessageReference.Builder()
                    .messageCategory(MessageCategory.Payment)
                    .POIID(creds.poiId)
                    .saleID(creds.saleId)
                    .serviceID(originalServiceId)
                    .build();
            TransactionStatusRequest tsr = new TransactionStatusRequest(ref);
            Log.i("DMG-POI-Recovery", "Sending TransactionStatusRequest for ServiceID=" + originalServiceId);
            client.sendMessage(tsr);

            // Relax ServiceID validation for the response
            relaxFusionClientServiceIdValidationForStatus(client);

            // Wait for response with timeout
            long deadline = System.currentTimeMillis() + 30_000L; // 30s timeout for recovery
            while (System.currentTimeMillis() < deadline) {
                SaleToPOI msg = client.readMessage();
                if (msg == null) continue;

                if (!(msg instanceof SaleToPOIResponse)) continue;
                SaleToPOIResponse resp = (SaleToPOIResponse) msg;

                TransactionStatusResponse ts = resp.getTransactionStatusResponse();
                if (ts == null) continue;

                // Verify the response is for our ServiceID
                String responseSid = extractServiceIdFromStatus(ts, resp);
                if (responseSid != null && !responseSid.equals(originalServiceId)) {
                    Log.w("DMG-POI-Recovery", "TransactionStatus response ServiceID mismatch: expected=" + originalServiceId + ", got=" + responseSid);
                    continue;
                }

                // Check if we have a PaymentResponse in the repeated message body
                if (ts.getRepeatedMessageResponse() != null && ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody() != null) {
                    PaymentResponse pr = ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody().getPaymentResponse();
                    if (pr != null) {
                        // Extract POI Transaction ID from the PaymentResponse
                        PoiTxn recovered = extractPoiTxn(pr, resp, ts);
                        if (recovered != null && recovered.id != null && !recovered.id.isEmpty()) {
                            Log.i("DMG-POI-Recovery", "Successfully recovered POI ID: id=" + recovered.id + ", ts=" + recovered.ts);
                            return recovered;
                        }
                    }
                }

                // Check response status
                Response r = ts.getResponse();
                if (r != null) {
                    if (r.getResult() == ResponseResult.Failure) {
                        Log.w("DMG-POI-Recovery", "TransactionStatus returned Failure: " + r.getErrorCondition() + " - " + r.getAdditionalResponse());
                        return null;
                    }
                }
            }

            Log.w("DMG-POI-Recovery", "Timeout waiting for TransactionStatus response");
            return null;

        } catch (Throwable t) {
            Log.e("DMG-POI-Recovery", "Failed to recover POI ID via TransactionStatus: " + t.getMessage(), t);
            return null;
        } finally {
            if (client != null) {
                try { client.disconnect(); } catch (Exception ignored) {}
            }
        }
    }


    // Note: tryAttachOriginalPOIToPaymentTransaction and tryAttachOriginalPOIToPaymentRequest
    // were removed - SDK 3.0.4 uses immutable objects and OriginalPOITransaction is only
    // available on PaymentTransaction.Builder (attached via tryAttachOriginalPOI()).


    public void captureByTransaction(long transactionId, long finalAmountCents) {
        executor.execute(() -> {
            dmgOperationLock.acquireUninterruptibly();
            abortRequested.set(false);
            abortReasonRef.set("User Cancelled");
            abortLoopScheduled.set(false);
            String serviceId = null;
            FusionClient client = null;
            try {
                if (dmgRepo == null) return;
                DmgPayment rec = dmgRepo.getByTransactionId(transactionId);
                if (rec == null) { Log.w("DMG-Capture", "No DmgPayment linked to trx=" + transactionId); return; }

                // Guard: finalAmount must be <= authorisedAmount per DMG spec
                Long authAmt = rec.getAuthorisedAmount();
                if (authAmt != null && finalAmountCents > authAmt) {
                    Log.w("DMG-Capture", "Requested capture amount " + finalAmountCents + " > authorised " + authAmt + ", rejecting.");
                    try { serviceEvents.cardTransactionDeclined(String.valueOf(transactionId), "Amount exceeds preauthorised total"); } catch (Exception ignored) {}
                    return;
                }

                String poiTxnId = rec.getPoiTxnId();
                String poiTxnTs = rec.getPoiTxnTs();
                String token = null;
                try { token = secureStore.decryptString("dmg.token." + rec.getServiceId()); } catch (Throwable ignored) {}

                Log.i("DMG-Completion-POI", "Retrieved POI Transaction ID for completion: transactionId=" + transactionId + ", poiTxnId=" + poiTxnId + ", poiTs=" + poiTxnTs);

                DmgCredentials creds = loadCredentials();
                try { client = createAndLoginBestEffort(); } catch (Exception e) { client = DmgFusionClientFactory.create(creds); }

                // Build Completion PaymentRequest
                PaymentRequest req = buildCompletionRequest(transactionId, finalAmountCents, poiTxnId, poiTxnTs, token);
                Log.i("DMG-Completion-POI", "Built completion request with poiTxnId=" + poiTxnId + ", poiTs=" + poiTxnTs);

                // Send capture
                serviceId = MessageHeaderUtil.generateServiceID();
                rec.setCaptureServiceId(serviceId);
                rec.setOp("CAPTURE");
                rec.setState("IN_PROGRESS");
                dmgRepo.upsert(rec);
                setTxnInProgress(true);


                Log.i("DMG", "Sending Completion, SID=" + serviceId + ", trx=" + transactionId + ", amt=" + finalAmountCents);
                // DEBUG: Log full Completion request JSON
                try {
                    String json = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(req);
                    Log.i("DMG-JSON-COMPLETE-REQ", "===COMPLETION REQUEST JSON START===");
                    for (int i = 0; i < json.length(); i += 3000) {
                        Log.i("DMG-JSON-COMPLETE-REQ", json.substring(i, Math.min(i + 3000, json.length())));
                    }
                    Log.i("DMG-JSON-COMPLETE-REQ", "===COMPLETION REQUEST JSON END===");
                } catch (Throwable t) { Log.e("DMG-JSON", "Failed to serialize completion request: " + t); }
                client.sendMessage(req, serviceId);

                long deadline = System.currentTimeMillis() + 60_000L;
                while (System.currentTimeMillis() < deadline) {

                    // Operator cancel requested: send Abort on the same client (no new socket)
                    if (abortRequested.getAndSet(false)) {
                        try { abortByServiceId(client, serviceId, abortReasonRef.get()); } catch (Exception ignored) {}
                    }

                    SaleToPOI msg = client.readMessage(); if (msg != null) { deadline = System.currentTimeMillis() + 60_000L; }

                        // Handle DisplayRequest during capture
                        try { if (handleDisplayIfAny(msg, client)) { continue; } } catch (Throwable ignored) {}
                        try { if (handleInputIfAny(msg, client)) { continue; } } catch (Throwable ignored) {}

                    PaymentResponse pr = extractPaymentResponse(msg);
                    if (pr == null) continue;

                    // DEBUG: Log full Completion response JSON
                    try {
                        String json = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(pr);
                        Log.i("DMG-JSON-COMPLETE-RESP", "===COMPLETION RESPONSE JSON START===");
                        for (int i = 0; i < json.length(); i += 3000) {
                            Log.i("DMG-JSON-COMPLETE-RESP", json.substring(i, Math.min(i + 3000, json.length())));
                        }
                        Log.i("DMG-JSON-COMPLETE-RESP", "===COMPLETION RESPONSE JSON END===");
                    } catch (Throwable t) { Log.e("DMG-JSON", "Failed to serialize completion response: " + t); }

                    Response r = pr.getResponse();
                    if (r != null && r.getResult() == ResponseResult.Success) {
                        rec.setFinalAmount(finalAmountCents);
                        rec.setState("CAPTURED");
                        rec.setOp("CAPTURE"); // Set op before attaching receipts so they go to completion fields
                        rec.setCompletedAt(System.currentTimeMillis());
                        try { attachReceiptsFromPaymentResponse(pr, rec); } catch (Throwable ignored) {}
                        dmgRepo.upsert(rec);
                        try { String preSid = rec.getServiceId(); if (preSid != null) secureStore.deleteEncrypted("dmg.token." + preSid); } catch (Throwable t) { Log.w("DMG-TokenCleanup", t); }
                        try { ((OPTService) context).onDmgCaptureComplete(transactionId); } catch (Throwable t) { Log.w("DMG-Capture", t); }
                        setTxnInProgress(false);

                        return;
                    } else {
                        if (r != null && r.getErrorCondition()== ErrorCondition.InProgress) {
                            try { Log.i("DMG-Capture", "PaymentResponse InProgress — continuing to wait"); } catch (Throwable ignoredL) {}
                            continue;
                        }
                        String additional = (r != null && r.getAdditionalResponse()!=null) ? r.getAdditionalResponse() : "Capture Declined";
                        rec.setState("CAPTURE_FAILED");
                        dmgRepo.upsert(rec);
                        try { ((OPTService) context).onDmgCaptureFailed(transactionId, additional); } catch (Throwable t) { Log.w("DMG-Capture", t); }
                        setTxnInProgress(false);

                        return;
                    }
                }
                // Timeout → treat as cancel and reconcile via Last TransactionStatus (skip TS loop to avoid ServiceID-mismatch issues)
                try { Log.w("DMG-Capture", "60s silence detected — entering error handling (Abort + TransactionStatus loop)"); } catch (Throwable ignoredL) {}
                try { abortByServiceId(client, serviceId, "Timeout"); } catch (Exception ignored) {}
                try { transactionStatusLoop(client, serviceId, 18); } catch (Exception ignored) {}
                return;
            } catch (FusionException fe) {
                Log.e("DMG-Capture", fe);
                try { abortByServiceId(client, serviceId, "Network Error"); } catch (Exception ignored) {}
                try { transactionStatusLoop(client, serviceId, 18); } catch (Exception ignored) {}
            } catch (Exception e) {
                Log.e("DMG-Capture", e);
                try { abortByServiceId(client, serviceId, "Other Exception"); } catch (Exception ignored) {}
                try { transactionStatusLoop(client, serviceId, 18); } catch (Exception ignored) {}
            } finally {
                if (client != null) {
                    try { client.disconnect(); } catch (Exception ignored) {}
                }
                dmgOperationLock.release();
            }
        });
    }

    public void voidByTransaction(long transactionId) {
        executor.execute(() -> {
            dmgOperationLock.acquireUninterruptibly();
            abortRequested.set(false);
            abortReasonRef.set("User Cancelled");
            abortLoopScheduled.set(false);
            String serviceId = null;
            FusionClient client = null;
            try {
                if (dmgRepo == null) return;
                DmgPayment rec = dmgRepo.getByTransactionId(transactionId);
                if (rec == null) { Log.w("DMG-Void", "No DmgPayment linked to trx=" + transactionId); return; }

                String poiTxnId = rec.getPoiTxnId();
                String poiTxnTs = rec.getPoiTxnTs();

                // If POI Transaction ID is missing, try to recover it via TransactionStatus
                if (poiTxnId == null || poiTxnId.isEmpty()) {
                    Log.w("DMG-Void", "Missing POI Transaction ID for reversal, trx=" + transactionId + " — attempting recovery via TransactionStatus");
                    String originalServiceId = rec.getServiceId();
                    if (originalServiceId != null && !originalServiceId.isEmpty()) {
                        PoiTxn recovered = tryRecoverPoiIdViaTransactionStatus(originalServiceId);
                        if (recovered != null && recovered.id != null && !recovered.id.isEmpty()) {
                            poiTxnId = recovered.id;
                            poiTxnTs = recovered.ts;
                            // Persist the recovered POI ID for future use
                            rec.setPoiTxnId(poiTxnId);
                            rec.setPoiTxnTs(poiTxnTs);
                            dmgRepo.upsert(rec);
                            Log.i("DMG-Void", "Recovered POI Transaction ID via TransactionStatus: poiTxnId=" + poiTxnId + ", poiTs=" + poiTxnTs);
                        }
                    }
                }

                // Final check after recovery attempt
                if (poiTxnId == null || poiTxnId.isEmpty()) {
                    Log.w("DMG-Void", "Unable to recover POI Transaction ID for reversal, trx=" + transactionId + " — marking as unrecoverable");
                    rec.setState("REVERSAL_UNRECOVERABLE");
                    dmgRepo.upsert(rec);
                    try { ((OPTService) context).onDmgVoidFailed(transactionId, "Missing POI Transaction ID"); } catch (Throwable t) { Log.w("DMG-Void", t); }
                    return;
                }

                DmgCredentials creds = loadCredentials();
                try { client = createAndLoginBestEffort(); } catch (Exception e) { client = DmgFusionClientFactory.create(creds); }

                // Build ReversalRequest using SDK 3.0.4 directly (no reflection)
                serviceId = MessageHeaderUtil.generateServiceID();
                ReversalRequest reversalReq = buildReversalRequest(creds, poiTxnId, poiTxnTs);
                if (reversalReq == null) { Log.w("DMG-Void", "ReversalRequest build failed"); return; }

                rec.setReversalServiceId(serviceId);
                rec.setOp("REVERSAL");
                rec.setState("IN_PROGRESS");
                dmgRepo.upsert(rec);
                setTxnInProgress(true);

                Log.i("DMG", "Sending Reversal, SID=" + serviceId + ", trx=" + transactionId + ", poiTxnId=" + poiTxnId);
                client.sendMessage(reversalReq, serviceId);

                long deadline = System.currentTimeMillis() + 60_000L;
                while (System.currentTimeMillis() < deadline) {
                    // Operator cancel requested: send Abort on the same client (no new socket)
                    if (abortRequested.getAndSet(false)) {
                        try { abortByServiceId(client, serviceId, abortReasonRef.get()); } catch (Exception ignored) {}
                    }

                    SaleToPOI msg = client.readMessage();
                    if (msg != null) { deadline = System.currentTimeMillis() + 60_000L; }

                    // Handle DisplayRequest during reversal
                    try { if (handleDisplayIfAny(msg, client)) { continue; } } catch (Throwable ignored) {}
                    try { if (handleInputIfAny(msg, client)) { continue; } } catch (Throwable ignored) {}

                    // Per DMG spec, reversals return ReversalResponse
                    ReversalResponse reversalResp = extractReversalResponseTyped(msg);
                    if (reversalResp != null) {
                        // DEBUG: Log full Reversal response JSON
                        try {
                            String json = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(reversalResp);
                            Log.i("DMG-JSON-REVERSAL-RESP", "===REVERSAL RESPONSE JSON START===");
                            for (int i = 0; i < json.length(); i += 3000) {
                                Log.i("DMG-JSON-REVERSAL-RESP", json.substring(i, Math.min(i + 3000, json.length())));
                            }
                            Log.i("DMG-JSON-REVERSAL-RESP", "===REVERSAL RESPONSE JSON END===");
                        } catch (Throwable t) { Log.e("DMG-JSON", "Failed to serialize reversal response: " + t); }
                        Response r = reversalResp.getResponse();
                        if (r != null && r.getResult() == ResponseResult.Success) {
                            rec.setState("REVERSED");
                            rec.setCompletedAt(System.currentTimeMillis());
                            dmgRepo.upsert(rec);
                            try { String preSid = rec.getServiceId(); if (preSid != null) secureStore.deleteEncrypted("dmg.token." + preSid); } catch (Throwable t) { Log.w("DMG-TokenCleanup", t); }
                            try { ((OPTService) context).onDmgVoidComplete(transactionId); } catch (Throwable t) { Log.w("DMG-Void", t); }
                            setTxnInProgress(false);
                            Log.i("DMG-Void", "Reversal successful via ReversalResponse");
                            return;
                        } else if (r != null && r.getErrorCondition() == ErrorCondition.InProgress) {
                            Log.i("DMG-Void", "ReversalResponse InProgress — continuing to wait");
                            continue;
                        } else {
                            String additional = (r != null && r.getAdditionalResponse() != null) ? r.getAdditionalResponse() : "Void Declined";
                            rec.setState("REVERSAL_FAILED");
                            dmgRepo.upsert(rec);
                            try { ((OPTService) context).onDmgVoidFailed(transactionId, additional); } catch (Throwable t) { Log.w("DMG-Void", t); }
                            setTxnInProgress(false);
                            Log.w("DMG-Void", "Reversal failed: " + additional);
                            return;
                        }
                    }

                    // Fallback: some SDK versions may still use PaymentResponse for reversals
                    PaymentResponse pr = extractPaymentResponse(msg);
                    if (pr != null) {
                        Response r = pr.getResponse();
                        if (r != null && r.getResult() == ResponseResult.Success) {
                            rec.setState("REVERSED");
                            rec.setCompletedAt(System.currentTimeMillis());
                            dmgRepo.upsert(rec);
                            try { String preSid = rec.getServiceId(); if (preSid != null) secureStore.deleteEncrypted("dmg.token." + preSid); } catch (Throwable t) { Log.w("DMG-TokenCleanup", t); }
                            try { ((OPTService) context).onDmgVoidComplete(transactionId); } catch (Throwable t) { Log.w("DMG-Void", t); }
                            setTxnInProgress(false);
                            return;
                        } else if (r != null && r.getErrorCondition() == ErrorCondition.InProgress) {
                            Log.i("DMG-Void", "PaymentResponse InProgress — continuing to wait");
                            continue;
                        } else {
                            String additional = (r != null && r.getAdditionalResponse() != null) ? r.getAdditionalResponse() : "Void Declined";
                            rec.setState("REVERSAL_FAILED");
                            dmgRepo.upsert(rec);
                            try { ((OPTService) context).onDmgVoidFailed(transactionId, additional); } catch (Throwable t) { Log.w("DMG-Void", t); }
                            setTxnInProgress(false);
                            return;
                        }
                    }
                }
                // Timeout → drive Abort and reconcile via Last TransactionStatus
                try { Log.w("DMG-Void", "60s silence detected — entering error handling (Abort + TransactionStatus loop)"); } catch (Throwable ignoredL) {}
                try { abortByServiceId(client, serviceId, "Timeout"); } catch (Exception ignored) {}
                try { transactionStatusLoop(client, serviceId, 18); } catch (Exception ignored) {}
                return;
            } catch (FusionException fe) {
                Log.e("DMG-Void", fe);
                try { abortByServiceId(client, serviceId, "Network Error"); } catch (Exception ignored) {}
                try { transactionStatusLoop(client, serviceId, 18); } catch (Exception ignored) {}
            } catch (Exception e) {
                Log.e("DMG-Void", e);
                try { abortByServiceId(client, serviceId, "Other Exception"); } catch (Exception ignored) {}
                try { transactionStatusLoop(client, serviceId, 18); } catch (Exception ignored) {}
            } finally {
                if (client != null) {
                    try { client.disconnect(); } catch (Exception ignored) {}
                }
                dmgOperationLock.release();
            }
        });
    }

    /**
     * Build ReversalRequest using SDK 3.0.4 directly (no reflection).
     * Per Fusion Satellite spec: ReversalRequest requires OriginalPOITransaction and ReversalReason.
     */
    private ReversalRequest buildReversalRequest(DmgCredentials creds, String poiTxnId, String poiTxnTs) {
        try {
            Log.i("DMG-Reversal", "Building ReversalRequest: poiTxnId=" + poiTxnId + ", poiTxnTs=" + poiTxnTs);

            // Parse timestamp - try ISO8601 format first, fallback to current time
            Instant timestamp;
            try {
                timestamp = (poiTxnTs != null && !poiTxnTs.isEmpty()) ? Instant.parse(poiTxnTs) : Instant.now();
            } catch (Exception e) {
                Log.w("DMG-Reversal", "Failed to parse poiTxnTs '" + poiTxnTs + "', using current time");
                timestamp = Instant.now();
            }

            // Build POITransactionID from original pre-auth response
            POITransactionID poiTransactionId = new POITransactionID(poiTxnId, timestamp);

            // Build OriginalPOITransaction per Fusion Satellite spec
            OriginalPOITransaction originalPoi = new OriginalPOITransaction.Builder()
                    .saleID(creds.saleId)
                    .POIID(creds.poiId)
                    .POITransactionID(poiTransactionId)
                    .reuseCardDataFlag(true)
                    .build();

            // Build ReversalRequest
            ReversalRequest reversalRequest = new ReversalRequest.Builder()
                    .reversalReason(ReversalReason.MerchantCancel)
                    .originalPOITransaction(originalPoi)
                    .build();

            Log.i("DMG-Reversal", "ReversalRequest built successfully: " + reversalRequest.toJson());
            return reversalRequest;
        } catch (Exception e) {
            Log.e("DMG-Reversal", "Failed to build ReversalRequest: " + e.getMessage(), e);
            return null;
        }
    }

    /**
     * Extract ReversalResponse from SaleToPOI message using SDK types directly.
     */
    private ReversalResponse extractReversalResponseTyped(SaleToPOI msg) {
        if (msg instanceof SaleToPOIResponse) {
            try {
                return ((SaleToPOIResponse) msg).getReversalResponse();
            } catch (Throwable t) {
                Log.w("DMG-Reversal", "extractReversalResponseTyped error: " + t.getMessage());
            }
        }
        return null;
    }

    // Build a user-facing decline message from Response and PaymentResult (prefers host/acquirer text when generic)
    // Uses SDK 3.0.4 directly - PaymentAcquirerData doesn't have host response, use Response.additionalResponse
    private String buildUserFacingDecline(Response resp, PaymentResult payRes) {
        String additional = null, err = null;
        try { if (resp != null) additional = resp.getAdditionalResponse(); } catch (Throwable ignored) {}
        try { if (resp != null && resp.getErrorCondition() != null) err = resp.getErrorCondition().toString(); } catch (Throwable ignored) {}
        // Note: PaymentAcquirerData in SDK 3.0.4 doesn't have a host response field
        // The additional response from Response object is the primary source
        String msg = null;
        if (!isEmptyStr(additional)) msg = additional.trim();
        if (isGenericDecline(msg) && !isEmptyStr(err)) msg = err.trim();
        if (isEmptyStr(msg)) msg = "Declined";
        try { Log.i("DMG-Decline", "built='" + msg + "' add='" + additional + "' err='" + err + "'"); } catch (Throwable ignored) {}
        return msg;
    }

    private boolean isEmptyStr(String s) { return s == null || s.trim().isEmpty(); }

    private boolean isGenericDecline(String s) {
        if (s == null) return true;
        String t = s.trim().toLowerCase(java.util.Locale.ROOT);
        return t.equals("declined") || t.equals("cancelled") || t.equals("canceled") || t.equals("user cancelled") || t.equals("user canceled") || t.equals("error") || t.equals("failed") || t.equals("failure");
    }

}

