package com.smartfuel.service;

import android.accounts.NetworkErrorException;
import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;

import androidx.annotation.Nullable;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfuel.service.components.DaggerIKioskComponent;
import com.smartfuel.service.connection.ConnectionException;
import com.smartfuel.service.diagnostics.ConnectionDiagnostic;
import com.smartfuel.service.diagnostics.DiagnosticService;
import com.smartfuel.service.diagnostics.NetworkDiagnostic;
import com.smartfuel.service.enums.transaction.TransactionServiceType;
import com.smartfuel.service.logger.Log;
import com.smartfuel.service.logger.LoggerService;
import com.smartfuel.service.logic.ForecourtLogic;
import com.smartfuel.service.logic.TransactionLogic;
import com.smartfuel.service.logic.dmg.DmgPreauthManager;
import com.smartfuel.service.models.forecourt.FuelPoint;
import com.smartfuel.service.models.forecourt.GradePrices;
import com.smartfuel.service.models.kiosk.response.AccountCardCapabilities;
import com.smartfuel.service.models.kiosk.response.ConfigurationResponse;
import com.smartfuel.service.models.kiosk.response.ValidationResponse;
import com.smartfuel.service.models.kiosk.request.TransactionAuditRequest;

import com.smartfuel.service.models.posmaster.OPTExport;
import com.smartfuel.service.models.transaction.CardReceipt;
import com.smartfuel.service.models.transaction.WhiteCardReceipt;
import com.smartfuel.service.models.transaction.WhiteCardUser;
import com.smartfuel.service.models.transaction.DmgCardAcquirerData;
import com.smartfuel.service.modules.KioskModule;
import com.smartfuel.service.modules.NetworkModule;
import com.smartfuel.service.modules.OptModule;
import com.smartfuel.service.posmaster.POSMaster;
import com.smartfuel.service.property.IProperties;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.repository.IForecourtControllerTransactionRepository;
import com.smartfuel.service.repository.IRewardCardDiscountRepository;
import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.sqlite.models.DmgPayment;
import com.smartfuel.service.repository.ITransactionRepository;
import com.smartfuel.service.sqlite.models.Configuration;
import com.smartfuel.service.sqlite.models.Transaction;
import com.smartfuel.service.sqlite.models.FuelTransaction;
import com.smartfuel.service.transaction.CardTransactionService;
import com.smartfuel.service.security.SecureConfigStore;
import com.smartfuel.service.dto.KioskSecretValueResponse;
import com.smartfuel.service.utils.ApiException;
import com.smartfuel.service.utils.ApiServiceHelper;
import com.smartfuel.service.utils.CurrencyConverter;
import com.smartfuel.service.utils.Utils;
import com.smartfuel.service.models.kiosk.request.TransactionAuditRequest;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.MalformedURLException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.inject.Inject;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;

public class OPTService<T> extends Service {
    @Inject
    public IForecourtControllerTransactionRepository pss5000TransactionRepository;
    @Inject
    public IKioskApiService kioskApiService;
    @Inject
    public IConfigurationRepository configurationRepository;
    @Inject
    public ITransactionRepository transactionRepository;
    @Inject
    public IRewardCardDiscountRepository rewardCardDiscountRepository;

    @Inject
    public IDmgPaymentRepository dmgPaymentRepository;

    private CardTransactionService cardTransactionService;
    private IServiceEvents serviceEvents;
    private final IBinder mBinder = new LocalBinder();
    private ObjectMapper objectMapper;

    private static final String FGS_CHANNEL_ID = "smartfuel.opt.fgs";
    private static final int FGS_NOTIFICATION_ID = 1001;

    private void ensureForeground() {
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.app.NotificationChannel ch = new android.app.NotificationChannel(
                        FGS_CHANNEL_ID,
                        "SmartFuel Service",
                        android.app.NotificationManager.IMPORTANCE_LOW
                );
                ch.setDescription("Foreground service for kiosk operations");
                if (nm != null) nm.createNotificationChannel(ch);
            }
            android.app.Notification.Builder b = (android.os.Build.VERSION.SDK_INT >= 26)
                    ? new android.app.Notification.Builder(this, FGS_CHANNEL_ID)
                    : new android.app.Notification.Builder(this);
            b.setContentTitle("SmartFuel running")
             .setContentText("Kiosk service active")
             .setSmallIcon(android.R.drawable.stat_notify_sync)
             .setOngoing(true);
            startForeground(FGS_NOTIFICATION_ID, b.build());
        } catch (Throwable t) { Log.w("OPTService-FGS", t); }
    }

    protected boolean kioskExporting = false;
    protected List<WhiteCardReceipt> whiteCardReceipts;
    protected List<CardReceipt> cardReceipts;
    protected int posId;
    protected String cardServiceType;
    private DmgPreauthManager dmgPreauthManager;


    protected ForecourtLogic<T> forecourtLogic;
    protected TransactionLogic transactionLogic;

    protected Exception tempException;
    protected AtomicBoolean setup = new AtomicBoolean(false);
    // Guard to ensure DMG startup recovery only runs once per process lifetime
    private static final AtomicBoolean dmgStartupRecoveryRan = new AtomicBoolean(false);


    // Ensure IServiceEvents callbacks always run on the UI thread
    private static class UiDispatchingServiceEvents implements IServiceEvents {
        private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        private final IServiceEvents target;
        UiDispatchingServiceEvents(IServiceEvents target) { this.target = target; }
        @Override public void systemError(String msg, Throwable t) { handler.post(() -> target.systemError(msg, t)); }
        @Override public void cardTransactionInProgress(String pumpNo, long processAmount) { handler.post(() -> target.cardTransactionInProgress(pumpNo, processAmount)); }
        @Override public void cardTransactionDeclined(String bankResponse, String cardMask) { handler.post(() -> target.cardTransactionDeclined(bankResponse, cardMask)); }
        @Override public void paymentComplete(com.smartfuel.service.sqlite.models.Transaction transaction) { handler.post(() -> target.paymentComplete(transaction)); }
        @Override public void serviceReady() { handler.post(target::serviceReady); }
        @Override public void customerReceiptNotFount() { handler.post(target::customerReceiptNotFount); }
        @Override public void customerReceiptDataReady(java.util.List<com.smartfuel.service.models.transaction.WhiteCardReceipt> paramList) { handler.post(() -> target.customerReceiptDataReady(paramList)); }
        @Override public void customerCardReceiptDataReady(java.util.List<com.smartfuel.service.models.transaction.CardReceipt> cardReceipts) { handler.post(() -> target.customerCardReceiptDataReady(cardReceipts)); }
        @Override public void dmgReceiptDataReady(java.util.List<String> receipts) { handler.post(() -> target.dmgReceiptDataReady(receipts)); }
        @Override public void dmgDisplayUpdate(String text, String infoQualify) { handler.post(() -> target.dmgDisplayUpdate(text, infoQualify)); }
        @Override public void dmgTerminalTransactionComplete() { handler.post(target::dmgTerminalTransactionComplete); }
        @Override public void pumpAuthorised(long trxNumber, int fuelPointId, String[] authorizedGrades) { handler.post(() -> target.pumpAuthorised(trxNumber, fuelPointId, authorizedGrades)); }
        @Override public void showHomeScreen() { handler.post(target::showHomeScreen); }
        @Override public void showStandbyScreen() { handler.post(target::showStandbyScreen); }
        // Forward account-card specific callbacks to the UI Activity as well
        @Override public void accountAuthorisationDeclined(String hostResponse, String message) { handler.post(() -> target.accountAuthorisationDeclined(hostResponse, message)); }
        @Override public void accountPinRequired() { handler.post(target::accountPinRequired); }
        @Override public void accountPinIncorrect() { handler.post(target::accountPinIncorrect); }
        // Email sending callbacks
        @Override public void emailSendingFailed(String errorMessage) { handler.post(() -> target.emailSendingFailed(errorMessage)); }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return this.mBinder;
    }

    @Override
    public int onStartCommand(Intent paramIntent, int paramInt1, int paramInt2) {
        // Ensure we are a proper Foreground Service on modern Android
        ensureForeground();
        if(setup.get())
            return START_STICKY;

        DaggerIKioskComponent
                .builder()
                .kioskModule(new KioskModule(this))
                .optModule(new OptModule(this))
                .networkModule(new NetworkModule(this, BuildConfig.kiosk_api))
                .build().inject((OPTService) this);
        if (this.objectMapper == null)
            this.objectMapper = new ObjectMapper();

        tempException = null;

        LoggerService.setup(this);
        DiagnosticService.addMonitor(new NetworkDiagnostic(this), UnknownHostException.class, NetworkErrorException.class, ConnectException.class);
        ignoreSSL();
	
	        // Configure logger and trigger optional startup log email independently of
	        // the main network-availability gate. This ensures the email path is
	        // attempted even if the initial Utils.isNetworkAvailable() check fails.
	        try {
	            LoggerService.setup(configurationRepository, kioskApiService);
	
	            // Send startup log snapshot email if enabled in per-kiosk configuration.
	            // Default behaviour (no config / invalid value) is to NOT send the email;
	            // sites must explicitly opt in by setting email_log_on_startup = true.
	            boolean sendStartupEmail = false;
	            try {
	                Configuration emailCfg = configurationRepository.getConfigurationByName("email_log_on_startup");
	                String value = (emailCfg != null) ? emailCfg.getValue() : null;
	                if (value != null) {
	                    value = value.trim();
	                    if (value.equalsIgnoreCase("true") || value.equals("1")) {
	                        sendStartupEmail = true;
	                    }
	                }
	            } catch (Throwable t) {
	                // On any error, fall back to safe default (do not send email)
	                Log.w("StartupLogEmailConfig", t);
	                sendStartupEmail = false;
	            }
	            if (sendStartupEmail) {
	                try {
	                    LoggerService.sendStartupLogEmail();
	                } catch (Throwable t) {
	                    Log.w("StartupLogEmail", t);
	                }
	            }
	        } catch (Throwable t) {
	            // Do not block service startup if logger setup/email path fails
	            Log.w("StartupLogEmailInit", t);
	        }
	
	        Thread thread = new Thread(() -> {
	            try {
	                Utils.isNetworkAvailable(OPTService.this);
	
		            ApiServiceHelper.setInstances(configurationRepository, kioskApiService);
	
		            validateKiosk();
		            authenticateKiosk();
		            configureLocalSqlite();
	
		            posId = Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue());
	                cardServiceType = configurationRepository.getConfigurationByName("payment_service_type").getValue();

                // If DMG is the selected payment service, fetch and securely cache DMG settings (startup-only)
                try {
                    if ("DMG".equalsIgnoreCase(cardServiceType)) {
                        fetchAndStoreDmgConfig();
                    }
                } catch (Exception ex) {
                    Log.w("DMGConfig", ex);
                }

                forecourtLogic = ForecourtLogic.getInstance(kioskApiService, pss5000TransactionRepository,  configurationRepository,
                        transactionRepository, rewardCardDiscountRepository, dmgPaymentRepository, OPTService.this, posId,
                        configurationRepository.getConfigurationByName("forecourt_controller_type").getValue(),
                        Integer.parseInt(configurationRepository.getConfigurationByName("forecourt_controller_port").getValue()),
                        configurationRepository.getConfigurationByName("forecourt_controller_ip").getValue(),
                        configurationRepository.getConfigurationByName("operation_mode").getValue(),
                        configurationRepository.getConfigurationByName("pos_ip").getValue());
                transactionLogic = TransactionLogic.getInstance(kioskApiService, configurationRepository, transactionRepository, rewardCardDiscountRepository,
                        forecourtLogic, objectMapper, posId);
                transactionLogic.setOptService(this);

            } catch (ApiException e) {
                //serviceEvents.systemError("Service Offline", e);
                Log.e("Service","StartFailed",e);
                tempException = e;
            } catch (NetworkErrorException e) {
                tempException = e;
            }
        });

        try {
            thread.start();
            thread.join();
            setup.set(true);
            if(tempException != null)
                return START_STICKY;
            if (!"DMG".equalsIgnoreCase(cardServiceType)) {
                cardTransactionService = new CardTransactionService(TransactionServiceType.valueOf(cardServiceType), OPTService.this);
                forecourtLogic.setCardTransactionService(cardTransactionService);
                transactionLogic.setCardTransactionService(cardTransactionService);
                DiagnosticService.addMonitor(new ConnectionDiagnostic(cardTransactionService), ConnectionException.class);
            }
        } catch (Exception exception) {
            Log.e("StartFailed", exception);
            tempException = exception;
            //this.serviceEvents.systemError("Service Configuration Failed", exception);
        }
        return START_STICKY;
    }

    public String getCurrentActivityName(){
        if(configurationRepository != null) {
            Configuration conf = configurationRepository.getConfigurationByName("currentActivityName");
            if(conf != null)
                return conf.getValue();
        }
        return "";
    }

    public void LogonForecourtController() {
        // Do heavy work off the UI thread
        new Thread(() -> {
            try {
                int port;
                try {
                    String portStr = configurationRepository.getConfigurationByName("forecourt_controller_port").getValue();
                    port = Integer.parseInt(portStr);
                } catch (Throwable t) {
                    Log.w("Forecourt TCP init", t);
                    try { serviceEvents.systemError("Invalid forecourt configuration (port)", t); } catch (Throwable ignored) {}
                    return;
                }

                // Initialize TCPMessenger on the UI thread first (mandatory), then proceed
                java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
                final int finalPort = port;
                main.post(() -> {
                    try {
                        com.smartfuel.service.network.SocketConfig cfg = new com.smartfuel.service.network.SocketConfig(finalPort, com.smartfuel.service.network.Constant.DEFAULT_TIME_OUT);
                        com.smartfuel.service.network.TCPMessenger.getInstance(cfg);
                    } catch (Throwable t) {
                        Log.w("Forecourt TCP init", t);
                    } finally {
                        latch.countDown();
                    }
                });
                try { latch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }

                // Now perform the (potentially blocking) logon off the UI thread
                forecourtLogic.Logon(String.valueOf(posId), "OPT" + String.valueOf(posId), "1.0.0");
            } catch (Exception exception) {
                Log.e("Forecourt Controller Logon Failed", exception);
                try { serviceEvents.systemError("Forecourt Controller Logon Failed", exception); } catch (Throwable ignored) {}
            }
        }).start();
    }

    public void registerClient(IServiceEvents activity) throws Exception {
        UiDispatchingServiceEvents uiProxy = new UiDispatchingServiceEvents(activity);
        if(tempException != null) {
            Log.e("Error to create OPTService", this.tempException);
            uiProxy.systemError("Error to create OPTService", this.tempException);
            throw tempException;
        }
        this.serviceEvents = uiProxy;
        forecourtLogic.registerClient(uiProxy);
        transactionLogic.registerClient(uiProxy);

        // DMG startup wiring: ensure manager and callbacks are in sync before attempting recovery
        String serviceType = getConfiguration("payment_service_type", "");
        if ("DMG".equalsIgnoreCase(serviceType)) {
            // Ensure DMG manager exists and is pointed at the latest UI callback proxy
            try {
                if (dmgPreauthManager == null) {
                    dmgPreauthManager = new DmgPreauthManager(
                            this,
                            configurationRepository,
                            this.serviceEvents,
                            new SecureConfigStore(this, configurationRepository),
                            dmgPaymentRepository
                    );
                } else {
                    dmgPreauthManager.setServiceEvents(this.serviceEvents);
                }
                try {
                    dmgPreauthManager.ensureLoggedInOnStartup();
                } catch (Throwable t) {
                    Log.w("DMG-Login", t);
                }
            } catch (Throwable t) {
                Log.w("DMG-Recovery", t);
            }

            // Startup recovery: reconcile any in-progress DMG transactions by ServiceID.
            // Guard so we only ever kick this once per process, even if registerClient() is called multiple times.
            if (!dmgStartupRecoveryRan.get() && dmgStartupRecoveryRan.compareAndSet(false, true)) {
                try {
                    Log.i("DMG-Recovery", "Starting DMG startup recovery (first run in this process)");
                    runDmgStartupRecovery();
                } catch (Throwable t) {
                    Log.w("DMG-Recovery", t);
                }
            } else {
                try {
                    Log.i("DMG-Recovery", "DMG startup recovery already executed for this process; skipping repeat run");
                } catch (Throwable ignored) {
                }
            }
        } else {
            // Non-DMG payment service; no DMG startup recovery needed
            try {
                Log.i("DMG-Recovery", "payment_service_type=" + String.valueOf(serviceType) + "; skipping DMG startup recovery");
            } catch (Throwable ignored) {}
        }


        // Kick off forecourt controller logon promptly so pumps populate.
        // Avoid sending duplicate logons when the service re-binds to an already logged-in controller.
        try {
            boolean alreadyLoggedIn = false;
            try {
                if (forecourtLogic != null) {
                    alreadyLoggedIn = forecourtLogic.isControllerLoggedIn();
                }
            } catch (Throwable ignored) {
            }
            if (!alreadyLoggedIn) {
                LogonForecourtController();
            } else {
                Log.i("OPTService", "registerClient: controller already logged in; skipping initial LogonForecourtController()");
            }
        } catch (Throwable t) {
            Log.w("OPTService", t);
        }

        new Thread(() ->{
            try {
                configurationRepository.addConfiguration(new Configuration("currentActivityName", activity.getClass().getSimpleName()));
            }catch (Exception e){
            }
        // Proactively let UI progress to home even if forecourt setup is slow
        try { if (isReady()) this.serviceEvents.serviceReady(); } catch (Throwable ignored) {}

        }).start();
    }

    public boolean isReady(){
        return setup.get() && forecourtLogic != null && transactionLogic != null;
    }


    public void PrepareCustomerReceipt(String customerTransactionIdentifier, String cardType) {
        switch (cardType){
            case "WHITECARD":
                try{
                    fetchWhitecardUserReceiptData(((WhiteCardUser) this.objectMapper.getFactory().createParser(customerTransactionIdentifier).readValueAs(WhiteCardUser.class)).getUser());
                    if (this.whiteCardReceipts == null || this.whiteCardReceipts.size() == 0) {
                        this.serviceEvents.serviceReady();
                        this.serviceEvents.customerReceiptNotFount();
                    } else {
                        this.serviceEvents.customerReceiptDataReady(this.whiteCardReceipts);
                    }
                } catch (IOException iOException) {
                    Log.e("Customer Receipt Failed", iOException);
                    this.serviceEvents.systemError("Customer Receipt Failed", iOException);
                }
                break;
            case "CARD":
                PrepareCustomerReceipt(new ArrayList<Integer>() {{ Integer.parseInt(customerTransactionIdentifier); }}, cardType);
                break;
        }
    }
    /**
     * Startup recovery: reconcile any in-progress DMG transactions by ServiceID.
     * Extracted for testability.
     *
     * NOTE: This must never touch Room on the main thread. We run the entire
     * recovery flow on a background thread and then hand off Abort+Status work
     * to DmgPreauthManager, which uses its own executor.
     */
    protected void runDmgStartupRecovery() {
        new Thread(() -> {
            try {
                if (dmgPreauthManager == null) {
                    Log.i("DMG-Recovery", "runDmgStartupRecovery: dmgPreauthManager is null; skipping");
                    return;
                }

                // Primary path: reconcile any persisted IN_PROGRESS DMG payments by state
                if (dmgPaymentRepository != null) {
                    try {
                        java.util.List<DmgPayment> pending = dmgPaymentRepository.findByState("IN_PROGRESS");
                        if (pending != null && !pending.isEmpty()) {
                            Log.i("DMG-Recovery", "Found " + pending.size() + " IN_PROGRESS DMG payments for startup recovery");
                            final long now = System.currentTimeMillis();
                            final long maxAgeMs = 24L * 60L * 60L * 1000L; // 24 hours
                            int eligibleCount = 0;
                            for (DmgPayment rec : pending) {
                                String op = rec != null ? rec.getOp() : null;
                                String sid = null;
                                if ("CAPTURE".equals(op)) sid = rec.getCaptureServiceId();
                                else if ("REVERSAL".equals(op)) sid = rec.getReversalServiceId();
                                else sid = rec != null ? rec.getServiceId() : null;
                                if (sid == null || sid.isEmpty()) {
                                    continue;
                                }

                                Long createdAt = rec != null ? rec.getCreatedAt() : null;
                                if (createdAt != null) {
                                    long ageMs = now - createdAt;
                                    if (ageMs > maxAgeMs) {
                                        try {
                                            Log.i("DMG-Recovery", "Skipping startup recovery for SID=" + sid + ", op=" + op + " because record is older than 24h (ageMs=" + ageMs + ")");
                                        } catch (Throwable ignored) {}
                                        continue;
                                    }
                                }

                                try {
                                    eligibleCount++;
                                    Log.i("DMG-Recovery", "Starting DB-based startup recovery for SID=" + sid + ", op=" + op);
                                    // DMG spec power failure handling: reuse a single client to Abort then Status (up to 90s)
                                    dmgPreauthManager.startupAbortAndStatus(sid, 18);
                                } catch (Exception e) { Log.w("DMG-Recovery", e); }
                            }

                            if (eligibleCount == 0) {
                                try {
                                    Log.i("DMG-Recovery", "No IN_PROGRESS DMG payments eligible for startup recovery within 24h window; skipping DB-based recovery.");
                                } catch (Throwable ignored) {}
                            }

                            return; // DB path handled (or explicitly skipped); no need to fall back to cfg flag
                        }
                    } catch (Exception e) {
                        Log.w("DMG-Recovery", e);
                    }
                }

                // Fallback per SF-39: if txn_in_progress flag is still set, use persisted cfg metadata
                try {
                    String flagVal = getConfiguration("dmg.txn.in_progress", "false");
                    boolean inProgress = "true".equalsIgnoreCase(flagVal);
                    if (inProgress) {
                        Log.i("DMG-Recovery", "txn_in_progress flag is true with no IN_PROGRESS DB record; using cfg ServiceID fallback");
                        // DmgPreauthManager will read dmg.txn.service_id / dmg.txn.op to build correct MessageReference
                        // We only need the ServiceID at this layer
                        java.lang.reflect.Method m = dmgPreauthManager.getClass().getDeclaredMethod("getTxnServiceId");
                        m.setAccessible(true);
                        Object sidObj = m.invoke(dmgPreauthManager);
                        String sid = (sidObj instanceof String) ? (String) sidObj : null;
                        if (sid != null && !sid.isEmpty()) {
                            try {
                                Log.i("DMG-Recovery", "Starting cfg-based startup recovery for SID=" + sid);
                                dmgPreauthManager.startupAbortAndStatus(sid, 18);
                            } catch (Exception e) { Log.w("DMG-Recovery", e); }
                        } else {
                            Log.i("DMG-Recovery", "txn_in_progress=true but no cfg ServiceID found; skipping Abort+Status");
                        }
                    } else {
                        Log.i("DMG-Recovery", "runDmgStartupRecovery: no IN_PROGRESS DB record and txn_in_progress flag is false");
                    }
                } catch (Throwable t) {
                    Log.w("DMG-Recovery", t);
                }
            } catch (Exception e) {
                Log.w("DMG-Recovery", e);
            }
        }, "DMG-Startup-Recovery").start();
    }


    public void PrepareCustomerReceipt(List<Integer> customerTransactionIdentifier, String cardType) {
        switch (cardType){
            case "WHITECARD":
                PrepareCustomerReceipt(customerTransactionIdentifier.stream().findFirst().get().toString(), cardType);
                break;
            case "CARD":
                try {
                    String serviceType = configurationRepository.getConfigurationByName("payment_service_type").getValue();
                    if ("DMG".equalsIgnoreCase(serviceType)) {
                        List<String> dmgReceipts = fetchDmgReceiptData(customerTransactionIdentifier);
                        if (dmgReceipts != null && dmgReceipts.size() > 0) {
                            this.serviceEvents.dmgReceiptDataReady(dmgReceipts);
                            break;
                        }
                    }
                } catch (Exception e) { Log.w("PrepareCustomerReceipt-DMG", e); }
                // Fallback to legacy/template receipts
                fetchCardUserReceiptData(customerTransactionIdentifier);
                if (this.cardReceipts == null || this.cardReceipts.size() == 0) {
                    this.serviceEvents.serviceReady();
                    this.serviceEvents.customerReceiptNotFount();
                } else {
                    this.serviceEvents.customerCardReceiptDataReady(this.cardReceipts);
                }
                break;
        }
    }

    public class LocalBinder extends Binder {
        public OPTService getServiceInstance() {
            return OPTService.this;
        }
    }

    private void authenticateKiosk() throws ApiException {
        if (this.configurationRepository.getConfigurationByName("kiosk_bearer_token") != null) {
            Log.i("authenticateKiosk", "kiosk bearer token in local storage");
        } else {
            ApiServiceHelper.authenticateKiosk();
        }
    }

    private void configureLocalSqlite() throws ApiException {

        try{
            ConfigurationResponse configurationResponse = ApiServiceHelper.executeAPI(this.kioskApiService.getKioskConfig());

            if(configurationResponse != null && !configurationResponse.isEmpty()) {
                //Log.d(OPTService.class.getSimpleName(), "ConfigurationResponse size:" + configurationResponse.size());
                //configurationResponse.add(new Configuration("kiosk_api", BuildConfig.kiosk_api));
                String currency = "";
                for (Configuration conf : configurationResponse) {
                    if (conf.getName().equals("store_currency")) {
                        currency = conf.getValue();
                        break;
                    }
                }
                if (!currency.equals(""))
                    CurrencyConverter.setCurrency(currency);

                this.configurationRepository.addAllConfigurations(configurationResponse);
            }
        }catch (ApiException e){
            if(e.getCause() instanceof SocketTimeoutException && this.configurationRepository.getConfigurationByName("kiosk_hash_key") != null){

            }else{
                throw e;
            }
        }
    }

    private void fetchWhitecardUserReceiptData(String whitecardUserId) {
        Log.i("ReceiptProcessActivity", "fetching receipts for: " + whitecardUserId);
        try {
            Thread thread = new Thread(() -> whiteCardReceipts = transactionRepository.getWhitecardUserReceipt(whitecardUserId));

            thread.start();
            thread.join();
        } catch (Exception exception) {
            Log.e("Receipt Data Failed", exception);
            this.serviceEvents.systemError("Receipt Data Failed", exception);
        }
    }

    private void fetchCardUserReceiptData(List<Integer> terminalTransactionId){
        Log.i("ReceiptProcessActivity", "fetching receipts for: " + terminalTransactionId);
        try {
            Thread thread = new Thread(() -> cardReceipts = transactionRepository.getCardUserReceipt(terminalTransactionId));

            thread.start();
            thread.join();
        } catch (Exception exception) {
            Log.e("Receipt Data Failed", exception);
            this.serviceEvents.systemError("Receipt Data Failed", exception);
        }
    }

    // Fetch DMG native XHTML receipts stored on DmgPayment
    // With retry logic to handle race conditions where receipt data might not be immediately available
    private List<String> fetchDmgReceiptData(List<Integer> terminalTransactionId){
        List<String> results = new ArrayList<>();
        Log.i("fetchDmgReceiptData", "Starting with terminalTransactionId list size: " + (terminalTransactionId != null ? terminalTransactionId.size() : "null"));
        if (terminalTransactionId != null) {
            for (Integer ttid : terminalTransactionId) {
                Log.i("fetchDmgReceiptData", "  - ttid: " + ttid);
            }
        }
        try {
            Thread thread = new Thread(() -> {
                try {
                    for (Integer ttid : terminalTransactionId) {
                        if (ttid == null) continue;
                        Transaction txn = transactionRepository.getTransactionByTerminalTransactionId(ttid);
                        if (txn == null) {
                            Log.w("fetchDmgReceiptData", "Transaction not found for terminalTransactionId: " + ttid);
                            continue;
                        }

                        Log.i("fetchDmgReceiptData", "Looking for DmgPayment for transaction ID: " + txn.getId());

                        // Retry logic: wait up to 2 seconds for receipt data to be available
                        DmgPayment dmg = null;
                        for (int attempt = 0; attempt < 4; attempt++) {
                            dmg = dmgPaymentRepository.getByTransactionId(txn.getId());
                            if (dmg != null) {
                                Log.i("fetchDmgReceiptData", "Attempt " + (attempt + 1) + ": Found DmgPayment, customerReceiptXhtml is " +
                                    (dmg.getCustomerReceiptXhtml() != null ? "present (" + dmg.getCustomerReceiptXhtml().length() + " chars)" : "null"));
                                if (dmg.getCustomerReceiptXhtml() != null && !dmg.getCustomerReceiptXhtml().trim().isEmpty()) {
                                    break;
                                }
                            } else {
                                Log.i("fetchDmgReceiptData", "Attempt " + (attempt + 1) + ": DmgPayment not found");
                            }
                            if (attempt < 3) {
                                Thread.sleep(500); // Wait 500ms before retrying
                            }
                        }

                        if (dmg == null) {
                            Log.w("fetchDmgReceiptData", "DmgPayment not found after retries for transaction ID: " + txn.getId());
                            continue;
                        }

                        // Concatenate pre-auth and completion receipts with empty line separator
                        String preAuthReceipt = dmg.getCustomerReceiptXhtmlPreAuth();
                        String completionReceipt = dmg.getCustomerReceiptXhtml();

                        StringBuilder combinedReceipt = new StringBuilder();

                        // Add pre-auth receipt first (if available)
                        if (preAuthReceipt != null && !preAuthReceipt.trim().isEmpty()) {
                            combinedReceipt.append(preAuthReceipt);
                            Log.i("fetchDmgReceiptData", "Added pre-auth receipt (" + preAuthReceipt.length() + " chars)");
                        }

                        // Add empty line separator between receipts (using <br/> for XHTML)
                        if (combinedReceipt.length() > 0 && completionReceipt != null && !completionReceipt.trim().isEmpty()) {
                            combinedReceipt.append("<br/><br/>");
                        }

                        // Add completion receipt (if available)
                        if (completionReceipt != null && !completionReceipt.trim().isEmpty()) {
                            combinedReceipt.append(completionReceipt);
                            Log.i("fetchDmgReceiptData", "Added completion receipt (" + completionReceipt.length() + " chars)");
                        }

                        if (combinedReceipt.length() > 0) {
                            Log.i("fetchDmgReceiptData", "Successfully retrieved combined receipt for transaction: " + txn.getId() + " (total " + combinedReceipt.length() + " chars)");
                            results.add(combinedReceipt.toString());
                        } else {
                            Log.w("fetchDmgReceiptData", "DmgPayment found but no receipts available for transaction: " + txn.getId());
                        }
                    }
                } catch (Exception e) {
                    Log.e("fetchDmgReceiptData", "Exception while fetching receipt data", e);
                }
            });
            thread.start();
            thread.join();
        } catch (Exception exception) {
            Log.e("Receipt Data Failed", exception);
            this.serviceEvents.systemError("Receipt Data Failed", exception);
        }
        return results;
    }

    // Minimal XHTML -> plain text conversion suitable for EscPosPrinter
    private String xhtmlToPrintable(String xhtml) {
        if (xhtml == null) return "";
        String s = xhtml.replace("\r", "");
        try {
            s = s.replaceAll("(?i)<br\\s*/?>", "\n");
            s = s.replaceAll("(?is)<style[^>]*>.*?</style>", "");
            s = s.replaceAll("(?is)<script[^>]*>.*?</script>", "");
            s = s.replaceAll("(?i)</p>", "\n");
            s = s.replaceAll("(?i)<p[^>]*>", "");
            s = s.replaceAll("(?i)</?div[^>]*>", "\n");
            s = s.replaceAll("(?s)<[^>]+>", ""); // strip remaining tags
        } catch (Exception ignored) { }
        // Decode a few common entities
        s = s.replace("&nbsp;", " ")
             .replace("&amp;", "&")
             .replace("&lt;", "<")
             .replace("&gt;", ">")
             .replace("&quot;", "\"")
             .replace("&apos;", "'");
        s = s.trim();
        if (!s.endsWith("\n")) s = s + "\n";
        return s + "\n";
    }

    private void validateKiosk() throws ApiException {
        //if (this.configurationRepository.getConfigurationByName("kiosk_hash_key") != null) {
        //    Log.i("validateKiosk", "Kiosk Hash Key in local storage");
        //} else {
            try {
                PropertyReader propertyReader = new PropertyReader(getBaseContext());
                IProperties properties = propertyReader.getMyProperties();
                ValidationResponse validationResponse = ApiServiceHelper.executeAPI(this.kioskApiService.validateKiosk(properties.getAndroidId(this)));

                if (validationResponse.getValidateHash() != null && !validationResponse.getValidateHash().isEmpty()) {

                    //configurationResponse.add(new Configuration("android_id", properties.getAndroidId(this)));
                    this.configurationRepository.addConfiguration(new Configuration("kiosk_hash_key", validationResponse.getValidateHash()));
                    this.configurationRepository.addConfiguration(new Configuration("kiosk_name", validationResponse.getName()));
                    this.configurationRepository.addConfiguration(new Configuration("kiosk_id", validationResponse.getId()));

                    this.configurationRepository.addConfiguration(new Configuration("store_id", validationResponse.getStore().getId()));
                    this.configurationRepository.addConfiguration(new Configuration("store_name", validationResponse.getStore().getName()));
                    this.configurationRepository.addConfiguration(new Configuration("store_address_1", validationResponse.getStore().getAddress()));
                    this.configurationRepository.addConfiguration(new Configuration("store_state", validationResponse.getStore().getState()));
                    this.configurationRepository.addConfiguration(new Configuration("store_postcode", validationResponse.getStore().getPostCode()));
                    this.configurationRepository.addConfiguration(new Configuration("store_city", validationResponse.getStore().getSuburb()));
                    this.configurationRepository.addConfiguration(new Configuration("store_abn", validationResponse.getStore().getAbn()));
                }
            }catch (ApiException e){
                if(e.getCause() instanceof SocketTimeoutException && this.configurationRepository.getConfigurationByName("kiosk_hash_key") != null){

                }else{
                    throw e;
                }
            }
        //}
    }

    public void sendTransactionReceipt(List<CardReceipt> cardReceipts, String email) throws InterruptedException {
        Thread thread = new Thread(() -> {
            try {
                for (CardReceipt receipt : this.cardReceipts) {
                    ApiServiceHelper.executeAPI(kioskApiService.sendTransactionReceipt(receipt, email));
                }
            }catch (ApiException e){
                Log.e("Transaction Receipt Failed", e);
                serviceEvents.systemError("Transaction Receipt Failed", e);
            }
        });
        thread.start();
        thread.join();
    }

    public void sendTransactionReceipt(long transactionNo, String email) {
        Thread thread = new Thread(() -> {
            try {
                // Validate email format
                if (email == null || email.trim().isEmpty()) {
                    Log.e("SendTransactionReceipt", "Email address is empty");
                    notifyEmailSendingFailed("Email address is required");
                    return;
                }

                Log.i("SendTransactionReceipt", "Starting email send for transaction: " + transactionNo + " to: " + email);
                Log.i("SendTransactionReceipt", "Note: Receipt email is sent regardless of Completion success/failure (if receipt data is available)");

                Transaction txn = transactionRepository.getTransactionById(transactionNo);

                if (txn == null) {
                    String errorMsg = "Transaction not found for transaction ID: " + transactionNo;
                    Log.e("SendTransactionReceipt", errorMsg);
                    notifyEmailSendingFailed("Transaction not found");
                    return;
                }

                Log.i("SendTransactionReceipt", "Found transaction, terminalTransactionId: " + txn.getTerminalTransactionId());
                Log.i("SendTransactionReceipt", "Payment service type: " + cardServiceType);

                List<Integer> ttidList = new ArrayList<>();
                ttidList.add(txn.getTerminalTransactionId());
                Log.i("SendTransactionReceipt", "Calling fetchDmgReceiptData with ttidList size: " + ttidList.size());
                List<String> dmgReceipts = fetchDmgReceiptData(ttidList);
                Log.i("SendTransactionReceipt", "fetchDmgReceiptData returned " + (dmgReceipts != null ? dmgReceipts.size() : "null") + " receipts");

                if (dmgReceipts == null || dmgReceipts.size() == 0) {
                    String errorMsg = "No receipt data found for transaction: " + transactionNo;
                    Log.e("SendTransactionReceipt", errorMsg);
                    notifyEmailSendingFailed("Receipt data not found");
                    return;
                }

                Log.i("SendTransactionReceipt", "Found " + dmgReceipts.size() + " receipt(s) for transaction: " + transactionNo);

                // dmgReceipts contains raw XHTML - send as-is to API for proper formatting
                String xhtmlReceipt = dmgReceipts.get(0);

                Log.i("SendTransactionReceipt", "Receipt XHTML length: " + xhtmlReceipt.length() + " chars");

                // Get fuel transaction details
                FuelTransaction fuelTxn = transactionRepository.getFuelTransactionById(txn.getFuelTransactionId());

                // Create a CardReceipt object with the raw XHTML content and transaction details
                CardReceipt receipt = new CardReceipt();
                receipt.InvoiceFooter = xhtmlReceipt; // Use raw XHTML so OPT API can generate properly formatted email

                // Populate transaction details from the transaction object
                receipt.TerminalTransactionId = String.valueOf(txn.getTerminalTransactionId());
                receipt.TransactionDateTime = String.valueOf(txn.getTime());
                receipt.TransactionStatus = String.valueOf(txn.getStatus());
                receipt.TransactionType = String.valueOf(txn.getType());

                // Monetary values in cents -> dollars, formatted as money (2 decimal places)
                double finalAmountDollars = txn.getFinalAmount() / 100.0;
                double partialAmountDollars = txn.getAuthorisedAmount() / 100.0;

                receipt.TransactionFinalAmount = String.format(Locale.US, "%.2f", finalAmountDollars);
                receipt.TransactionPartialAmount = String.format(Locale.US, "%.2f", partialAmountDollars);

                // GST is 1/11th of the GST-inclusive total; also formatted to 2 decimal places
                double gstAmount = finalAmountDollars / 11.0;
                receipt.TransactionGSTAmount = String.format(Locale.US, "%.2f", gstAmount);
                receipt.TransactionCurrency = "AUD";
                receipt.CardSignature = txn.getCardSignature() != null ? txn.getCardSignature() : "";
                receipt.TID = txn.getTid() != null ? txn.getTid() : "";
                receipt.STAN = String.valueOf(txn.getStan());
                receipt.AuthorisationId = txn.getAuthorisationId() != null ? txn.getAuthorisationId() : "";
                receipt.PanSeqNo = txn.getPanSeqNumber() != null ? txn.getPanSeqNumber() : "0";
                receipt.CVM = txn.getCvm() != null ? txn.getCvm() : "NONE";
                receipt.ApplicationId = txn.getAid() != null ? txn.getAid() : "";
                receipt.ApplicationLabel = txn.getApplicationLabel() != null ? txn.getApplicationLabel() : "";
                receipt.CardATC = String.valueOf(txn.getAtc());
                receipt.HostResponseCode = txn.getResponseCode() != null ? txn.getResponseCode() : "00";
                receipt.HostResponse = txn.getHostResponse() != null ? txn.getHostResponse() : "Approved";

                // Populate fuel transaction details
                if (fuelTxn != null) {
                    // Use FuelTransaction ID as the transaction number (unique per transaction)
                    // transSeqNumber is the controller sequence which may not be unique across sessions
                    receipt.FuelTransactionNumber = String.valueOf(fuelTxn.getId());
                    receipt.FuelPumpNumber = String.valueOf(fuelTxn.getPumpNumber());
                    receipt.FuelVolume = String.valueOf(fuelTxn.getVolume() / 100.0);
                    // Fuel value is a money amount; format consistently with 2 decimal places
                    double fuelValueDollars = fuelTxn.getMoney() / 100.0;
                    receipt.FuelValue = String.format(Locale.US, "%.2f", fuelValueDollars);
                    receipt.VehicleRegistration = fuelTxn.getVehicleRegistration() != null ? fuelTxn.getVehicleRegistration() : "";
                    receipt.VehicleOdometer = fuelTxn.getVehicleOdometer() != null ? fuelTxn.getVehicleOdometer() : "";

                    // Get fuel grade name from configuration
                    String gradeKey = "FG_" + String.format("%1$" + 2 + "s", fuelTxn.getGradeId()).replace(' ', '0');
                    Configuration gradeConfig = configurationRepository.getConfigurationByName(gradeKey);
                    receipt.FuelGradeName = (gradeConfig != null && gradeConfig.getValue() != null) ? gradeConfig.getValue() : "Regular";

                    // Get fuel price per litre
                    double volumeInLitres = fuelTxn.getVolume() / 100.0;
                    if (volumeInLitres > 0) {
                        receipt.FuelPricePerLitre = String.valueOf(fuelTxn.getPrice() / 1000.0);
                    } else {
                        receipt.FuelPricePerLitre = "0.00";
                    }
                } else {
                    // Provide defaults if fuel transaction is not available
                    receipt.FuelTransactionNumber = "0";
                    receipt.FuelPumpNumber = "0";
                    receipt.FuelVolume = "0";
                    receipt.FuelValue = "0.00";
                    receipt.FuelGradeName = "Regular";
                    receipt.FuelPricePerLitre = "0.00";
                }

                // Populate store details from configuration
                Configuration storeNameConfig = configurationRepository.getConfigurationByName("store_name");
                receipt.StoreName = (storeNameConfig != null && storeNameConfig.getValue() != null) ? storeNameConfig.getValue() : "SmartFuel";

                Configuration storeAbnConfig = configurationRepository.getConfigurationByName("store_abn");
                receipt.StoreABN = (storeAbnConfig != null && storeAbnConfig.getValue() != null) ? storeAbnConfig.getValue() : "00000000000";

                Configuration storeAddressConfig = configurationRepository.getConfigurationByName("store_address");
                String address = (storeAddressConfig != null && storeAddressConfig.getValue() != null) ? storeAddressConfig.getValue() : "123 Main Street";
                receipt.StoreAddress1 = address;
                receipt.StoreAddress2 = "Suite 100";

                Configuration storeCityConfig = configurationRepository.getConfigurationByName("store_city");
                receipt.StoreCity = (storeCityConfig != null && storeCityConfig.getValue() != null) ? storeCityConfig.getValue() : "Sydney";

                Configuration storeStateConfig = configurationRepository.getConfigurationByName("store_state");
                receipt.StoreState = (storeStateConfig != null && storeStateConfig.getValue() != null) ? storeStateConfig.getValue() : "NSW";

                Configuration storePostalConfig = configurationRepository.getConfigurationByName("store_postal_code");
                receipt.StorePostalCode = (storePostalConfig != null && storePostalConfig.getValue() != null) ? storePostalConfig.getValue() : "2000";

                Configuration kioskNameConfig = configurationRepository.getConfigurationByName("kiosk_name");
                receipt.KioskName = (kioskNameConfig != null && kioskNameConfig.getValue() != null) ? kioskNameConfig.getValue() : "Kiosk 1";

                // Set reward discount fields to 0 if not available
                receipt.RewardTotalDiscount = "0";
                receipt.RewardDiscountPerLiter = "0";

                Log.i("SendTransactionReceipt", "Sending receipt via API to: " + email);
                Log.i("SendTransactionReceipt", "CardReceipt TerminalTransactionId: " + receipt.TerminalTransactionId);
                Log.i("SendTransactionReceipt", "CardReceipt TransactionDateTime: " + receipt.TransactionDateTime);
                Log.i("SendTransactionReceipt", "CardReceipt TransactionStatus: " + receipt.TransactionStatus);
                Log.i("SendTransactionReceipt", "CardReceipt TransactionFinalAmount: " + receipt.TransactionFinalAmount);
                Log.i("SendTransactionReceipt", "CardReceipt CardSignature: " + receipt.CardSignature);
                Log.i("SendTransactionReceipt", "CardReceipt TID: " + receipt.TID);
                Log.i("SendTransactionReceipt", "CardReceipt STAN: " + receipt.STAN);
                Log.i("SendTransactionReceipt", "CardReceipt AuthorisationId: " + receipt.AuthorisationId);
                Log.i("SendTransactionReceipt", "CardReceipt InvoiceFooter length: " + (receipt.InvoiceFooter != null ? receipt.InvoiceFooter.length() : "null"));
                try {
                    ApiServiceHelper.executeAPI(kioskApiService.sendTransactionReceipt(receipt, email));
                    Log.i("SendTransactionReceipt", "Email sent successfully to: " + email);
                } catch (ApiException apiEx) {
                    String errorMsg = "API error sending email: " + (apiEx.getMessage() != null ? apiEx.getMessage() : "Unknown error");
                    Log.e("SendTransactionReceipt", errorMsg, apiEx);
                    notifyEmailSendingFailed(errorMsg);
                }

            } catch (Exception e) {
                String errorMsg = "Error sending transaction receipt: " + (e.getMessage() != null ? e.getMessage() : "Unknown error");
                Log.e("SendTransactionReceipt", errorMsg, e);
                notifyEmailSendingFailed(errorMsg);
            }
        });
        thread.start();
    }

    /**
     * Notify the UI that email sending has failed
     * This callback is used to display error messages to the user on the keyboard screen
     */
    private void notifyEmailSendingFailed(String errorMessage) {
        try {
            Log.e("SendTransactionReceipt", "Notifying email sending failure: " + errorMessage);
            if (serviceEvents != null) {
                serviceEvents.emailSendingFailed(errorMessage);
            } else {
                Log.e("SendTransactionReceipt", "Service events is null, cannot notify email failure");
            }
        } catch (Exception e) {
            Log.e("SendTransactionReceipt", "Error notifying email sending failure", e);
        }
    }

    public void printTransactionReceipt(long transactionNo) {
        Thread thread = new Thread(() -> {
            try {
                List<Integer> ttidList = new ArrayList<>();
                ttidList.add((int)transactionNo);
                List<String> dmgReceipts = fetchDmgReceiptData(ttidList);
                if (dmgReceipts != null && dmgReceipts.size() > 0) {
                    Log.i("PrintReceipt", "Printing receipt for transaction: " + transactionNo);
                    serviceEvents.dmgReceiptDataReady(dmgReceipts);
                }
            } catch (Exception e) {
                Log.e("PrintTransactionReceipt", e);
            }
        });
        thread.start();
    }

    public void saveReceiptDeliveryChoice(long transactionNo, String choice, String email) {
        Thread thread = new Thread(() -> {
            try {
                Log.i("SaveReceiptDeliveryChoice", "Saving receipt delivery choice for transaction: " + transactionNo + ", choice: " + choice + ", email: " + email);

                Transaction txn = transactionRepository.getTransactionById(transactionNo);
                if (txn == null) {
                    Log.e("SaveReceiptDeliveryChoice", "Transaction not found for transaction ID: " + transactionNo);
                    return;
                }

                // Set receipt delivery choice and email address
                txn.setReceiptDeliveryChoice(choice);
                if (email != null && !email.trim().isEmpty()) {
                    txn.setReceiptEmailAddress(email);
                }

                // Get fuel transaction and save both together
                FuelTransaction fTxn = transactionRepository.getFuelTransactionById(txn.getFuelTransactionId());
                if (fTxn != null) {
                    transactionRepository.saveTransaction(txn, fTxn);
                    Log.i("SaveReceiptDeliveryChoice", "Receipt delivery choice saved: " + choice + ", email: " + email);
                } else {
                    Log.e("SaveReceiptDeliveryChoice", "Fuel transaction not found for transaction ID: " + transactionNo);
                }
            } catch (Exception e) {
                Log.e("SaveReceiptDeliveryChoice", "Error saving receipt delivery choice", e);
            }
        });
        thread.start();
    }

    public String[] getParameterizedFuelPoint() throws InterruptedException {
        AtomicReference<String> atomicReference = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            String fuelPoints = configurationRepository.getConfigurationByName("configured_fuel_point").getValue();
            atomicReference.set(fuelPoints);
        });
        thread.start();
        thread.join();
        String ret = atomicReference.get();
        if(ret != null && !ret.trim().equals(""))
            return ret.trim().split(",");
        else
            return null;
    }

    public String getConfiguration(String name, String defaultValue){
        synchronized (this) {
            AtomicReference<String> atomicReference = new AtomicReference<>();
            Thread thread = new Thread(() -> {
                Configuration conf = null;
                try {
                    conf = configurationRepository.getConfigurationByName(name);
                } catch (Exception e) {
                    Log.e("getConfiguration", e);
                }
                if (conf != null && conf.getValue() != null && !conf.getValue().isEmpty())
                    atomicReference.set(conf.getValue());
                else
                    atomicReference.set(defaultValue);
            });
            thread.start();
            try {
                thread.join();
                return atomicReference.get();
            } catch (InterruptedException e) {
                Log.e("getConfiguration", e);
            }
            return defaultValue;
        }
    }

    public void initialiseTransaction(String pumpNo, long transactionAmount) throws InterruptedException {
        // Run off the UI thread to avoid Room main-thread access exceptions
        new Thread(() -> {
            try {
                String serviceType = getConfiguration("payment_service_type", "");
                if ("DMG".equalsIgnoreCase(serviceType)) {
                    try {
                        // Preflight: validate DMG credentials exist so we can show a friendly error instead of crashing
                        SecureConfigStore secure = new SecureConfigStore(this, configurationRepository);
                        String sale = secure.decryptString("dmg.sale_id");
                        String poi  = secure.decryptString("dmg.poi_id");
                        String kek  = secure.decryptString("dmg.kek");

	                        // Workaround for devices where AndroidKeyStore is unavailable or wiped:
	                        // fall back to plain config values when secure storage returns null/empty.
	                        Configuration saleCfg = configurationRepository.getConfigurationByName("dmg.sale_id");
	                        Configuration poiCfg  = configurationRepository.getConfigurationByName("dmg.poi_id");
	                        Configuration kekCfg  = configurationRepository.getConfigurationByName("dmg.kek");
	                        if ((sale == null || sale.isEmpty()) && saleCfg != null && saleCfg.getValue() != null && !saleCfg.getValue().isEmpty()) {
	                            sale = saleCfg.getValue();
	                        }
	                        if ((poi == null || poi.isEmpty()) && poiCfg != null && poiCfg.getValue() != null && !poiCfg.getValue().isEmpty()) {
	                            poi = poiCfg.getValue();
	                        }
	                        if ((kek == null || kek.isEmpty()) && kekCfg != null && kekCfg.getValue() != null && !kekCfg.getValue().isEmpty()) {
	                            kek = kekCfg.getValue();
	                        }

	                        if (sale == null || sale.isEmpty() || poi == null || poi.isEmpty() || kek == null || kek.isEmpty()) {
                            String missing = "";
                            if (sale == null || sale.isEmpty()) missing += "SaleID ";
                            if (poi == null  || poi.isEmpty())  missing += "POIID ";
                            if (kek == null  || kek.isEmpty())  missing += "KEK ";
                            String msg = "DMG is not configured (missing: " + missing.trim() + ")";
                            try { serviceEvents.systemError(msg, new IllegalStateException(msg)); } catch (Throwable ignored) {}
                            return;
                        }

                        if (dmgPreauthManager == null) {
                            dmgPreauthManager = new DmgPreauthManager(
                                    this,
                                    configurationRepository,
                                    this.serviceEvents,
                                    secure,
                                    dmgPaymentRepository
                            );
                            try { dmgPreauthManager.ensureLoggedInOnStartup(); } catch (Throwable ignored) {}
                        }
                        String gradeId = forecourtLogic.getSelectedGrade(posId, Integer.parseInt(pumpNo));
                        dmgPreauthManager.startPreauth(pumpNo, gradeId, transactionAmount);
                    } catch (Exception e) {
                        Log.e("initialiseTransaction", e);
                        String friendly = (e.getClass().getSimpleName().contains("UnknownHost") || e.getClass().getSimpleName().contains("Connect"))
                                ? "DMG failed to connect"
                                : "DMG payment failed to start";
                        try { serviceEvents.systemError(friendly, e); } catch (Throwable ignored) {}
                    }
                } else {
                    // For non-DMG payments, also pass the selected grade for transaction matching
                    String gradeId = forecourtLogic.getSelectedGrade(posId, Integer.parseInt(pumpNo));
                    Log.d("OPTService.initialiseTransaction", "SF-56 Grade Retrieval:");
                    Log.d("OPTService.initialiseTransaction", "  pumpNo=" + pumpNo);
                    Log.d("OPTService.initialiseTransaction", "  retrievedGradeId='" + gradeId + "'");
                    if (gradeId == null || gradeId.isEmpty()) {
                        Log.w("OPTService.initialiseTransaction", "  ⚠ Grade is null/empty - transaction will have no grade filter!");
                    }
                    transactionLogic.initialiseTransaction(pumpNo, transactionAmount, gradeId);
                }
            } catch (Exception ex) {
                Log.e("initialiseTransaction", ex);
                try { serviceEvents.systemError("Payment failed to start", ex); } catch (Throwable ignored) {}
            }
        }).start();
    }
    public void setSelectedGrade(String pumpNo, String gradeId) {
        forecourtLogic.setSelectedGrade(posId, Integer.parseInt(pumpNo), gradeId);
    }


    public void validateTransaction(long externalReference, String im30Reference, AccountCardCapabilities capabilities) {
        transactionLogic.validateTransaction(externalReference, im30Reference, capabilities);
    }

    public void validateRewardCard(long externalReference, String track2) {
        transactionLogic.validateRewardCard(externalReference, track2);
    }

    public void initialiseReceipt() throws InterruptedException {
        transactionLogic.initialiseReceipt();
    }

    public void initialiseMagnetic() throws InterruptedException {
        transactionLogic.initialiseMagnetic();
    }

    public void cancelCardTransaction() throws InterruptedException {
        transactionLogic.cancelCardTransaction();
    }

    public void cancelCardTransaction(String pumpNo) throws InterruptedException {
        cancelCardTransaction(pumpNo, "User Cancelled");
    }

    public void cancelCardTransaction(String pumpNo, String reason) throws InterruptedException {
        try {
            String serviceType = getConfiguration("payment_service_type", "");
            if ("DMG".equalsIgnoreCase(serviceType)) {
                // Guard: if a DMG pre-auth has already been approved and we are waiting on the forecourt,
                // ignore UI-driven inactivity cancels to comply with DMG spec (do not Abort unless there's an actual comms error).
                boolean suppress = false;
                try {
                    int terminalId = posId;
                    int pump = -1;
                    try { pump = Integer.parseInt(pumpNo); } catch (Throwable ignored) {}
                    int status = com.smartfuel.service.enums.transaction.TransactionStatus.CARD_AUTHORIZED.getState();
                    com.smartfuel.service.sqlite.models.Transaction currentTrx = null;
                    try {
                        if (pump > 0) {
                            currentTrx = transactionRepository.getCurrentTransaction(terminalId, status, pump);
                        }
                    } catch (Throwable ignored) {}
                    if (currentTrx != null && "DMG".equalsIgnoreCase(currentTrx.getProcessor())) {
                        suppress = true;
                    }
                } catch (Throwable t) { Log.w("DMG-CancelGuard", t); }

                if (suppress) {
                    Log.i("DMG-CancelGuard", "Ignoring kiosk cancel during DMG post-preauth (waiting for forecourt). reason=" + reason);
                    return;
                }

                if (dmgPreauthManager != null) {
                    dmgPreauthManager.abortCurrentTransaction(reason != null ? reason : "User Cancelled");
                }
                return;
            }
        } catch (Exception e) {
            Log.w("cancelCardTransaction", e);
        }
        transactionLogic.cancelCardTransaction(pumpNo);
    }

    public void AuthoriseWhiteCardTransaction(String whitecardUserData, String pumpNumber,
                                              long transactionAmount) {
        transactionLogic.AuthoriseWhiteCardTransaction(whitecardUserData, pumpNumber, transactionAmount);
    }

    public void AuthoriseAccountCardByBarcode(String barcode, String pumpNumber,
                                              long transactionAmount) {
        transactionLogic.AuthoriseAccountCardByBarcode(barcode, pumpNumber, transactionAmount);
    }

    public void AuthoriseAccountCardByBarcode(String barcode, String pumpNumber,
                                              long transactionAmount, String pin) {
        transactionLogic.AuthoriseAccountCardByBarcode(barcode, pumpNumber, transactionAmount, pin);
    }

    public GradePrices getConfiguredGradePrices(){
        return forecourtLogic.getConfiguredGradePrices();
    }

    public void ProceedPrepaidTransaction(long transactionId) throws InterruptedException {
        forecourtLogic.ProceedPrepaidTransaction(transactionId);
    }

    public ArrayList<FuelPoint> getConfiguredFuelPoints(){

        String[] fuelPointsParam = new String[0];
        try {
            fuelPointsParam = getParameterizedFuelPoint();
        } catch (InterruptedException e) {
            Log.e("getConfiguredFuelPoints", e);
        }

        //forecourt refactor
        ArrayList<FuelPoint> fuelPoints = forecourtLogic.getConfiguredFuelPoints();

        if (fuelPointsParam != null && fuelPointsParam.length > 0) {
            List<String> fuelPointsParamList = Arrays.asList(fuelPointsParam);
            fuelPoints =
                    fuelPoints.stream()
                            .filter(e -> fuelPointsParamList.contains(e.getId()))
                            .collect(Collectors
                                    .toCollection(ArrayList::new));
        }

        return fuelPoints;
    }

    public void publishKioskTransaction(Transaction transaction){
        try {
            transactionLogic.publishKioskTransaction(transaction);
        } catch (ApiException e) {
            Log.e("Publish Transaction Failed", e);
            this.serviceEvents.systemError("Publish Transaction Failed", e);
        }
    }

    public void checkOrphanTransactions() throws IOException, ConnectionException {
        transactionLogic.checkOrphanTransactions();
    }

    public void Error(Throwable throwable) {
        forecourtLogic.Error(throwable);
    }

    public void exportKioskTransactions() {
        // create an instance of POSMaster
        try {
            POSMaster p = new POSMaster
                    (
                            configurationRepository.getConfigurationByName("posmaster_host").getValue(),
                            configurationRepository.getConfigurationByName("store_id").getValue(),
                            configurationRepository.getConfigurationByName("posmaster_username").getValue(),
                            configurationRepository.getConfigurationByName("posmaster_password").getValue(),
                            configurationRepository.getConfigurationByName("ftp_host").getValue(),
                            configurationRepository.getConfigurationByName("ftp_username").getValue(),
                            configurationRepository.getConfigurationByName("ftp_password").getValue()
                    );
            //get data from local SQL
            // PosMaster - Orders
            // PosMaster - Order Items
            // PosMaster - Transactions
            // PosMaster - FuelTransactions
            OPTExport exportData = this.transactionRepository.getPosMasterOrders(configurationRepository.getConfigurationByName("pos_id").getValue());
            // send transaction data to POSMaster - if there are transactions to send
            if (exportData.getTransactions().size() > 0) {
                boolean uploadResult = p.TransactionDataUpload(getBaseContext(), exportData);
                if (uploadResult) {
                    transactionRepository.setTransactionExported(exportData.getOrderIds());
                }
            }
        } catch (MalformedURLException e) {
            Log.e("exportKioskTransactions", e);
        }

    }

    public void publishKioskTransactions() {
        if (!this.kioskExporting) {
            this.kioskExporting = true;
            for (Transaction transaction : this.transactionRepository.getTransactionsForPublish()) {
                if(transaction!=null)
                    publishKioskTransaction(transaction);
            }
            this.kioskExporting = false;
        }
    }

    public void uploadKioskDatabase() throws IOException, ApiException {
        String zipFile = createDbBackupZip();
        uploadFileKiosk(zipFile);
    }
    private void uploadFileKiosk(String filePath) throws ApiException {
        File file = new File(filePath);
        RequestBody requestFile =
                RequestBody.create(
                        MediaType.parse("application/x-zip-compressed"),
                        file
                );

        MultipartBody.Part body =
                MultipartBody.Part.createFormData("file", file.getName(), requestFile);

        try {
            ApiServiceHelper.executeAPI(this.kioskApiService.upload(body));
        }catch (ApiException e){
            throw e;
        }finally {
            file.delete();
        }
    }

    private String createDbBackupZip() throws IOException {
        File file = getDatabasePath("opt-db");
        file = new File(file.getParent());
        File[] files = file.listFiles();
        String zipFileName = file.getAbsolutePath() + "/" + (new SimpleDateFormat("yyyy-MM-dd_HHmmss")).format(new Date()) + ".zip";
        Integer BUFFER = 1024;
        BufferedInputStream origin = null;
        FileOutputStream dest = new FileOutputStream(zipFileName);
        ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(
                dest));
        byte data[] = new byte[BUFFER];
        for (File f : files) {
            Log.v("Compress", "Adding: " + f.getPath());
            FileInputStream fi = new FileInputStream(f);

            origin = new BufferedInputStream(fi, BUFFER);

            ZipEntry entry = new ZipEntry(f.getName());
            out.putNextEntry(entry);
            int count;

            while ((count = origin.read(data, 0, BUFFER)) != -1) {
                out.write(data, 0, count);
            }
            origin.close();
        }

        out.close();

        return zipFileName;
    }

    private void ignoreSSL() {
        if(BuildConfig.DEBUG) {
            try {
                // Create a trust manager that does not validate certificate chains
                TrustManager[] trustAllCerts = new TrustManager[]{
                        new X509TrustManager() {
                            public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                                return new X509Certificate[0];
                            }

                            public void checkClientTrusted(
                                    java.security.cert.X509Certificate[] certs, String authType) {
                            }

                            public void checkServerTrusted(
                                    java.security.cert.X509Certificate[] certs, String authType) {
                            }
                        }
                };

                // Install the all-trusting trust manager
                SSLContext sc = SSLContext.getInstance("SSL");
                sc.init(null, trustAllCerts, new java.security.SecureRandom());
                HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());

                // Create a hostname verifier that does not validate hostname
                HostnameVerifier allHostsValid = new HostnameVerifier() {
                    public boolean verify(String hostname, SSLSession session) {

                        return true;
                    }
                };

                // Install the all-trusting host verifier
                HttpsURLConnection.setDefaultHostnameVerifier(allHostsValid);
            } catch (Exception e) {
                Log.e("ignoreSSL", e);
            }
        }
    }

    private void fetchAndStoreDmgConfig() throws ApiException {
        // Best-effort: read non-secrets from config and store encrypted copies; fetch KEK via device secret endpoint
        try {
            SecureConfigStore secure = new SecureConfigStore(this, configurationRepository);

            // Read environment (non-secret) propagated from OPT API
            Configuration envCfg = configurationRepository.getConfigurationByName("dmg.environment");
            String env = envCfg != null ? envCfg.getValue() : null;
            boolean isTestEnv = env != null && (env.equalsIgnoreCase("Test") || env.equalsIgnoreCase("Sandbox") || env.equalsIgnoreCase("Dev"));

	            // Detect environment change and invalidate cached credentials if needed
	            Configuration lastEnvCfg = configurationRepository.getConfigurationByName("dmg.environment.current");
	            if (env != null && lastEnvCfg != null && lastEnvCfg.getValue() != null && !lastEnvCfg.getValue().isEmpty()
	                    && !env.equalsIgnoreCase(lastEnvCfg.getValue())) {
	                Log.w("DMGConfig", "Environment changed from " + lastEnvCfg.getValue() + " to " + env + ". Clearing cached DMG credentials; re-pair required.");
	                // Clear locally cached values (encrypted and plain) so DMG ops cannot proceed until re-paired
	                configurationRepository.addConfiguration(new Configuration("dmg.sale_id.iv", ""));
	                configurationRepository.addConfiguration(new Configuration("dmg.sale_id.ct", ""));
	                configurationRepository.addConfiguration(new Configuration("dmg.poi_id.iv", ""));
	                configurationRepository.addConfiguration(new Configuration("dmg.poi_id.ct", ""));
	                configurationRepository.addConfiguration(new Configuration("dmg.kek.iv", ""));
	                configurationRepository.addConfiguration(new Configuration("dmg.kek.ct", ""));
	                configurationRepository.addConfiguration(new Configuration("dmg.kek", ""));
	            }
            if (env != null) {
                configurationRepository.addConfiguration(new Configuration("dmg.environment.current", env));
            }

            // Read SaleID and POIID (non-secrets)
            Configuration sale = configurationRepository.getConfigurationByName("dmg.sale_id");
            Configuration poi = configurationRepository.getConfigurationByName("dmg.poi_id");
            if (sale != null && sale.getValue() != null && !sale.getValue().isEmpty())
                secure.storeEncrypted("dmg.sale_id", sale.getValue());
            if (poi != null && poi.getValue() != null && !poi.getValue().isEmpty())
                secure.storeEncrypted("dmg.poi_id", poi.getValue());



            // Log a non-secret snapshot for diagnostics
            String envDisplay = env != null ? env : "Unknown";
            String saleDisplay = (sale != null && sale.getValue() != null && !sale.getValue().isEmpty()) ? sale.getValue() : "(missing)";
            String poiDisplay  = (poi  != null && poi.getValue()  != null && !poi.getValue().isEmpty())  ? poi.getValue()  : "(missing)";
            Log.i("DMGConfig", "Environment=" + envDisplay + ", SaleID=" + saleDisplay + ", POIID=" + poiDisplay + ", ServiceID=" + posId);

            // Read POSMaster-configured FuelProductCode per FG first (FG_01..FG_09)
            for (int i = 1; i <= 9; i++) {
                String pid = String.format("dmg.fuelcode.FG_%02d", i);
                Configuration cfg = configurationRepository.getConfigurationByName(pid);
                if (cfg != null && cfg.getValue() != null && !cfg.getValue().isEmpty()) {
                    secure.storeEncrypted(pid, cfg.getValue());
                }
            }
            // Read local ProductCode per FG (FG_01..FG_09) for DMG SaleItem.ProductCode
            for (int i = 1; i <= 9; i++) {
                String pidLocal = String.format("product_code.FG_%02d", i);
                Configuration cfgLocal = configurationRepository.getConfigurationByName(pidLocal);
                if (cfgLocal != null && cfgLocal.getValue() != null && !cfgLocal.getValue().isEmpty()) {
                    secure.storeEncrypted(pidLocal, cfgLocal.getValue());
                }
            }


	            // Fetch KEK for this device
	            KioskSecretValueResponse resp = ApiServiceHelper.executeAPI(
	                    this.kioskApiService.getDeviceSecret("dmg.kek")
	            );
	            if (resp != null && resp.getValue() != null && !resp.getValue().isEmpty()) {
	                // Always persist a plain local fallback so we can keep working even if AndroidKeyStore breaks.
	                configurationRepository.addConfiguration(new Configuration("dmg.kek", resp.getValue()));
	                // Best-effort encrypted copy via AndroidKeyStore (may fail silently on some devices)
	                secure.storeEncrypted("dmg.kek", resp.getValue());
	            }
        } catch (ApiException e) {
            // Surface API exceptions to caller so startup can decide; others are swallowed
            throw e;
        } catch (Exception e) {
            Log.w("DMGConfigStore", e);
        }
    }


    // Called by DMG manager on successful Pre-Authorisation to create local transaction, link DmgPayment, and authorise pump
    public void onDmgPreauthApproved(String serviceId, String pumpNo, long authorisedAmountCents, String cardSignature, DmgCardAcquirerData cardData) {
        new Thread(() -> {
            try {
                com.smartfuel.service.sqlite.models.Transaction trx = new com.smartfuel.service.sqlite.models.Transaction();
                com.smartfuel.service.sqlite.models.FuelTransaction fTrx = new com.smartfuel.service.sqlite.models.FuelTransaction();

                int currencyId = Integer.parseInt(configurationRepository.getConfigurationByName("store_currency").getValue());
                fTrx.setPumpNumber(Integer.parseInt(pumpNo));
                fTrx.setMoney(authorisedAmountCents);

                // SF-56 DEBUG: Log DMG preauth transaction creation
                Log.d("OPTService.onDmgPreauthApproved", "SF-56 DMG Preauth Transaction Creation:");
                Log.d("OPTService.onDmgPreauthApproved", "  pumpNo=" + pumpNo);

                // SF-56 FIX: Retrieve and set the selected grade for transaction matching
                String gradeId = forecourtLogic.getSelectedGrade(posId, Integer.parseInt(pumpNo));
                Log.d("OPTService.onDmgPreauthApproved", "  retrievedGradeId='" + gradeId + "'");

                if (gradeId != null && !gradeId.isEmpty()) {
                    String formattedGradeId = String.format("%1$" + 2 + "s", gradeId).replace(' ', '0');
                    fTrx.setGradeId(formattedGradeId);
                    Log.d("OPTService.onDmgPreauthApproved", "  formattedGradeId='" + formattedGradeId + "' (saved to FuelTransaction)");
                } else {
                    Log.w("OPTService.onDmgPreauthApproved", "  ⚠ Grade is null/empty - transaction will have NULL gradeId!");
                }

                trx.setAuthorisedAmount(authorisedAmountCents);
                trx.setCurrency(currencyId);
                trx.setStatus(com.smartfuel.service.enums.transaction.TransactionStatus.CARD_AUTHORIZED.getState());
                trx.setTerminalId(posId);
                // Use consistent processor code for DMG so downstream logic (ForecourtLogic) can detect and trigger DMG flows
                trx.setProcessor("DMG");
                trx.setAccountType("CARD");
                trx.setType(com.smartfuel.service.enums.transaction.TransactionType.SALE.getType());
                trx.setTime(System.currentTimeMillis());

                if (cardSignature != null && !cardSignature.isEmpty()) { trx.setCardSignature(cardSignature); }
                if (cardData != null) { trx.importDmgCardData(cardData); }

                // SF-56 DEBUG: Log FuelTransaction state BEFORE saving
                Log.d("OPTService.onDmgPreauthApproved", "  BEFORE saveTransaction: fTrx.gradeId='" + fTrx.getGradeId() + "', fTrx.pumpNumber=" + fTrx.getPumpNumber() + ", fTrx.money=" + fTrx.getMoney());

                long trxId = transactionRepository.saveTransaction(trx, fTrx);
                if (trx.getId() <= 0) trx.setId(trxId);

                // Generate TerminalTransactionId: posId + "00" + transaction ID (same formula as DB trigger)
                // The DB trigger may not exist on migrated databases, so set it explicitly
                int terminalTransactionId = Integer.parseInt(String.valueOf(posId) + "00" + String.valueOf(trxId));
                trx.setTerminalTransactionId(terminalTransactionId);
                // Save again to persist the TerminalTransactionId
                transactionRepository.saveTransaction(trx, fTrx);

                // SF-56 DEBUG: Confirm transaction was saved with gradeId
                Log.d("OPTService.onDmgPreauthApproved", "  AFTER saveTransaction: trxId=" + trxId + ", fuelTrxId=" + trx.getFuelTransactionId() + ", fTrx.gradeId='" + fTrx.getGradeId() + "'");

                // SF-56 DEBUG: Verify transaction was actually saved to database
                try {
                    // Use trx.getFuelTransactionId() (not trxId which is the Transaction ID)
                    com.smartfuel.service.sqlite.models.FuelTransaction savedFTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                    if (savedFTrx != null) {
                        Log.d("OPTService.onDmgPreauthApproved", "  VERIFIED from DB: savedFTrx.gradeId='" + savedFTrx.getGradeId() + "', savedFTrx.pumpNumber=" + savedFTrx.getPumpNumber());
                    } else {
                        Log.e("OPTService.onDmgPreauthApproved", "  ERROR: FuelTransaction NOT found in database after save! fuelTrxId=" + trx.getFuelTransactionId());
                    }
                } catch (Exception e) {
                    Log.e("OPTService.onDmgPreauthApproved", "  ERROR verifying saved transaction: " + e.getMessage());
                }

                // Link DmgPayment -> Transaction by ServiceID
                try { if (dmgPaymentRepository != null && serviceId != null) dmgPaymentRepository.linkTransaction(serviceId, trx.getId()); } catch (Throwable linkEx) { Log.w("DMG-Link", linkEx); }

                // Audit (best-effort)
                try {
                    com.smartfuel.service.models.kiosk.request.TransactionAuditRequest.send(kioskApiService, trx, fTrx, configurationRepository);
                } catch (Throwable t) { Log.w("DMG-Audit", t); }

                // Signal that terminal transaction is complete - stop 60s watchdog BEFORE display update
                try {
                    if (serviceEvents != null) serviceEvents.dmgTerminalTransactionComplete();
                } catch (Throwable ignored) {}

                // Clear terminal prompt on kiosk and show authorised status
                try {
                    if (serviceEvents != null) serviceEvents.dmgDisplayUpdate("Payment authorised - preparing pump", "Status");
                } catch (Throwable ignored) {}



                // SF-56 FIX: Authorise the pump with the selected grade (not hardcoded "0")
                String gradeForPump = (gradeId != null && !gradeId.isEmpty()) ? gradeId : "0";
                Log.d("OPTService.onDmgPreauthApproved", "  Calling PreparePrepaidTransaction with gradeId='" + gradeForPump + "'");
                forecourtLogic.PreparePrepaidTransaction(String.valueOf(posId), pumpNo, gradeForPump, String.valueOf(authorisedAmountCents));
            } catch (Throwable t) {
                Log.e("onDmgPreauthApproved", t);
                try { serviceEvents.systemError("Transaction Failed", t); } catch (Throwable ignore) {}
            }
        }).start();
    }

    // Trigger DMG Completion (Capture) for a local transaction
    public void requestDmgCapture(long transactionId, long finalAmountCents) {
        try {
            if (dmgPreauthManager != null) {
                dmgPreauthManager.captureByTransaction(transactionId, finalAmountCents);
            }
        } catch (Throwable t) { Log.w("requestDmgCapture", t); }
    }

	    // Trigger DMG Void (Preauth Reversal) for a local transaction
	    // DMG Fusion Cloud VoidReversal must not be called at all (per DMG request on 04/12/2025),
	    // so this method is now a no-op kept only for backward-compatible call sites.
	    public void requestDmgVoid(long transactionId) {
	        Log.i("DMG-Void", "requestDmgVoid(" + transactionId + ") ignored; DMG VoidReversal disabled by request");
	        // Intentionally do not call dmgPreauthManager.voidByTransaction(transactionId);
	    }

    // Called by DmgPreauthManager when Completion succeeds
    public void onDmgCaptureComplete(long transactionId) {
        new Thread(() -> {
            try {
                com.smartfuel.service.sqlite.models.Transaction trx = transactionRepository.getTransactionById(transactionId);
                com.smartfuel.service.sqlite.models.FuelTransaction fTrx = (trx != null) ? transactionRepository.getFuelTransactionById(trx.getFuelTransactionId()) : null;
                if (trx == null || fTrx == null) return;
                trx.setStatus(com.smartfuel.service.enums.transaction.TransactionStatus.CARD_CAPTURED.getState());
                // Persist and send a final audit with CARD_CAPTURED status so kiosk can see DMG completion
                TransactionAuditRequest.send(kioskApiService, trx, fTrx, configurationRepository);
                transactionRepository.saveTransaction(trx, fTrx);

                // Execute receipt delivery based on saved choice (Email/Print/None)
                executeReceiptDelivery(transactionId, trx);

                if (serviceEvents != null) serviceEvents.paymentComplete(trx);
            } catch (Throwable t) { Log.e("onDmgCaptureComplete", t); }
        }).start();
    }

    // Called by DmgPreauthManager when Reversal (Void) succeeds
    public void onDmgVoidComplete(long transactionId) {
        new Thread(() -> {
            try {
                com.smartfuel.service.sqlite.models.Transaction trx = transactionRepository.getTransactionById(transactionId);
                com.smartfuel.service.sqlite.models.FuelTransaction fTrx = (trx != null) ? transactionRepository.getFuelTransactionById(trx.getFuelTransactionId()) : null;
                if (trx == null || fTrx == null) return;
                trx.setStatus(com.smartfuel.service.enums.transaction.TransactionStatus.CARD_REVERSED.getState());
                // Mirror capture path: persist and send a final audit so kiosk can see the reversal outcome
                TransactionAuditRequest.send(kioskApiService, trx, fTrx, configurationRepository);
                transactionRepository.saveTransaction(trx, fTrx);
            } catch (Throwable t) { Log.e("onDmgVoidComplete", t); }
        }).start();
    }
    // Called by DmgPreauthManager when Completion (Capture) fails
    public void onDmgCaptureFailed(long transactionId, String reason) {
        new Thread(() -> {
            try {
                com.smartfuel.service.sqlite.models.Transaction trx = transactionRepository.getTransactionById(transactionId);
                com.smartfuel.service.sqlite.models.FuelTransaction fTrx = (trx != null) ? transactionRepository.getFuelTransactionById(trx.getFuelTransactionId()) : null;
                if (trx == null || fTrx == null) return;
                trx.setStatus(com.smartfuel.service.enums.transaction.TransactionStatus.CARD_CAPTURE_REJECTED.getState());
                // Send audit with CARD_CAPTURE_REJECTED status so kiosk knows the capture failed
                TransactionAuditRequest.send(kioskApiService, trx, fTrx, configurationRepository);
                transactionRepository.saveTransaction(trx, fTrx);

                // Execute receipt delivery even on Completion failure (if response was received with receipt data)
                executeReceiptDelivery(transactionId, trx);

                if (serviceEvents != null) serviceEvents.cardTransactionDeclined(reason != null ? reason : "Capture Declined", "");
            } catch (Throwable t) { Log.e("onDmgCaptureFailed", t); }
        }).start();
    }

    // Called by DmgPreauthManager when Reversal (Void) fails
    public void onDmgVoidFailed(long transactionId, String reason) {
        new Thread(() -> {
            try {
                com.smartfuel.service.sqlite.models.Transaction trx = transactionRepository.getTransactionById(transactionId);
                com.smartfuel.service.sqlite.models.FuelTransaction fTrx = (trx != null) ? transactionRepository.getFuelTransactionById(trx.getFuelTransactionId()) : null;
                if (trx == null || fTrx == null) return;
                trx.setStatus(com.smartfuel.service.enums.transaction.TransactionStatus.CARD_REVERSAL_REJECTED.getState());
                // Send audit with CARD_REVERSAL_REJECTED status so kiosk knows the void failed
                TransactionAuditRequest.send(kioskApiService, trx, fTrx, configurationRepository);
                transactionRepository.saveTransaction(trx, fTrx);
                if (serviceEvents != null) serviceEvents.cardTransactionDeclined(reason != null ? reason : "Void Declined", "");
            } catch (Throwable t) { Log.e("onDmgVoidFailed", t); }
        }).start();
    }

    // Execute receipt delivery (Email/Print/None) based on saved choice during Completion
    // Called after both successful and failed Completion responses (if receipt data is available)
    // Public so it can be called from ForecourtLogic for Fake terminal failure scenarios
    public void executeReceiptDelivery(long transactionId, com.smartfuel.service.sqlite.models.Transaction trx) {
        try {
            String choice = trx.getReceiptDeliveryChoice();
            String email = trx.getReceiptEmailAddress();

            Log.i("ExecuteReceiptDelivery", "Processing receipt delivery for transaction: " + transactionId + ", choice: " + choice);

            if (choice == null || choice.trim().isEmpty()) {
                Log.i("ExecuteReceiptDelivery", "No receipt delivery choice saved, skipping");
                return;
            }

            switch (choice.toLowerCase()) {
                case "email":
                    if (email != null && !email.trim().isEmpty()) {
                        Log.i("ExecuteReceiptDelivery", "Sending receipt via email to: " + email);
                        sendTransactionReceipt(transactionId, email);
                    } else {
                        Log.w("ExecuteReceiptDelivery", "Email choice selected but no email address provided");
                    }
                    break;

                // TEMPORARILY DISABLED: Print receipt functionality (2025-11-26)
                // Will be re-enabled in future release
                /*
                case "print":
                    Log.i("ExecuteReceiptDelivery", "Printing receipt");
                    printTransactionReceipt(transactionId);
                    break;
                */

                case "none":
                    Log.i("ExecuteReceiptDelivery", "No receipt delivery selected");
                    break;

                default:
                    Log.w("ExecuteReceiptDelivery", "Unknown receipt delivery choice: " + choice);
            }
        } catch (Throwable t) {
            Log.e("ExecuteReceiptDelivery", "Error executing receipt delivery", t);
            // Do not block transaction completion on receipt delivery errors
        }
    }

    @Override
    public void onDestroy() {
        try {
            if (dmgPreauthManager != null) {
                dmgPreauthManager.logoutExplicit();
            }
        } catch (Throwable t) { Log.w("DMG-Logout", t); }
        super.onDestroy();
    }






    // Helper for DMG: choose Test vs Prod based on propagated config
    private boolean isDmgTestEnvironmentCached() {
        try {
            Configuration envCfg = configurationRepository.getConfigurationByName("dmg.environment.current");
            String env = envCfg != null ? envCfg.getValue() : null;
            if (env == null || env.isEmpty()) {
                envCfg = configurationRepository.getConfigurationByName("dmg.environment");
                env = envCfg != null ? envCfg.getValue() : null;
            }
            return env != null && (env.equalsIgnoreCase("Test") || env.equalsIgnoreCase("Sandbox") || env.equalsIgnoreCase("Dev"));
        } catch (Exception e) {
            Log.w("DMGEnv", e);
            return true; // default to Test for safety
        }
    }

}