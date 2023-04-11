package com.smartfuel.service;

import android.app.Activity;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.os.HandlerCompat;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.smartfuel.BuildConfig;
import com.smartfuel.PropertyReader;
import com.smartfuel.components.DaggerIKioskComponent;
import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.enums.TransactionProcessType;
import com.smartfuel.enums.TransactionStatus;

import com.smartfuel.forecourtcontroller.ForecourtController;
import com.smartfuel.forecourtcontroller.ForecourtControllerFactory;
import com.smartfuel.models.forecourt.PSS5000.PreparePrepaidTransactionRequest;
import com.smartfuel.models.forecourt.FuelPoint;
import com.smartfuel.models.forecourt.GradePrice;
import com.smartfuel.models.kiosk.AuthenticationRequest;
import com.smartfuel.models.kiosk.AuthenticationResponse;
import com.smartfuel.models.kiosk.TransactionRequest;
import com.smartfuel.models.kiosk.TransactionResponse;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.kiosk.ValidationRequest;
import com.smartfuel.models.kiosk.ValidationResponse;
import com.smartfuel.models.posmaster.OPTExport;
import com.smartfuel.models.posmaster.fuelPriceUpdateResponse;
import com.smartfuel.models.sqlite.Configuration;
import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.models.sqlite.ForecourtControllerTransaction;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.CardReceipt;
import com.smartfuel.models.transaction.IM30Transaction;
import com.smartfuel.models.transaction.IM30TransactionBroadcast;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.models.transaction.WhiteCardUser;
import com.smartfuel.modules.KioskModule;
import com.smartfuel.modules.NetworkModule;
import com.smartfuel.modules.OptModule;
import com.smartfuel.posmaster.IPOSMasterCallBack;
import com.smartfuel.posmaster.POSMaster;
import com.smartfuel.posmaster.POSMasterAPIResponse;
import com.smartfuel.repository.IConfigurationRepository;
import com.smartfuel.repository.IPSS5000TransactionRespository;
import com.smartfuel.repository.ITransactionRepository;
import com.smartfuel.transaction.CardTransactionService;
import com.smartfuel.transaction.ITransactionCallbackManager;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.inject.Inject;

import retrofit2.Call;
import retrofit2.Response;

public class OPTService<T> extends Service implements ForecourtController.Callback<T> {
    @Inject
    public IPSS5000TransactionRespository pss5000TransactionRepository;
    @Inject
    public IKioskApiService kioskApiService;
    @Inject
    public IConfigurationRepository configurationRepository;
    @Inject
    public ITransactionRepository transactionRepository;

    private IPOSMasterCallBack POSMasterCallBackManager;
    private ITransactionCallbackManager TransactionCallbackManager;
    private CardTransactionService cardTransactionService;
    private IServiceEvents serviceEvents;
    private final IBinder mBinder = new LocalBinder();
    private PropertyReader propertyReader;
    private Properties properties;
    private ObjectMapper objectMapper;

    private final Handler handler = new Handler();
    private Runnable serviceRunnable = new Runnable() {
        public void run() {
        }
    };
    protected boolean kioskExporting = false;
    protected List<WhiteCardReceipt> whiteCardReceipts;
    protected List<CardReceipt> cardReceipts;
    protected int posId;

    public ForecourtController forecourtController;


    @Override
    public <T> void ClearFuelTransactionBuffer(T response) {
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                String strTerminalId = configurationRepository.getConfigurationByName("pos_id").getValue();
                int terminalId = Integer.parseInt(strTerminalId);
                int trnStatus = TransactionStatus.PUMP_FINISHED.getState();
                com.smartfuel.models.forecourt.FuelTransaction ft = forecourtController.getFuelTransactionDetails(response);
                Transaction trx = transactionRepository.getCurrentTransaction(terminalId, trnStatus, ft.getFuelPointId());
                FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                if (trx.getProcessor().equals("WC")) {
                    trx.setResponseCode("0");
                    trx.setHostResponse("APPROVED");
                    trx.setAuthorisationId(String.valueOf(trx.getId()));
                    trx.setPanSeqNumber(ft.getSeqNumber());
                    trx.setAccountType("WhiteCard");
                    trx.setAid("WHITECARD");
                    trx.setStatus(TransactionStatus.CARD_CAPTURED.getState());
                } else if (trx.getProcessor().equals("IX")) {
                    try {
                        cardTransactionService.Capture(trx);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    } catch (ConnectionException e) {
                        throw new RuntimeException(e);
                    }
                }
                fTrx.setPrice(ft.getPrice());
                transactionRepository.saveTransaction(trx, fTrx);

                forecourtController.CompleteFuelTransaction(strTerminalId, String.valueOf(ft.getFuelPointId()), ft.getSeqNumber(), ft.getVolume(), ft.getMoneyDue());

                pss5000TransactionRepository.clearPss5000Transaction(terminalId, ft.getFuelPointId(), ft.getFuelGradeId());

            }
        });
        worker.start();
    }

    public <T> void FuellingStatusUpdate(T response) throws InterruptedException {
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                ForecourtControllerTransaction transactionData = forecourtController.getTransactionData(response);
                if (transactionData.getFpId() != 0 && transactionData.getFpLockId() != 0 && !transactionData.getFcGradeId().equals("00"))
                    pss5000TransactionRepository.savePss5000Transaction(transactionData);
                ///TODO: REFRESH FUEL POINTS STATUS
                forecourtController.GetFuelPriceData();
                //saveFuelControllerStatus(response.data);

            }
        });
        worker.start();
        worker.join();

    }


    @Override
    public <T> void FuelTransactionComplete(T response) {
        //update the transaction status = 4 and release the fuel point
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {

                String strTerminalId = configurationRepository.getConfigurationByName("pos_id").getValue();
                int terminalId = Integer.parseInt(strTerminalId);
                int trnStatus = TransactionStatus.PUMP_AUTHORIZED.getState();
                com.smartfuel.models.forecourt.FuelTransaction ft = forecourtController.getFuelTransactionDetails(response);
                if (ft != null) {
                    // get the current transaction for this fuel point and terminal with a transaction  status = 3
                    Transaction trx = transactionRepository.getCurrentTransaction(terminalId, trnStatus, ft.getFuelPointId());
                    FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());

                    trx.setStatus(TransactionStatus.PUMP_FINISHED.getState());
                    trx.setFinalAmount(trx.getAuthorisedAmount() - ft.getMoneyDue());

                    fTrx.setGradeId(ft.getFuelGradeId());
                    fTrx.setVolume(ft.getVolume());
                    fTrx.setMoneyDue(ft.getMoneyDue());
                    fTrx.setTransSeqNumber(ft.getSeqNumber());
                    fTrx.setTransInfoMask(ft.getInfoMask());
                    transactionRepository.saveTransaction(trx, fTrx);

                    forecourtController.FetchFuelTransaction(strTerminalId, ft.getFuelPointId(), ft.getSeqNumber());
                }
            }
        });
        worker.start();
    }

    @Override
    public void Error(Throwable throwable) {
        Log.e("OPTService", "onError", throwable);
        this.serviceEvents.systemError("OPTService Failed", throwable);
    }

    @Override
    public void FuelPointAuthorized(String fuelpointId) throws InterruptedException {
        //get the current transaction  - we know the fuel point
        //int terminalId, int transactionStatus, int pumpNumber

        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                int terminalId = Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue());
                int transactionStatus = TransactionStatus.CARD_AUTHORIZED.getState();
                int pumpNumber = Integer.parseInt(fuelpointId);
                Transaction currentTrx = transactionRepository.getCurrentTransaction(terminalId, transactionStatus, pumpNumber);
                FuelTransaction fTRx = transactionRepository.getFuelTransactionById(currentTrx.getFuelTransactionId());
                currentTrx.setStatus(TransactionStatus.PUMP_AUTHORIZED.getState());
                transactionRepository.saveTransaction(currentTrx, fTRx);
                serviceEvents.pumpAuthorised(currentTrx.getId(), pumpNumber);
            }
        });
        worker.start();
        worker.join();


    }

    @Override
    public <T> void FuelPointPrePaidSetupComplete(T response) throws InterruptedException {
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                // authorise the fuel point now
                String posId = configurationRepository.getConfigurationByName("pos_id").getValue();
                forecourtController.AuthoriseFuellingPoint(posId, response);
            }
        });
        worker.start();
        worker.join();


    }

    @Override
    public void SetupComplete() throws InterruptedException {
        Log.i("onSetupComplete", "executing");

        ScheduledExecutorService scheduledHeartbeatExecutorService = null;
       // ScheduledExecutorService scheduledKioskExecutorService = null;
        ScheduledExecutorService scheduledPOSMasterFuelPriceExecutorService = null;
        ScheduledExecutorService scheduledCardTerminalExecutorService = null;

        Handler POSMasterThreadHandler = HandlerCompat.createAsync(Looper.myLooper());


        try {
            scheduledHeartbeatExecutorService = Executors.newSingleThreadScheduledExecutor();
           // scheduledKioskExecutorService = Executors.newSingleThreadScheduledExecutor();
            scheduledPOSMasterFuelPriceExecutorService = Executors.newSingleThreadScheduledExecutor();
            scheduledCardTerminalExecutorService = Executors.newSingleThreadScheduledExecutor();

            scheduledPOSMasterFuelPriceExecutorService.scheduleAtFixedRate(new Runnable() {
                @Override
                public void run() {

                    POSMaster p = null;
                    try {
                        p = new POSMaster
                                (
                                        configurationRepository.getConfigurationByName("posmaster_host").getValue(),
                                        configurationRepository.getConfigurationByName("store_id").getValue(),
                                        configurationRepository.getConfigurationByName("posmaster_username").getValue(),
                                        configurationRepository.getConfigurationByName("posmaster_password").getValue(),
                                        POSMasterThreadHandler
                                );
                    } catch (MalformedURLException e) {
                        serviceEvents.systemError("OPTService", e);
                    }
                    p.HeartBeat(OPTService.this, POSMasterCallBackManager);
                }
            }, 1, 1, TimeUnit.MINUTES);
            scheduledHeartbeatExecutorService.scheduleAtFixedRate(new Runnable() {
                @Override
                public void run() {
                    try {
                        forecourtController.Heartbeat();
                        Log.i("forecourtController","Heartbeat" );
                    } catch (Exception e) {
                        Log.e("OPTService", "Heartbeat Failed", e);
                        serviceEvents.systemError("Out of Service", e);
                    }
                }
            }, 10, 10, TimeUnit.SECONDS);
           /*
           scheduledKioskExecutorService.scheduleAtFixedRate(new Runnable() {
                @Override
                public void run() {
                    try {
                        publishKioskTransactions(); // send transaction data to Kiosk API
                        exportKioskTransactions(); // upload transaction data to POSMaster
                    } catch (Exception e) {
                        Log.e("OPTService", "Kiosk Upload Failed", e);
                    }
                }
            }, 30, 30, TimeUnit.SECONDS);
            */


            scheduledCardTerminalExecutorService.scheduleAtFixedRate(new Runnable() {

                @Override
                public void run() {
                    //TODO: Remove comment when IM30 Device available
                    Log.i("CardTerminal Reading", "Reading messages from card terminal.");
                    try {
                        cardTransactionService.Monitor(TransactionCallbackManager);
                    } catch (ConnectionException e) {
                        Log.e("CardMessageMonitor", "Failed", e);
                    } catch (IOException e) {
                        Log.e("CardMessageMonitor", "Failed", e);
                    }

                }
            }, 500, 500, TimeUnit.MILLISECONDS);
            TransactionCallbackManager = new ITransactionCallbackManager() {
                @Override
                public void CardTransactionUpdate(IM30TransactionBroadcast broadcast) {
                    Log.i("TransactionCallbackManager", "CardTransactionUpdate:Entry");
                    try {
                        Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                        trx.setAccountType(broadcast.getCardType());
                        trx.setAuthorisationId(broadcast.getIm30Reference());
                        trx.setCardSignature(broadcast.getCardSignature());
                        trx.setCvm(broadcast.getCardVerificationMethod() == 1 ? "PIN" : "NONE");
                        trx.setStan(broadcast.getStan().isEmpty() ? 0 : Integer.parseInt(broadcast.getStan()));
                        transactionRepository.saveTransaction(trx, fTrx);
                    } catch (Exception e) {
                        Log.e("TransactionCallbackManager", "CardTransactionUpdate", e);
                        serviceEvents.systemError("Card Terminal Failed", e);
                    }
                    Log.i("TransactionCallbackManager", "CardTransactionUpdate:Exit");
                }

                @Override
                public void CardTransactionReadComplete(IM30TransactionBroadcast broadcast) {
                    try {
                        Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                        trx.setStatus(TransactionStatus.CARD_AUTHORIZING.getState()); // Authorising
                        transactionRepository.saveTransaction(trx, fTrx);
                        serviceEvents.cardTransactionInProgress(String.valueOf(fTrx.getPumpNumber()), trx.getAuthorisedAmount()); //move the UI to the transaction processing screen
                    } catch (Exception e) {
                        Log.e("TransactionCallbackManager", "CardTransactionReadComplete", e);
                        serviceEvents.systemError("Card Terminal Failed", e);
                    }
                }

                @Override
                public void CardTransactionTerminalFailed(IM30TransactionBroadcast broadcast) {
                    try {
                        Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                        trx.setId(Long.parseLong(broadcast.getExternalReference()));
                        trx.setStatus(TransactionStatus.TRX_ERROR.getState()); // TRX ERROR
                        trx.setAccountType(broadcast.getCardType());
                        trx.setAuthorisationId(broadcast.getIm30Reference());
                        trx.setCardSignature(broadcast.getCardSignature());
                        trx.setCvm(broadcast.getCardVerificationMethod() == 1 ? "PIN" : "NONE");
                        trx.setStan(broadcast.getStan().isEmpty() ? 0 : Integer.parseInt(broadcast.getStan()));
                        trx.setHostResponse(broadcast.getGatewayResponse());
                        trx.setResponseCode(broadcast.getGatewayResponseCode());
                        transactionRepository.saveTransaction(trx, fTrx);
                        serviceEvents.systemError("Card Terminal Failed", new RuntimeException("Card Terminal Failure"));
                    } catch (Exception e) {
                        Log.e("TransactionCallbackManager", "CardTransactionTerminalFailed", e);
                        serviceEvents.systemError("Card Terminal Failed", e);
                    }


                }

                @Override
                public void CardTransactionAuthorised(IM30TransactionBroadcast broadcast) {
                    try {
                        Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                        trx.setId(Long.parseLong(broadcast.getExternalReference()));
                        trx.setStatus(TransactionStatus.CARD_AUTHORIZED.getState()); // AUTHORISED
                        trx.setAccountType(broadcast.getCardType());
                        trx.setAuthorisationId(broadcast.getIm30Reference());
                        trx.setCardSignature(broadcast.getCardSignature());
                        trx.setCvm(broadcast.getCardVerificationMethod() == 1 ? "PIN" : "NONE");
                        trx.setStan(broadcast.getStan().isEmpty() ? 0 : Integer.parseInt(broadcast.getStan()));
                        trx.setHostResponse(broadcast.getGatewayResponse());
                        trx.setResponseCode(broadcast.getGatewayResponseCode());
                        transactionRepository.saveTransaction(trx, fTrx);
                        forecourtController.PreparePrepaidTransaction(String.valueOf(posId), String.valueOf(fTrx.getPumpNumber()), "0", String.valueOf(trx.getAuthorisedAmount()));
                        serviceEvents.pumpAuthorised(trx.getId(), fTrx.getPumpNumber());

                    } catch (Exception e) {
                        Log.e("TransactionCallbackManager", "CardTransactionTerminalFailed", e);
                        serviceEvents.systemError("Card Terminal Failed", e);
                    }
                }

                @Override
                public void CardTransactionDeclined(IM30TransactionBroadcast broadcast) {
                    try {
                        Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                        trx.setId(Long.parseLong(broadcast.getExternalReference()));
                        trx.setStatus(TransactionStatus.CARD_AUTH_REJECTED.getState()); // AUTH REJECTED
                        trx.setAccountType(broadcast.getCardType());
                        trx.setAuthorisationId(broadcast.getIm30Reference());
                        trx.setCardSignature(broadcast.getCardSignature());
                        trx.setCvm(broadcast.getCardVerificationMethod() == 1 ? "PIN" : "NONE");
                        trx.setStan(broadcast.getStan().isEmpty() ? 0 : Integer.parseInt(broadcast.getStan()));
                        trx.setHostResponse(broadcast.getGatewayResponse());
                        trx.setResponseCode(broadcast.getGatewayResponseCode());
                        transactionRepository.saveTransaction(trx, fTrx);
                        serviceEvents.cardTransactionDeclined(broadcast.getGatewayResponse(),broadcast.getCardSignature());
                    } catch (Exception e) {
                        Log.e("TransactionCallbackManager", "CardTransactionDeclined", e);
                        serviceEvents.systemError("Card Terminal Failed", e);
                    }
                }

                @Override
                public void CardTransactionCaptureComplete(IM30TransactionBroadcast broadcast) {
                    try {
                        Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                        trx.setId(Long.parseLong(broadcast.getExternalReference()));
                        trx.setStatus(TransactionStatus.CARD_CAPTURED.getState());
                        trx.setAccountType(broadcast.getCardType());
                        trx.setAuthorisationId(broadcast.getIm30Reference());
                        trx.setCardSignature(broadcast.getCardSignature());
                        trx.setCvm(broadcast.getCardVerificationMethod() == 1 ? "PIN" : "NONE");
                        trx.setStan(broadcast.getStan().isEmpty() ? 0 : Integer.parseInt(broadcast.getStan()));
                        trx.setHostResponse(broadcast.getGatewayResponse());
                        trx.setResponseCode(broadcast.getGatewayResponseCode());
                        transactionRepository.saveTransaction(trx, fTrx);
                    } catch (Exception e) {
                        Log.e("TransactionCallbackManager", "CardTransactionCaptureComplete", e);
                    }
                }

                @Override
                public void CardTransactionTimeout(IM30TransactionBroadcast broadcast) {
                    Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                    FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                    trx.setId(Long.parseLong(broadcast.getExternalReference()));
                    trx.setStatus(TransactionStatus.TRX_ERROR.getState());
                    trx.setAccountType(broadcast.getCardType());
                    trx.setAuthorisationId(broadcast.getIm30Reference());
                    trx.setCardSignature(broadcast.getCardSignature());
                    trx.setCvm(broadcast.getCardVerificationMethod() == 1 ? "PIN" : "NONE");
                    trx.setStan(broadcast.getStan().isEmpty() ? 0 : Integer.parseInt(broadcast.getStan()));
                    trx.setHostResponse(broadcast.getGatewayResponse());
                    trx.setResponseCode(broadcast.getGatewayResponseCode());
                    transactionRepository.saveTransaction(trx, fTrx);
                    serviceEvents.serviceReady();
                }

                @Override
                public void CardTransactionCancelled(IM30TransactionBroadcast broadcast) {
                    Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                    FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                    trx.setId(Long.parseLong(broadcast.getExternalReference()));
                    trx.setStatus(TransactionStatus.USER_CANCELLED.getState());
                    trx.setAccountType(broadcast.getCardType());
                    trx.setAuthorisationId(broadcast.getIm30Reference());
                    trx.setCardSignature(broadcast.getCardSignature());
                    trx.setCvm(broadcast.getCardVerificationMethod() == 1 ? "PIN" : "NONE");
                    trx.setStan(broadcast.getStan().isEmpty() ? 0 : Integer.parseInt(broadcast.getStan()));
                    trx.setHostResponse(broadcast.getGatewayResponse());
                    trx.setResponseCode(broadcast.getGatewayResponseCode());
                    transactionRepository.saveTransaction(trx, fTrx);

                }

                @Override
                public void CardTransactionCaptureFailed(IM30TransactionBroadcast broadcast) {
                    try {
                        //get the transaction record
                        Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                        int trxCount = trx.getTrxCount();
                        if (trxCount < 3) //check trxCount < 3
                        {
                            //re-try the card capture
                            cardTransactionService.Capture(trx);
                            trx.setTrxCount(trx.getTrxCount() + 1);
                            transactionRepository.saveTransaction(trx, fTrx);
                        }
                    } catch (Exception e) {

                    }

                }

                @Override
                public void CardTransactionReversalFailed(IM30TransactionBroadcast broadcast) {
                    try {
                        //get the transaction record
                        Transaction trx = transactionRepository.getTransactionById(Long.parseLong(broadcast.getExternalReference()));
                        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                        int trxCount = trx.getTrxCount();
                        if (trxCount < 3) //check trxCount < 3
                        {
                            //re-try the card capture
                            cardTransactionService.Reversal(trx);
                            trx.setTrxCount(trx.getTrxCount() + 1);
                            transactionRepository.saveTransaction(trx, fTrx);
                        }
                    } catch (Exception e) {

                    }
                }
            };
            POSMasterCallBackManager = new IPOSMasterCallBack() {
                @Override
                public void onComplete(POSMasterAPIResponse result) {
                    if (result instanceof POSMasterAPIResponse.Success) {
                        switch (((POSMasterAPIResponse.Success) result).data.getClass().getTypeName()) {
                            case "com.smartfuel.models.posmaster.fuelPriceUpdateResponse":
                                //here we have details for the fuel price changes to be applied - received from POSMaster
                                // need to apply the changes to the forecourt controller and have the display board data updated
                                for (String name : ((POSMasterAPIResponse.Success<fuelPriceUpdateResponse>) result).data.filePaths) {
                                    applyFuelPriceUpdate(name);
                                    Log.i("POSMaster OnComplete", String.valueOf(((POSMasterAPIResponse.Success<fuelPriceUpdateResponse>) result).data.filePaths.get(0)));
                                }
                                break;
                            default:
                                Log.i("POSMasterCallBackManager", ((POSMasterAPIResponse.Success) result).data.getClass().getTypeName());
                                break;
                        }
                    } else {
                        // Show error in UI
                    }
                }
            };


        } catch (Exception e) {
            Log.e("OPTService", "onSetupComplete Failed", e);
            //decide how to manage this - needs a new logon request to controller?
        }
        try {
            // populateFuelGradeNames();
            this.serviceEvents.serviceReady();
        } catch (Exception e) {
            serviceEvents.systemError("SetupFailed", e);
        }
    }

    @Override
    public void ForecourtControllerReady() throws InterruptedException {
        populateFuelGradeNames();
    }


    private void FuelPriceUpdateComplete(String tempFuelPriceFile, String catalogId, String catalogType) {
        // update POSMaster to confirm fuel price change is applied
        POSMaster p = null;
        try {
            p = new POSMaster(
                    configurationRepository.getConfigurationByName("posmaster_host").getValue(),
                    configurationRepository.getConfigurationByName("store_id").getValue(),
                    configurationRepository.getConfigurationByName("posmaster_username").getValue(),
                    configurationRepository.getConfigurationByName("posmaster_password").getValue(),
                    handler
            );
        } catch (MalformedURLException e) {
            serviceEvents.systemError("Service Offline", e);
        }
        p.CatalogApplied(getBaseContext(), catalogId, catalogType);
        // delete the temp file with fuel price data
        getBaseContext().deleteFile(tempFuelPriceFile);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return this.mBinder;
    }

    @Override
    public void onCreate() {
        super.onCreate();
    }

    @Override
    public int onStartCommand(Intent paramIntent, int paramInt1, int paramInt2) {
        DaggerIKioskComponent
                .builder()
                .kioskModule(new KioskModule(this))
                .optModule(new OptModule(this))
                .networkModule(new NetworkModule(this))
                .build().inject((OPTService) this);
        if (this.objectMapper == null)
            this.objectMapper = new ObjectMapper();

        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    configureLocalSqlite();
                    validateKiosk();
                    authenticateKiosk();

                    forecourtController = ForecourtControllerFactory.getForecourtController(configurationRepository.getConfigurationByName("forecourt_controller_type").getValue(), Integer.parseInt(configurationRepository.getConfigurationByName("forecourt_controller_port").getValue()), configurationRepository.getConfigurationByName("forecourt_controller_ip").getValue(), OPTService.this);

                    posId = Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue());

                } catch (IOException e) {
                    serviceEvents.systemError("Service Offline", e);

                } catch (InterruptedException e) {
                    serviceEvents.systemError("Service Offline", e);

                }
            }
        });

        try {
            thread.start();
            thread.join();
            this.handler.postDelayed(this.serviceRunnable, 0L);
            //TODO: Remove when IM30 Available
            cardTransactionService = new CardTransactionService(this.getSystemService(Context.USB_SERVICE), OPTService.this);

        } catch (Exception exception) {
            this.serviceEvents.systemError("Service Configuration Failed", exception);
        }
        return START_STICKY;
    }

    public void registerClient(Activity activity) {
        this.serviceEvents = (IServiceEvents) activity;
    }

    public void PrepareCustomerReceipt(String customerTransactionIdentifier, String cardType) {
        try {
            switch (cardType){
                case "WHITECARD":
                        fetchWhitecardUserReceiptData(((WhiteCardUser) this.objectMapper.getFactory().createParser(customerTransactionIdentifier).readValueAs(WhiteCardUser.class)).getUser());
                    if (this.whiteCardReceipts == null || this.whiteCardReceipts.size() == 0) {
                        this.serviceEvents.systemError("No Receipts Available", null);
                    } else {
                        this.serviceEvents.customerReceiptDataReady(this.whiteCardReceipts);
                    }
                        break;
                case "CARD":
                        fetchCardUserReceiptData(customerTransactionIdentifier);
                    if (this.cardReceipts == null || this.cardReceipts.size() == 0) {
                        this.serviceEvents.systemError("No Receipts Available", null);
                    } else {
                        this.serviceEvents.customerCardReceiptDataReady(this.cardReceipts);
                    }
                    break;
            }



        } catch (IOException iOException) {
            this.serviceEvents.systemError("Customer Receipt Failed", iOException);
        }
    }

    public void LogonForecourtController() {

        try {
            forecourtController.Logon(String.valueOf(posId), "OPT" + String.valueOf(posId), "1.0.0");
        } catch (Exception exception) {
            this.serviceEvents.systemError("Forecourt Controller Logon Failed", exception);
        }
    }

    public class LocalBinder extends Binder {
        public OPTService getServiceInstance() {
            return OPTService.this;
        }
    }

    public void cancelCardTransaction(String pumpNo) throws IOException, ConnectionException, InterruptedException {
        Thread workerThread = new Thread(new Runnable() {
            @Override
            public void run() {
                int terminalId = Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue());
                String kioskId = configurationRepository.getConfigurationByName("kiosk_id").getValue();
                int currencyId = Integer.parseInt(configurationRepository.getConfigurationByName("store_currency").getValue());
                Transaction currentTrx = transactionRepository.getCurrentTransaction(terminalId, TransactionStatus.CARD_TERMINAL_INITIALISED.getState(), Integer.parseInt(pumpNo));
                IM30Transaction im30Transaction = new IM30Transaction(kioskId, String.valueOf(currentTrx.getId()), 0, currencyId, TransactionProcessType.CANCEL);
                //TODO: Remove comments when card terminal available
                try {
                    cardTransactionService.Cancel(im30Transaction);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                } catch (ConnectionException e) {
                    throw new RuntimeException(e);
                }
            }
        });
        workerThread.start();
        workerThread.join();


    }

    public void initialiseTransaction(String pumpNo, long transactionAmount) throws InterruptedException {
        // save the initial transaction to local SQL and get an  OPTTerminalTransactionId
        // send the transaction data to the IM30 Terminal - read the first message response from IM30
        // pass OPTTerminalTransactionId in event data
        Object usbService = this.getSystemService(Context.USB_SERVICE);
        Context serviceContext = this.getBaseContext();

        Thread workerThread = new Thread(new Runnable() {
            @Override
            public void run() {
                Transaction trx = new Transaction();
                FuelTransaction fTrx = new FuelTransaction();

                fTrx.setPumpNumber(Integer.parseInt(pumpNo));
                fTrx.setMoney(transactionAmount);
                trx.setAuthorisedAmount(transactionAmount);
                trx.setStatus(TransactionStatus.CARD_TERMINAL_INITIALISED.getState());
                trx.setTerminalId(Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue()));
                trx.setTime(Instant.now().toEpochMilli());

                long trxId = transactionRepository.saveTransaction(trx, fTrx);


                // transaction is now saved in local SQL store - we can construct message for Card Terminal
                String kioskId = configurationRepository.getConfigurationByName("kiosk_id").getValue();
                int currencyId = Integer.parseInt(configurationRepository.getConfigurationByName("store_currency").getValue());
                IM30Transaction im30Transaction = new IM30Transaction(kioskId, String.valueOf(trxId), transactionAmount, currencyId, TransactionProcessType.PAYMENT);

                //TODO: remove comment to enable once terminal connected
                try {

                    cardTransactionService.Initialise(im30Transaction);
                } catch (ConnectionException e) {
                    throw new RuntimeException(e);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }

            }
        });
        workerThread.start();
        workerThread.join();


    }

    public void AuthoriseWhiteCardTransaction(String whitecardUserData, String pumpNumber,
                                              long transactionAmount) {
        try {

            PreparePrepaidTransactionRequest preparePrepaidTransactionRequest = null;
            //record the transaction in local SQLite DB
            int transactionStatus = authoriseWhiteCardTransaction((WhiteCardUser) this.objectMapper.getFactory().createParser(whitecardUserData).readValueAs(WhiteCardUser.class), pumpNumber, transactionAmount);
            //update the transaction status
            switch (transactionStatus) {
                case 12: // Whitecard Auth Declined
                    this.serviceEvents.systemError("Card Auth Declined", null);
                    break;
                case 2: // Whitecard Auth Approved
                    forecourtController.PreparePrepaidTransaction(String.valueOf(posId), pumpNumber, "0", String.valueOf(transactionAmount));
                    break;
            }
            //preparePrepaidTransactionRequest.systemError("Out of Service", null);
        } catch (Exception exception) {
            this.serviceEvents.systemError("Whitecard Auth Failed", exception);
        }
    }


    public void CardTransactionReadComplete(Transaction trxInput) throws InterruptedException {
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                Transaction trx = transactionRepository.getTransactionById(trxInput.getId());
                FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                trx.setStatus(trx.getStatus());
                trx.setAccountType(trxInput.getAccountType());
                trx.setAuthorisationId(trxInput.getAuthorisationId());
                trx.setCardSignature(trxInput.getCardSignature());
                trx.setCvm(trxInput.getCvm());
                trx.setStan(trxInput.getStan());
                transactionRepository.saveTransaction(trx, fTrx);
                serviceEvents.cardTransactionInProgress(String.valueOf(fTrx.getPumpNumber()), trx.getAuthorisedAmount());
            }
        });
        worker.start();
        worker.join();
    }

    public void CardTransactionTerminalFailed(Transaction trxInput) {
        Transaction trx = transactionRepository.getTransactionById(trxInput.getId());
        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
        trx.setStatus(trx.getStatus());
        trx.setAccountType(trxInput.getAccountType());
        trx.setAuthorisationId(trxInput.getAuthorisationId());
        trx.setCardSignature(trxInput.getCardSignature());
        trx.setCvm(trxInput.getCvm());
        trx.setStan(trxInput.getStan());
        transactionRepository.saveTransaction(trx, fTrx);
        serviceEvents.systemError("Card Read Failed", new RuntimeException("Card reader failed to successfully read card."));
    }

    public void CardTransactionAuthorised(Transaction trxInput) {
        Transaction trx = transactionRepository.getTransactionById(trxInput.getId());
        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
        trx.setStatus(trx.getStatus());
        trx.setAccountType(trxInput.getAccountType());
        trx.setAuthorisationId(trxInput.getAuthorisationId());
        trx.setCardSignature(trxInput.getCardSignature());
        trx.setCvm(trxInput.getCvm());
        trx.setStan(trxInput.getStan());
        transactionRepository.saveTransaction(trx, fTrx);
        serviceEvents.pumpAuthorised(trx.getId(), fTrx.getPumpNumber());

    }

    public void CardTransactionDeclined(Transaction trxInput) {
        Transaction trx = transactionRepository.getTransactionById(trxInput.getId());
        FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
        trx.setStatus(trx.getStatus());
        trx.setAccountType(trxInput.getAccountType());
        trx.setAuthorisationId(trxInput.getAuthorisationId());
        trx.setCardSignature(trxInput.getCardSignature());
        trx.setCvm(trxInput.getCvm());
        trx.setStan(trxInput.getStan());
        transactionRepository.saveTransaction(trx, fTrx);
        serviceEvents.cardTransactionDeclined(trxInput.getHostResponse(), trxInput.getCardSignature());
    }

    private void applyFuelPriceUpdate(String fileName) {
        // use the file data to apply the new prices

        ArrayList<GradePrice> currentGradePrices = forecourtController.getConfiguredGradePrices().getGradePrices();
        String currentPriceSetId = String.valueOf(forecourtController.getConfiguredGradePrices().getPriceSetId());

        try {
            // read the file data from the POSMaster download
            ArrayList<String> fuelPriceFileData = readFuelPriceFile(fileName);
            String catalogId = fileName.substring(0, 36);
            String catalogType = fuelPriceFileData.get(0);

            String PriceSetActivationDateTime = fuelPriceFileData.get(3).replace(':', ' ').replace('-', ' ').replace('T', ' ').trim();
            PriceSetActivationDateTime = PriceSetActivationDateTime.substring(0, PriceSetActivationDateTime.indexOf('.'));
            PriceSetActivationDateTime = PriceSetActivationDateTime.replace(" ", "");

            ArrayList<String> priceGroupIds = this.forecourtController.getConfiguredGradePrices().getPriceGroupId();

            ArrayList<String> fuelGrades = new ArrayList<>();
            ArrayList<String> priceGroups = new ArrayList<>();


            for (int i = 4; i < fuelPriceFileData.size(); i++) { // fuel grades and prices are from line 5 onwards in the file from POSMaster
                // find this grade in the Json from forecourt controller - then apply this new price data
                String currentGrade = fuelPriceFileData.get(i).toString().split(",")[1]; // current grade
                String currentPrice = fuelPriceFileData.get(i).toString().split(",")[2]; // current price
                currentPrice = String.valueOf((int) (Float.parseFloat(currentPrice) * 10)); // convert to int to remove decimal place


                for (int x = 0; x < currentGradePrices.size(); x++) {
                    if (currentGradePrices.get(x).getId().equals(currentGrade)) {
                        // we matched the grade from forecourt controller data
                        // assign the price from POSMaster to the forecourt controller object
                        fuelGrades.add(currentGradePrices.get(x).getId());
                        priceGroups.add(currentPrice);
                        break;
                    }

                }
            }
            forecourtController.ChangeFuelPrices(currentPriceSetId, priceGroupIds, fuelGrades, priceGroups, PriceSetActivationDateTime);
            FuelPriceUpdateComplete(fileName, catalogId, catalogType);


        } catch (Exception e) {

        }


    }

    private ArrayList<String> readFuelPriceFile(String filename) throws FileNotFoundException {
        FileInputStream fis = null;
        ArrayList<String> stringBuilder = new ArrayList<>();
        try {

            fis = getBaseContext().openFileInput(filename);
            InputStreamReader inputStreamReader = new InputStreamReader(fis, StandardCharsets.UTF_8);
            try (BufferedReader reader = new BufferedReader(inputStreamReader)) {
                String line = reader.readLine();
                while (line != null) {
                    stringBuilder.add(line);
                    line = reader.readLine();
                }
            } catch (IOException e) {
                // Error occurred when opening raw file for reading.
            }
        } catch (FileNotFoundException e) {
            throw e;
        }
        return stringBuilder;
    }

    /*private void saveFuelControllerStatus(JsonNode paramJsonNode) {
        try {

            if (pSS5000Transaction.getFpId() != 0 && pSS5000Transaction.getFpLockId() != 0 && !pSS5000Transaction.getFcGradeId().equals("00"))
                this.pss5000TransactionRepository.savePss5000Transaction(pSS5000Transaction);
            ///TODO: REFRESH FUEL POINTS STATUS
            forecourtController.GetFuelPriceData();

            return;
        } catch (Exception exception) {
            throw exception;
        }
    }*/

    private void exportKioskTransactions() {
        // create an instance of POSMaster
        try {
            POSMaster p = new POSMaster
                    (
                            configurationRepository.getConfigurationByName("posmaster_host").getValue(),
                            configurationRepository.getConfigurationByName("store_id").getValue(),
                            configurationRepository.getConfigurationByName("posmaster_username").getValue(),
                            configurationRepository.getConfigurationByName("posmaster_password").getValue(),
                            handler
                    );
            //get data from local SQL
            // PosMaster - Orders
            // PosMaster - Order Items
            // PosMaster - Transactions
            // PosMaster - FuelTransactions
            OPTExport exportData = this.transactionRepository.getPosMasterOrders(configurationRepository.getConfigurationByName("pos_id").getValue());
            // send transaction data to POSMaster - if there are transactions to send
            if (exportData.getTransactions().size() > 0) {
                boolean uploadResult = p.TransactionDataUpload(getBaseContext(), exportData, POSMasterCallBackManager);
                if (uploadResult) {
                    transactionRepository.setTransactionExported(exportData.getOrderIds());
                }
            }
        } catch (MalformedURLException e) {
            throw new RuntimeException(e);
        }

    }

    private void publishKioskTransactions() {
        if (!this.kioskExporting)
            try {
                this.kioskExporting = true;
                for (Transaction transaction : this.transactionRepository.getTransactionsForPublish()) {
                    FuelTransaction fuelTransaction = this.transactionRepository.getFuelTransactionById(transaction.getFuelTransactionId());
                    TransactionRequest transactionRequest = new TransactionRequest();
                    Date date = new Date(transaction.getTime());
                    SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");

                    transactionRequest.setTransactionDateTime(simpleDateFormat.format(date));
                    transactionRequest.setTerminalTransactionId(transaction.getTerminalTransactionId());
                    transactionRequest.setType(transaction.getType());
                    transactionRequest.setStatus(transaction.getStatus());
                    transactionRequest.setAuthorisedAmount((float) (transaction.getAuthorisedAmount() / 100.0D));
                    transactionRequest.setFinalAmount((float) (transaction.getFinalAmount() / 100.0D));
                    transactionRequest.setGstAmount((float) (transaction.getFinalAmount() / 100.0D / 11.00D));
                    transactionRequest.setCardSignature(transaction.getCardSignature());
                    transactionRequest.setVehicleRegistration(fuelTransaction.getVehicleRegistration());
                    transactionRequest.setVehicleOdometer(fuelTransaction.getVehicleOdometer());
                    transactionRequest.setAccountType(transaction.getAccountType());
                    transactionRequest.setApplicationId(transaction.getAid());
                    transactionRequest.setStan(transaction.getStan());
                    transactionRequest.setResponseCode(Integer.parseInt(transaction.getResponseCode()));
                    transactionRequest.setHostResponse(transaction.getHostResponse());
                    transactionRequest.setAuthorizationID(Integer.parseInt(transaction.getAuthorisationId()));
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
                    transactionRequest.fuelTransaction.transactionSeqNumber = Integer.parseInt(fuelTransaction.getTransSeqNumber());
                    transactionRequest.fuelTransaction.pumpNumber = fuelTransaction.getPumpNumber();
                    transactionRequest.fuelTransaction.fuelAmount = fuelTransaction.getMoney();
                    transactionRequest.fuelTransaction.fuelVolume = fuelTransaction.getVolume();
                    transactionRequest.fuelTransaction.fuelPrice = fuelTransaction.getPrice();
                    transactionRequest.fuelTransaction.fuelGradeId = fuelTransaction.getGradeId();

                    StringBuilder fuelGradeName = new StringBuilder();
                    transactionRequest.fuelTransaction.fuelGradeName = configurationRepository.getConfigurationByName(fuelGradeName.append("FG_").append(fuelTransaction.getGradeId()).toString()).getValue();
                    Response response = this.kioskApiService.addKioskTransaction(transactionRequest, this.configurationRepository.getConfigurationByName("kiosk_bearer_token").getValue()).execute();
                    if (response.code() == 200 && ((TransactionResponse) response.body()).isSuccess()) {
                        transaction.setKioskPublished(true);
                        this.transactionRepository.saveTransaction(transaction, fuelTransaction);
                        continue;
                    }
                    StringBuilder stringBuilder1 = new StringBuilder();
                    Log.e("KioskAPI Exception", stringBuilder1.append("HTTP CODE").append(String.valueOf(response.code())).append(response.message()).toString(), null);
                }
                this.kioskExporting = false;
            } catch (IOException iOException) {
                RuntimeException runtimeException = new RuntimeException(iOException);
                throw runtimeException;
            }
    }

    private void authenticateKiosk() throws IOException {
        AuthenticationRequest authenticationRequest = new AuthenticationRequest();

        authenticationRequest.setHash(this.configurationRepository.getConfigurationByName("kiosk_hash_key").getValue());
        Response response = this.kioskApiService.authenticateKiosk(authenticationRequest).execute();

        StringBuilder stringBuilder = new StringBuilder();
        String str = stringBuilder.append("Bearer ").append(((AuthenticationResponse) response.body()).getMessage()).toString();

        IConfigurationRepository iConfigurationRepository = this.configurationRepository;
        Configuration configuration = new Configuration("kiosk_bearer_token", str);
        iConfigurationRepository.addConfiguration(configuration);
    }

    private void populateFuelGradeNames() throws InterruptedException {

        Thread thread = new Thread(new Runnable() {
            public void run() {

                for (GradePrice gradePrice : OPTService.this.forecourtController.getConfiguredGradePrices().getGradePrices())
                    gradePrice.setName(OPTService.this.configurationRepository.getConfigurationByName(gradePrice.getLabel()).getValue());
                for (FuelPoint fuelPoint : OPTService.this.forecourtController.getConfiguredFuelPoints()) {
                    if (fuelPoint.getGradePrices() != null)
                        for (GradePrice gradePrice : fuelPoint.getGradePrices())
                            gradePrice.setName(OPTService.this.configurationRepository.getConfigurationByName(gradePrice.getLabel()).getValue());
                }

            }
        });
        try {
            thread.start();
            thread.join();
            return;
        } catch (InterruptedException interruptedException) {

        }
    }

    private void configureLocalSqlite() throws IOException, InterruptedException {
        ArrayList<Configuration> arrayList = new ArrayList();
        try {
            PropertyReader propertyReader = new PropertyReader(getBaseContext());
            this.propertyReader = propertyReader;
            this.properties = propertyReader.getMyProperties("kiosk.properties");

            arrayList.add(new Configuration("pos_id", this.properties.getProperty("pos_id")));
            arrayList.add(new Configuration("posmaster_host", BuildConfig.posmaster_host));
            arrayList.add(new Configuration("posmaster_username", BuildConfig.posmaster_username));
            arrayList.add(new Configuration("posmaster_password", BuildConfig.posmaster_password));
            arrayList.add(new Configuration("kiosk_api", BuildConfig.kiosk_api));
            arrayList.add(new Configuration("kiosk_id", this.properties.getProperty("kiosk_id")));
            arrayList.add(new Configuration("kiosk_name", this.properties.getProperty("kiosk_name")));
            arrayList.add(new Configuration("kiosk_validation_code", this.properties.getProperty("kiosk_validation_code")));
            arrayList.add(new Configuration("store_id", this.properties.getProperty("store_id")));
            arrayList.add(new Configuration("store_name", this.properties.getProperty("store_name")));
            arrayList.add(new Configuration("store_address_1", this.properties.getProperty("store_address_1")));
            arrayList.add(new Configuration("store_city", this.properties.getProperty("store_city")));
            arrayList.add(new Configuration("store_state", this.properties.getProperty("store_state")));
            arrayList.add(new Configuration("store_postcode", this.properties.getProperty("store_postcode")));
            arrayList.add(new Configuration("store_abn", this.properties.getProperty("store_abn")));
            arrayList.add(new Configuration("store_currency", this.properties.getProperty("store_currency")));
            arrayList.add(new Configuration("forecourt_controller_ip", this.properties.getProperty("forecourt_controller_ip")));
            arrayList.add(new Configuration("forecourt_controller_port", this.properties.getProperty("forecourt_controller_port")));
            arrayList.add(new Configuration("forecourt_controller_type", this.properties.getProperty("forecourt_controller_type")));
            arrayList.add(new Configuration("FG_01", this.properties.getProperty("FG_01")));
            arrayList.add(new Configuration("FG_02", this.properties.getProperty("FG_02")));
            arrayList.add(new Configuration("FG_03", this.properties.getProperty("FG_03")));
            arrayList.add(new Configuration("FG_04", this.properties.getProperty("FG_04")));
            arrayList.add(new Configuration("FG_05", this.properties.getProperty("FG_05")));
            arrayList.add(new Configuration("FG_06", this.properties.getProperty("FG_06")));
            arrayList.add(new Configuration("FG_07", this.properties.getProperty("FG_07")));
            arrayList.add(new Configuration("FG_08", this.properties.getProperty("FG_08")));
            arrayList.add(new Configuration("FG_09", this.properties.getProperty("FG_09")));

            this.configurationRepository.addAllConfigurations(arrayList);

        } catch (Exception exception) {
            throw exception;
        }

    }

    private void fetchWhitecardUserReceiptData(String whitecardUserId) {
        Log.i("ReceiptProcessActivity", "fetching receipts for: " + whitecardUserId);
        try {
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    whiteCardReceipts = transactionRepository.getWhitecardUserReceipt(whitecardUserId);
                }
            });

            thread.start();
            thread.join();
        } catch (Exception exception) {
            this.serviceEvents.systemError("Receipt Data Failed", exception);
        }
    }
    private void fetchCardUserReceiptData(String cardSignature){
        Log.i("ReceiptProcessActivity", "fetching receipts for: " + cardSignature);
        try {
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    cardReceipts = transactionRepository.getCardUserReceipt(cardSignature);
                }
            });

            thread.start();
            thread.join();
        } catch (Exception exception) {
            this.serviceEvents.systemError("Receipt Data Failed", exception);
        }
    }

    private void validateKiosk() throws IOException {
        if (this.configurationRepository.getConfigurationByName("kiosk_hash_key") != null) {
            Log.i("validateKiosk", "Kiosk Hash Key in local storage");
        } else {
            ValidationRequest validationRequest = new ValidationRequest();
            validationRequest.id = this.configurationRepository.getConfigurationByName("kiosk_id").getValue();
            validationRequest.validCode = this.configurationRepository.getConfigurationByName("kiosk_validation_code").getValue();
            validationRequest.deviceID = Settings.Secure.getString(getContentResolver(), "android_id");
            validationRequest.configs = this.configurationRepository.getConfigurationList();
            try {

                Response response = this.kioskApiService.validateKiosk(validationRequest).execute();
                this.configurationRepository.addConfiguration(new Configuration("kiosk_hash_key", ((ValidationResponse) response.body()).getMessage()));


            } catch (Exception exception) {
                throw exception;
            }
        }
    }

    private UserResponse authoriseWhiteCard(WhiteCardUser paramWhiteCardUser) throws Exception {
        AtomicReference<UserResponse> atomicReference = new AtomicReference();
        try {

            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    kioskApiService.getKioskUserDetail(paramWhiteCardUser.getUser(), configurationRepository.getConfigurationByName("kiosk_bearer_token").getValue());
                }
            });
            thread.start();
            thread.join();
            return atomicReference.get();
        } catch (Exception exception) {
            throw exception;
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
                        trx.setStatus(TransactionStatus.CARD_AUTHORIZING.getState());
                        trx.setTerminalId(Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue()));
                        trx.setTime(Instant.now().toEpochMilli());

                        long trxId = transactionRepository.saveTransaction(trx, fTrx);
                        trx.setId(trxId);


                        Call<UserResponse> user = kioskApiService.getKioskUserDetail(paramWhiteCardUser.getUser(), configurationRepository.getConfigurationByName("kiosk_bearer_token").getValue());
                        Response<UserResponse> userResponse = user.execute();

                        if (userResponse.code() == 200) {
                            fTrx.setWhitecardAccountId(userResponse.body().account.id);
                            fTrx.setWhitecardAccountEmail(userResponse.body().account.email);
                            fTrx.setWhitecardAccountName(userResponse.body().account.name);
                            fTrx.setWhitecardUserName(userResponse.body().userName);
                            trx.setCardSignature(userResponse.body().userName);
                            //Record the fact that we have a transaction - status = 1
                            if (userResponse.body().active) {
                                atomicInteger.set(TransactionStatus.CARD_AUTHORIZED.getState());
                            } else {
                                atomicInteger.set(TransactionStatus.CARD_AUTH_REJECTED.getState());
                            }

                        } else {
                            atomicInteger.set(TransactionStatus.TRX_ERROR.getState());
                        }
                        trx.setStatus(atomicInteger.get()); //update the transaction status - status = atomicInteger value (2,12,99)
                        transactionRepository.saveTransaction(trx, fTrx);

                    } catch (IOException e) {
                        //rather than throw the exception - navigate the user to a transaction failed UI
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

}