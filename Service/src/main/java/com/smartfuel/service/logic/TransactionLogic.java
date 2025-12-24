package com.smartfuel.service.logic;

import com.smartfuel.service.logger.Log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfuel.service.IKioskApiService;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.connection.ConnectionException;
import com.smartfuel.service.enums.transaction.ProcessType;
import com.smartfuel.service.enums.transaction.TransactionStatus;
import com.smartfuel.service.enums.transaction.TransactionType;

import com.smartfuel.service.models.kiosk.request.RewardCardValidRequest;
import com.smartfuel.service.models.kiosk.request.TransactionAuditRequest;
import com.smartfuel.service.models.kiosk.request.TransactionRequest;
import com.smartfuel.service.models.kiosk.request.TransactionValidateRequest;
import com.smartfuel.service.models.kiosk.request.AccountCardAuthoriseKioskRequest;
import com.smartfuel.service.models.kiosk.response.AccountCardCapabilities;
import com.smartfuel.service.models.kiosk.response.TransactionResponse;
import com.smartfuel.service.models.kiosk.response.TransactionValidateResponse;
import com.smartfuel.service.models.kiosk.response.UserResponse;
import com.smartfuel.service.models.transaction.IM30Transaction;
import com.smartfuel.service.models.transaction.WhiteCardUser;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.repository.IRewardCardDiscountRepository;
import com.smartfuel.service.repository.ITransactionRepository;
import com.smartfuel.service.sqlite.models.FuelTransaction;
import com.smartfuel.service.sqlite.models.RewardCardDiscount;
import com.smartfuel.service.sqlite.models.Transaction;
import com.smartfuel.service.transaction.CardTransactionService;
import com.smartfuel.service.utils.ApiException;
import com.smartfuel.service.utils.ApiServiceHelper;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class TransactionLogic {

    private IKioskApiService kioskApiService;
    private IConfigurationRepository configurationRepository;
    private ITransactionRepository transactionRepository;
    private IRewardCardDiscountRepository rewardCardDiscountRepository;

    private CardTransactionService cardTransactionService;
    private IServiceEvents serviceEvents;
    private ForecourtLogic<?> forecourtLogic;
    protected int posId;

    private ObjectMapper objectMapper;
    // In DMG mode we need OPTService to drive capture/void on orphan transactions
    private com.smartfuel.service.OPTService<?> optService;

    public void setOptService(com.smartfuel.service.OPTService<?> optService) {
        this.optService = optService;
    }


    private static TransactionLogic instance = null;

    public static TransactionLogic getInstance(IKioskApiService kioskApiService,
                                               IConfigurationRepository configurationRepository,
                                               ITransactionRepository transactionRepository,
                                               IRewardCardDiscountRepository rewardCardDiscountRepository,
                                               ForecourtLogic<?> forecourtLogic, ObjectMapper objectMapper, int posId) {
        if (instance == null) {
            instance = new TransactionLogic();
        }

        instance.kioskApiService = kioskApiService;
        instance.configurationRepository = configurationRepository;
        instance.transactionRepository = transactionRepository;
        instance.rewardCardDiscountRepository = rewardCardDiscountRepository;

        instance.forecourtLogic = forecourtLogic;
        instance.posId = posId;
        instance.objectMapper = objectMapper;
        return instance;
    }

    private TransactionLogic() {
    }

    public void setCardTransactionService(CardTransactionService cardTransactionService) {
        this.cardTransactionService = cardTransactionService;
    }

    public void registerClient(IServiceEvents activity) {
        this.serviceEvents = activity;
    }

    private long saveTransaction(Transaction trx, FuelTransaction fTrx){
        long trxId = transactionRepository.saveTransaction(trx, fTrx);
        if(trx.getId() <= 0)
            trx.setId(trxId);
        TransactionAuditRequest.send(kioskApiService, trx, fTrx, configurationRepository);
        return trxId;
    }

    public void initialiseTransaction(String pumpNo, long transactionAmount) throws InterruptedException {
        initialiseTransaction(pumpNo, transactionAmount, null);
    }

    public void initialiseTransaction(String pumpNo, long transactionAmount, String gradeId) throws InterruptedException {
        // save the initial transaction to local SQL and get an  OPTTerminalTransactionId
        // send the transaction data to the IM30 Terminal - read the first message response from IM30
        // pass OPTTerminalTransactionId in event data
        //Object usbService = this.getSystemService(Context.USB_SERVICE);
        //Context serviceContext = this.getBaseContext();

        Thread workerThread = new Thread(() -> {
            Transaction trx = new Transaction();
            FuelTransaction fTrx = new FuelTransaction();

            int currencyId = Integer.parseInt(configurationRepository.getConfigurationByName("store_currency").getValue());

            fTrx.setPumpNumber(Integer.parseInt(pumpNo));
            fTrx.setMoney(transactionAmount);

            // SF-56 DEBUG: Log grade initialization
            Log.d("TransactionLogic.initialiseTransaction", "SF-56 Grade Initialization:");
            Log.d("TransactionLogic.initialiseTransaction", "  pumpNo=" + pumpNo);
            Log.d("TransactionLogic.initialiseTransaction", "  rawGradeId='" + gradeId + "'");

            // Set the grade if provided (for grade-based transaction matching during fuel delivery)
            // Ensure 2-digit zero-padded format to match the format used in fuel delivery queries
            if (gradeId != null && !gradeId.isEmpty()) {
                String formattedGradeId = String.format("%1$" + 2 + "s", gradeId).replace(' ', '0');
                fTrx.setGradeId(formattedGradeId);
                Log.d("TransactionLogic.initialiseTransaction", "  formattedGradeId='" + formattedGradeId + "' (saved to FuelTransaction)");
            } else {
                Log.w("TransactionLogic.initialiseTransaction", "  ⚠ gradeId is null or empty - transaction will have NULL gradeId!");
            }

            trx.setAuthorisedAmount(transactionAmount);
            trx.setCurrency(currencyId);
            trx.setStatus(TransactionStatus.CARD_TERMINAL_INITIALISED.getState());
            trx.setTerminalId(posId);
            trx.setType(TransactionType.SALE.getType());
            trx.setTime(System.currentTimeMillis());

            long trxId = saveTransaction(trx, fTrx);

            // Generate TerminalTransactionId: posId + "00" + transaction ID (same formula as DB trigger)
            // The DB trigger may not exist on migrated databases, so set it explicitly
            int terminalTransactionId = Integer.parseInt(String.valueOf(posId) + "00" + String.valueOf(trxId));
            trx.setTerminalTransactionId(terminalTransactionId);
            saveTransaction(trx, fTrx);

            // transaction is now saved in local SQL store - we can construct message for Card Terminal
            String kioskId = configurationRepository.getConfigurationByName("kiosk_id").getValue();
            IM30Transaction im30Transaction = new IM30Transaction(kioskId, String.valueOf(trxId), transactionAmount, currencyId, ProcessType.PAYMENT);

            try {

                cardTransactionService.Initialise(im30Transaction);
            } catch (ConnectionException e) {
                Log.e("initialiseTransaction", e);
                throw new RuntimeException(e);
            }

        });
        workerThread.start();
        workerThread.join();
    }

    public void initialiseReceipt() throws InterruptedException {
        Thread workerThread = new Thread(() -> {
            // transaction is now saved in local SQL store - we can construct message for Card Terminal
            String kioskId = configurationRepository.getConfigurationByName("kiosk_id").getValue();
            IM30Transaction im30Transaction = new IM30Transaction(kioskId, null, 0, 0, ProcessType.RECEIPT);

            try {
                cardTransactionService.Initialise(im30Transaction);
            } catch (ConnectionException e) {
                Log.e("initialiseReceipt", e);
                throw new RuntimeException(e);
            }

        });
        workerThread.start();
        workerThread.join();
    }

    public void initialiseMagnetic() throws InterruptedException {
        Thread workerThread = new Thread(() -> {
            // transaction is now saved in local SQL store - we can construct message for Card Terminal
            String kioskId = configurationRepository.getConfigurationByName("kiosk_id").getValue();
            IM30Transaction im30Transaction = new IM30Transaction(kioskId, kioskId, 0, 0, ProcessType.MAGREAD);

            try {
                cardTransactionService.Initialise(im30Transaction);
            } catch (ConnectionException e) {
                Log.e("initialiseReceipt", e);
                throw new RuntimeException(e);
            }

        });
        workerThread.start();
        workerThread.join();
    }

    public void cancelCardTransaction(String pumpNo) throws InterruptedException {
        Thread workerThread = new Thread(() -> {
            int terminalId = Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue());
            Transaction currentTrx = transactionRepository.getCurrentTransaction(terminalId, TransactionStatus.CARD_TERMINAL_INITIALISED.getState(), Integer.parseInt(pumpNo));
            if (currentTrx != null)
                cancelTransaction(String.valueOf(currentTrx.getId()));
        });
        workerThread.start();
        workerThread.join();
    }

    public void cancelCardTransaction() throws InterruptedException {
        Thread workerThread = new Thread(() -> {
            cancelTransaction(null);
        });
        workerThread.start();
        workerThread.join();
    }

    private void cancelTransaction(String externalReference) {
        String kioskId = configurationRepository.getConfigurationByName("kiosk_id").getValue();
        int currencyId = Integer.parseInt(configurationRepository.getConfigurationByName("store_currency").getValue());
        IM30Transaction im30Transaction = new IM30Transaction(kioskId, externalReference, 0, currencyId, ProcessType.CANCEL);
        try {
            cardTransactionService.Cancel(im30Transaction);
        } catch (ConnectionException e) {
            Log.e("cancelTransaction", e);
            throw new RuntimeException(e);
        }
    }

    public void AuthoriseAccountCardByBarcode(String barcode, String pumpNumber,
                                              long transactionAmount) {
        AuthoriseAccountCardByBarcode(barcode, pumpNumber, transactionAmount, null);
    }

    public void AuthoriseAccountCardByBarcode(String barcode, String pumpNumber,
                                              long transactionAmount, String pin) {
        try {
            int transactionStatus = authoriseAccountCardByBarcode(barcode, pumpNumber, transactionAmount, pin);
            Log.i("AccountAuth", "AuthoriseAccountCardByBarcode completed for barcode=" + barcode +
                    ", pump=" + pumpNumber + ", amountCents=" + transactionAmount +
                    ", status=" + transactionStatus);
            switch (transactionStatus) {
                case 12: // Account card Auth Declined
                    // For account cards, use a dedicated callback so the kiosk can
                    // show a proper account decline UI instead of a generic error.
                    String hostResponse = "";
                    try {
                        Transaction last = transactionRepository.getLastTransaction();
                        if (last != null && last.getHostResponse() != null) {
                            hostResponse = last.getHostResponse();
                        }
                    } catch (Exception ignored) {}
                    Log.w("AccountAuth", "Invoking accountAuthorisationDeclined hostResponse=" + hostResponse);
                    this.serviceEvents.accountAuthorisationDeclined(hostResponse, "Card Auth Declined");
                    break;
                case 2: // Account card Auth Approved
                    Log.i("AccountAuth", "Account card approved, preparing prepaid transaction");
                    forecourtLogic.PreparePrepaidTransaction(String.valueOf(posId), pumpNumber, "0", String.valueOf(transactionAmount));
                    break;
                default:
                    if (transactionStatus == TransactionStatus.TRX_ERROR.getState()) {
                        String msg = "Account auth transaction error (TRX_ERROR) for barcode=" + barcode +
                                ", pump=" + pumpNumber + ", amountCents=" + transactionAmount;
                        Log.e("AccountAuth", msg);
                        // Treat backend/communication errors for account cards as a soft
                        // decline so the kiosk can continue the flow instead of showing
                        // a global system fault.
                        this.serviceEvents.accountAuthorisationDeclined("", "Account authorisation failed");
                    } else {
                        Log.w("AccountAuth", "Unhandled account auth status=" + transactionStatus +
                                " for barcode=" + barcode + ", pump=" + pumpNumber);
                    }
                    break;
            }
        } catch (Exception exception) {
            Log.e("Account card Auth Failed", exception);
            this.serviceEvents.systemError("Account card Auth Failed", exception);
        }
    }

    private int authoriseAccountCardByBarcode(String barcode, String pumpNumber, long authorisationAmount, String pin) throws InterruptedException {
        AtomicInteger atomicInteger = new AtomicInteger(99);
        try {
            final boolean pinProvided = pin != null && pin.trim().length() > 0;
            Thread thread = new Thread(() -> {
                try {
                    Transaction trx = new Transaction();
                    FuelTransaction fTrx = new FuelTransaction();

                    fTrx.setPumpNumber(Integer.parseInt(pumpNumber));
                    fTrx.setMoney(authorisationAmount);

                    trx.setAuthorisedAmount(authorisationAmount);
                    trx.setCvm("BARCODE");
                    trx.setAccountType("ACCOUNT");
                    trx.setProcessor("AC");
                    trx.setType(TransactionType.SALE_ACCOUNT.getType());
                    trx.setStatus(TransactionStatus.CARD_AUTHORIZING.getState());
                    trx.setTerminalId(Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue()));
                    trx.setTime(System.currentTimeMillis());

                    long trxId = saveTransaction(trx, fTrx);
                    trx.setId(trxId);

                    // Generate TerminalTransactionId: posId + "00" + transaction ID (same formula as DB trigger)
                    // The DB trigger may not exist on migrated databases, so set it explicitly
                    int posId = Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue());
                    int terminalTransactionId = Integer.parseInt(String.valueOf(posId) + "00" + String.valueOf(trxId));
                    trx.setTerminalTransactionId(terminalTransactionId);
                    saveTransaction(trx, fTrx);

                    try {
                        String tid = configurationRepository.getConfigurationByName("pos_id").getValue();
                        AccountCardAuthoriseKioskRequest request = new AccountCardAuthoriseKioskRequest(tid, trxId, barcode, authorisationAmount, pin);
                        Log.i("AccountAuth", "Calling authoriseAccountCardByBarcode for barcode=" + barcode +
                                ", pump=" + pumpNumber + ", amountCents=" + authorisationAmount +
                                ", pinProvided=" + pinProvided + ", trxId=" + trxId);
                        TransactionValidateResponse response = ApiServiceHelper.executeAPI(kioskApiService.authoriseAccountCardByBarcode(request));
                        String hostResponse = response != null ? response.getHostResponse() : null;
                        Log.i("AccountAuth", "Response for trxId=" + trxId + ": hostResponse=" + hostResponse +
                                ", stan=" + (response != null ? response.getStan() : -1));
                        if (response != null && "00".equals(hostResponse)) {
                            atomicInteger.set(TransactionStatus.CARD_AUTHORIZED.getState());
                            trx.setHostResponse(hostResponse);
                            trx.setResponseCode(hostResponse);
                            trx.setStan((int) response.getStan());
                            trx.setTid(tid);
                            trx.setAuthorisationId(response.getAuthCode());
                            Log.i("AccountAuth", "Account authorised successfully for barcode=" + barcode +
                                    ", trxId=" + trxId);
                        } else {
                            if (hostResponse == null || hostResponse.isEmpty()) {
                                hostResponse = "99";
                            }
                            atomicInteger.set(TransactionStatus.CARD_AUTH_REJECTED.getState());
                            trx.setHostResponse(hostResponse);
                            trx.setResponseCode(hostResponse);
                            Log.w("AccountAuth", "Account auth declined for barcode=" + barcode +
                                    ", trxId=" + trxId + ", hostResponse=" + hostResponse +
                                    ", pinProvided=" + pinProvided);
                            if ("55".equals(hostResponse)) {
                                if (!pinProvided) {
                                    Log.i("AccountAuth", "Triggering accountPinRequired callback");
                                    serviceEvents.accountPinRequired();
                                } else {
                                    Log.w("AccountAuth", "Triggering accountPinIncorrect callback");
                                    serviceEvents.accountPinIncorrect();
                                }
                            }
                        }
                    } catch (ApiException e) {
                        atomicInteger.set(TransactionStatus.TRX_ERROR.getState());
                        Log.e("AccountAuth", "API exception during account auth", e);
                    }

                    trx.setStatus(atomicInteger.get());
                    saveTransaction(trx, fTrx);
                    Log.i("AccountAuth", "Transaction persisted with status=" + atomicInteger.get() +
                            ", trxId=" + trx.getId());

                } catch (Exception e) {
                    Log.e("Transaction Failed", e);
                    serviceEvents.systemError("Transaction Failed", e);
                }
            });
            thread.start();
            thread.join();
            int finalStatus = atomicInteger.get();
            Log.i("AccountAuth", "authoriseAccountCardByBarcode returning status=" + finalStatus +
                    " for barcode=" + barcode + ", pump=" + pumpNumber +
                    ", amountCents=" + authorisationAmount + ", pinProvided=" + pinProvided);
            return finalStatus;
        } catch (Exception exception) {
            Log.e("AccountAuth", "authoriseAccountCardByBarcode threw", exception);
            throw exception;
        }
    }

    public void AuthoriseWhiteCardTransaction(String whitecardUserData, String pumpNumber,
                                              long transactionAmount) {
        try {

            //PreparePrepaidTransactionRequest preparePrepaidTransactionRequest = null;
            //record the transaction in local SQLite DB
            int transactionStatus = authoriseWhiteCardTransaction((WhiteCardUser) this.objectMapper.getFactory().createParser(whitecardUserData).readValueAs(WhiteCardUser.class), pumpNumber, transactionAmount);
            //update the transaction status
            switch (transactionStatus) {
                case 12: // Whitecard Auth Declined
                    this.serviceEvents.systemError("Card Auth Declined", null);
                    break;
                case 2: // Whitecard Auth Approved
                    forecourtLogic.PreparePrepaidTransaction(String.valueOf(posId), pumpNumber, "0", String.valueOf(transactionAmount));
                    break;
            }
            //preparePrepaidTransactionRequest.systemError("Out of Service", null);
        } catch (Exception exception) {
            Log.e("Whitecard Auth Failed", exception);
            this.serviceEvents.systemError("Whitecard Auth Failed", exception);
        }
    }

    private int authoriseWhiteCardTransaction(WhiteCardUser paramWhiteCardUser, String pumpNumber, long authorisationAmount) throws InterruptedException {
        AtomicInteger atomicInteger = new AtomicInteger(99);
        try {
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Transaction trx = new Transaction();
                        FuelTransaction fTrx = new FuelTransaction();

                        fTrx.setPumpNumber(Integer.parseInt(pumpNumber));
                        fTrx.setMoney(authorisationAmount);
                        fTrx.setVehicleOdometer(paramWhiteCardUser.getVehicleOdometer());
                        fTrx.setVehicleRegistration(paramWhiteCardUser.getVehicleRegistration().toUpperCase());
                        fTrx.setWhitecardUserId(paramWhiteCardUser.getUser());

                        trx.setAuthorisedAmount(authorisationAmount);
                        trx.setCvm("QRCODE");
                        trx.setAccountType("WHITECARD");
                        trx.setProcessor("WC");
                        trx.setType(TransactionType.SALE_ACCOUNT.getType());
                        trx.setStatus(TransactionStatus.CARD_AUTHORIZING.getState());
                        trx.setTerminalId(Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue()));
                        trx.setTime(System.currentTimeMillis());

                        long trxId = saveTransaction(trx, fTrx);
                        trx.setId(trxId);

                        // Generate TerminalTransactionId: posId + "00" + transaction ID (same formula as DB trigger)
                        // The DB trigger may not exist on migrated databases, so set it explicitly
                        int posId = Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue());
                        int terminalTransactionId = Integer.parseInt(String.valueOf(posId) + "00" + String.valueOf(trxId));
                        trx.setTerminalTransactionId(terminalTransactionId);
                        saveTransaction(trx, fTrx);

                        try {
                            UserResponse user = ApiServiceHelper.executeAPI(kioskApiService.getKioskUserDetail(paramWhiteCardUser.getUser()));

                            fTrx.setWhitecardAccountId(user.account.id);
                            fTrx.setWhitecardAccountEmail(user.account.email);
                            fTrx.setWhitecardAccountName(user.account.name);
                            fTrx.setWhitecardUserName(user.userName);
                            trx.setCardSignature(user.userName);
                            //Record the fact that we have a transaction - status = 1
                            if (user.active) {
                                atomicInteger.set(TransactionStatus.CARD_AUTHORIZED.getState());
                            } else {
                                atomicInteger.set(TransactionStatus.CARD_AUTH_REJECTED.getState());
                            }

                        } catch (ApiException e) {
                            atomicInteger.set(TransactionStatus.TRX_ERROR.getState());
                        }
                        trx.setStatus(atomicInteger.get()); //update the transaction status - status = atomicInteger value (2,12,99)
                        saveTransaction(trx, fTrx);

                    } catch (Exception e) {
                        //rather than throw the exception - navigate the user to a transaction failed UI
                        Log.e("Transaction Failed", e);
                        serviceEvents.systemError("Transaction Failed", e);
                        //throw new RuntimeException(e);
                    }
                }
            });
            thread.start();
            thread.join();
            return atomicInteger.get(); // return transaction status to manage process flow/UI
        } catch (Exception exception) {
            throw exception;
        }
    }


    public void validateTransaction(long externalReference, String im30Reference, AccountCardCapabilities capabilities){
        Thread thread = new Thread(() -> {
            try {
                Transaction trx = transactionRepository.getTransactionById(externalReference);
                FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                fTrx.setVehicleRegistration(capabilities.getInputVehicleRegistration());
                fTrx.setVehicleOdometer(capabilities.getInputOdometer());
                saveTransaction(trx, fTrx);
                TransactionValidateResponse response =  TransactionValidateRequest.send(kioskApiService, trx.getTid(), im30Reference, trx.getStan(), capabilities.getInputVehicleRegistration(), capabilities.getInputOdometer());
                if(response.isValidated()) {
                    Runnable afterConnection = () -> {
                        try {
                            forecourtLogic.PreparePrepaidTransaction(String.valueOf(posId), String.valueOf(fTrx.getPumpNumber()), "0", String.valueOf(trx.getAuthorisedAmount()));
                        }catch (Exception e){
                            Log.e("validateTransaction", e);
                        }
                    };
                    afterConnection.run();
                }
                else {
                    trx.setStatus(TransactionStatus.CARD_AUTH_REJECTED.getState()); // AUTH_REJECTED
                    trx.setHostResponse("Validation Failed");
                    trx.setResponseCode(response.getHostResponse());
                    saveTransaction(trx, fTrx);
                    serviceEvents.systemError("Validate Transaction Failed", new Exception("Validation Error code: " + response.getHostResponse()));
                    String kioskId = configurationRepository.getConfigurationByName("kiosk_id").getValue();
                    cardTransactionService.Reversal(kioskId, trx);
                }
            } catch (Exception e) {
                Log.e("Validate Transaction Failed", "Validate Transaction Failed", e);
                serviceEvents.systemError("Validate Transaction Failed", e);
            }
        });
        thread.start();
    }

    public void validateRewardCard(long externalReference, String track2){
        Thread thread = new Thread(() -> {
            try {
                List<RewardCardDiscount> discounts =  RewardCardValidRequest.send(kioskApiService, track2);
                if(discounts.size() > 0) {
                    for (RewardCardDiscount discount : discounts) {
                        discount.setTransactionId(externalReference);
                    }
                    rewardCardDiscountRepository.addAll(discounts);
                    serviceEvents.rewardCardApplied(discounts);
                }
                else {
                    serviceEvents.rewardCardDeclined("Reward card not validated");
                }
            } catch (ApiException e) {
                Log.w("validateRewardCard", e);
                serviceEvents.rewardCardDeclined(e.getMessage());
            } catch (Exception e) {
                Log.e("validateRewardCard", "ValidateRewardCard Failed", e);
                serviceEvents.rewardCardDeclined(e.getMessage());
            }
        });
        thread.start();
    }

    public void checkOrphanTransactions() throws IOException, ConnectionException {
        synchronized (this) {
            List<Transaction> trxs = this.transactionRepository.getOrphanTransactions();
            if (trxs.size() > 0) {
                String kioskId = configurationRepository.getConfigurationByName("kiosk_id").getValue();
                for (Transaction trx : trxs) {
                    boolean isCardInProgress = trx.getStatus() == TransactionStatus.CARD_IN_PROGRESS.getState();
                    boolean hasFinalAmount = trx.getFinalAmount() != 0;

                    // Legacy terminals (IM30/PAX/etc.)
                    if (cardTransactionService != null) {
                        if (isCardInProgress && hasFinalAmount) {
                            cardTransactionService.Capture(kioskId, trx);
                        } else {
                            cardTransactionService.Reversal(kioskId, trx);
                        }
                    }
	                // DMG mode – drive reconciliation via DMG preauth manager through OPTService
	                else if (optService != null) {
	                    long trxId = trx.getId();
	                    long finalAmount = trx.getFinalAmount();
	                    if (isCardInProgress && hasFinalAmount) {
	                        optService.requestDmgCapture(trxId, finalAmount);
	                    } else {
	                        // removed by DMG request on 04/12/2025: DMG VoidReversal (requestDmgVoid) disabled for orphan DMG flows without final amount
	                        Log.i("OrphanTrx", "Skipping DMG void for orphan DMG transaction id=" + trxId + " (no final amount); DMG reversal disabled by request");
	                    }
	                } else {
	                    Log.w("OrphanTrx", "No cardTransactionService or DMG optService available; skipping orphan trx id=" + trx.getId());
	                }

                    try {
                        Thread.sleep(5000);
                    } catch (InterruptedException e) {
                        throw new ConnectionException(e.getMessage());
                    }
                }
            }
        }
    }

    private int getIntegerFromString(String input) {
        char[] caracters = input.toCharArray();
        for (int i = 0; i < caracters.length; i++) {
            if (!Character.isDigit(caracters[i])) {
                int asciiValue = (int)caracters[i];
                int lastDigitAscii = asciiValue % 10;
                caracters[i] = (char)(lastDigitAscii + '0');
            }
        }
        return Integer.parseInt(new String(caracters));
    }

    public void publishKioskTransaction(Transaction transaction) throws ApiException {
        FuelTransaction fuelTransaction = this.transactionRepository.getFuelTransactionById(transaction.getFuelTransactionId());
        List<RewardCardDiscount> rewardCardDiscounts = this.rewardCardDiscountRepository.GetByTransaction(transaction.getId());
        TransactionRequest transactionRequest = new TransactionRequest();
        transactionRequest.setRewardCardTransactions(rewardCardDiscounts);
        Date date = new Date(transaction.getTime());
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");

        transactionRequest.setTerminalTransactionId(transaction.getTerminalTransactionId());
        transactionRequest.setTransactionDateTime(simpleDateFormat.format(date));
        transactionRequest.setType(transaction.getType());
        transactionRequest.setStatus(transaction.getStatus());
        transactionRequest.setAuthorisedAmount((float) (transaction.getAuthorisedAmount() / 100.0D));
        transactionRequest.setFinalAmount((float) (transaction.getFinalAmount() / 100.0D));
        transactionRequest.setGstAmount((float) (transaction.getFinalAmount() / 100.0D / 11.00D));
        transactionRequest.setCurrency(transaction.getCurrency());
        transactionRequest.setApplicationId(transaction.getAid());
        transactionRequest.setApplicationLabel(transaction.getApplicationLabel());
        transactionRequest.setCardSignature(transaction.getCardSignature());
        transactionRequest.setCardExpiryDate(transaction.getCardExpiryDate());
        transactionRequest.setCardATC(transaction.getAtc());
        transactionRequest.setVehicleRegistration(fuelTransaction.getVehicleRegistration());
        transactionRequest.setVehicleOdometer(fuelTransaction.getVehicleOdometer());
        transactionRequest.setAccountType(transaction.getAccountType());
        transactionRequest.setTid(transaction.getTid());
        transactionRequest.setStan(transaction.getStan());
        transactionRequest.setResponseCode(transaction.getResponseCode());
        transactionRequest.setHostResponse(transaction.getHostResponse());
        if (transaction.getAuthorisationId()!= null && !transaction.getAuthorisationId().trim().equals("")) {
            //remove any characters which are not 0-9
            transactionRequest.setAuthorizationID(getIntegerFromString(transaction.getAuthorisationId()));
        }

        if (transaction.getPanSeqNumber() != null && !transaction.getPanSeqNumber().isEmpty())
            transactionRequest.setPanSeqNo(Integer.parseInt(transaction.getPanSeqNumber()));
        transactionRequest.setCvm(transaction.getCvm());
        transactionRequest.setProcessor(transaction.getProcessor());
        transactionRequest.setTerminalId(transaction.getTerminalId());
        transactionRequest.setStoreId(this.configurationRepository.getConfigurationByName("store_id").getValue());
        transactionRequest.setKioskId(this.configurationRepository.getConfigurationByName("kiosk_id").getValue());
        transactionRequest.setAccountId(fuelTransaction.getWhitecardAccountId());
        transactionRequest.setUserId(fuelTransaction.getWhitecardUserId());

        TransactionRequest.FuelTransaction fuelTransaction2 = new TransactionRequest.FuelTransaction();
        transactionRequest.fuelTransaction = fuelTransaction2;
        if (fuelTransaction.getTransSeqNumber() != null && !fuelTransaction.getTransSeqNumber().isEmpty())
            transactionRequest.fuelTransaction.transactionSeqNumber = Integer.parseInt(fuelTransaction.getTransSeqNumber());
        transactionRequest.fuelTransaction.pumpNumber = fuelTransaction.getPumpNumber();
        transactionRequest.fuelTransaction.fuelAmount = fuelTransaction.getMoney();
        transactionRequest.fuelTransaction.fuelVolume = fuelTransaction.getVolume();
        transactionRequest.fuelTransaction.fuelPrice = fuelTransaction.getPrice();
        transactionRequest.fuelTransaction.fuelGradeId = fuelTransaction.getGradeId();

        StringBuilder fuelGradeName = new StringBuilder();
        transactionRequest.fuelTransaction.fuelGradeName = configurationRepository.getConfigurationByName(fuelGradeName.append("FG_").append(String.format("%1$" + 2 + "s", fuelTransaction.getGradeId()).replace(' ', '0')).toString()).getValue();
        try {
            TransactionResponse response = ApiServiceHelper.executeAPI(this.kioskApiService.addKioskTransaction(transactionRequest));
            if (response.isSuccess()) {
                transaction.setKioskPublished(true);
                this.transactionRepository.saveTransaction(transaction, fuelTransaction);
            }
        } catch (ApiException e) {
            StringBuilder stringBuilder1 = new StringBuilder();
            Log.e("KioskAPI Exception", stringBuilder1.append("HTTP CODE").append(e.getResponseCode()).append(e.getMessage()).toString(), e);
            throw e;
        }
    }
}
