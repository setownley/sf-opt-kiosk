package com.smartfuel.service;

import android.app.Activity;
import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.os.HandlerCompat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.google.gson.JsonPrimitive;

import com.smartfuel.BuildConfig;
import com.smartfuel.PropertyReader;
import com.smartfuel.components.DaggerIKioskComponent;
import com.smartfuel.enums.TransactionStatus;
//import com.smartfuel.models.forecourt.POSTEC.LogonRequest;
import com.smartfuel.models.forecourt.PSS5000.AuthorizeFuellingPointRequest;
import com.smartfuel.models.forecourt.PSS5000.ChangePriceSetRequest;
import com.smartfuel.models.forecourt.PSS5000.ClearSupTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.HeartbeatRequest;
import com.smartfuel.models.forecourt.PSS5000.JPLResponse;
import com.smartfuel.models.forecourt.PSS5000.LogonRequest;
import com.smartfuel.models.forecourt.PSS5000.PreparePrepaidTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.PriceSetRequest;
import com.smartfuel.models.forecourt.PSS5000.SupTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.views.FuelPoint;
import com.smartfuel.models.forecourt.PSS5000.views.GradePrice;
import com.smartfuel.models.kiosk.AuthenticationRequest;
import com.smartfuel.models.kiosk.AuthenticationResponse;
import com.smartfuel.models.kiosk.TransactionRequest;
import com.smartfuel.models.kiosk.TransactionResponse;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.kiosk.ValidationRequest;
import com.smartfuel.models.kiosk.ValidationResponse;
import com.smartfuel.models.posmaster.OPTExport;
import com.smartfuel.models.posmaster.Order;
import com.smartfuel.models.posmaster.fuelPriceUpdateResponse;
import com.smartfuel.models.sqlite.Configuration;
import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.models.sqlite.PSS5000Transaction;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.models.transaction.WhiteCardUser;
import com.smartfuel.modules.KioskModule;
import com.smartfuel.modules.NetworkModule;
import com.smartfuel.modules.OptModule;
import com.smartfuel.network.TCPMessenger;
import com.smartfuel.posmaster.IPOSMasterCallBack;
import com.smartfuel.posmaster.POSMaster;
import com.smartfuel.posmaster.POSMasterAPIResponse;
import com.smartfuel.repository.IConfigurationRepository;
import com.smartfuel.repository.IPSS5000TransactionRespository;
import com.smartfuel.repository.ITransactionRepository;

import org.json.JSONException;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;
import java.sql.Array;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.Vector;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.inject.Inject;

import retrofit2.Call;
import retrofit2.Response;

public class OPTService extends Service implements PSS5000Service.Callback {
    @Inject
    public IPSS5000TransactionRespository pss5000TransactionRepository;
    @Inject
    public IKioskApiService kioskApiService;
    @Inject
    public IConfigurationRepository configurationRepository;
    @Inject
    public ITransactionRepository transactionRepository;

    private IPOSMasterCallBack POSMasterCallBackManager;

    private IServiceEvents serviceEvents;
    private final IBinder mBinder = (IBinder) new LocalBinder();
    private PropertyReader propertyReader;
    private Properties properties;
    private ObjectMapper objectMapper;
    private Handler handler = new Handler();
    private Runnable serviceRunnable = new Runnable() {
        public void run() {
        }
    };
    protected boolean kioskExporting = false;
    protected List<WhiteCardReceipt> receipts;
    protected int posId;
    public PSS5000Service pss5000Service;

    //public POSTECService postecService;

    @Override
    public void ClearFuelTransactionBuffer(JPLResponse response) {
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                String strTerminalId = configurationRepository.getConfigurationByName("pos_id").getValue();
                int terminalId = Integer.parseInt(strTerminalId);
                int trnStatus = TransactionStatus.PUMP_FINISHED.getState();
                int fuelPointId = response.data.get("FpId").asInt();
                String strFuelPointId = response.data.get("FpId").asText();
                String trnSeqNumber = response.data.get("TransSeqNo").asText();
                String volume = response.data.get("TransPars").get("Vol_e").asText();
                String moneyDue = response.data.get("TransPars").get("Money_e").asText();
                String fuelgradeId = response.data.get("TransPars").get("FcGradeId").asText();

                Long price = response.data.get("TransPars").get("Price_e").asLong();

                Transaction trx = transactionRepository.getCurrentTransaction(terminalId, trnStatus, fuelPointId);
                FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());
                if (trx.getProcessor().equals("WC")) {
                    trx.setResponseCode("0");
                    trx.setHostResponse("APPROVED");
                    trx.setAuthorisationId(String.valueOf(trx.getId()));
                    trx.setPanSeqNumber(trnSeqNumber);
                    trx.setAccountType("WhiteCard");
                    trx.setAid("WHITECARD");
                }
                trx.setStatus(TransactionStatus.CARD_CAPTURED.getState());
                fTrx.setPrice(price);
                transactionRepository.saveTransaction(trx, fTrx);

                pss5000Service.CompleteFuelTransaction(new ClearSupTransactionRequest(strFuelPointId, strTerminalId, trnSeqNumber, volume, moneyDue));
                pss5000TransactionRepository.clearPss5000Transaction(terminalId, fuelPointId, fuelgradeId);
            }
        });
        worker.start();
    }

    @Override
    public void FuelStatusUpdate(JPLResponse response) throws InterruptedException {
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                saveFuelControllerStatus(response.data);
            }
        });
        worker.start();
        worker.join();
    }

    @Override
    public void FuelTransactionComplete(JPLResponse response) {
        //update the transaction status = 4 and release the fuel point
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                if (response.subCode.equals("03H")) {
                    String strTerminalId = configurationRepository.getConfigurationByName("pos_id").getValue();
                    int terminalId = Integer.parseInt(strTerminalId);
                    int trnStatus = TransactionStatus.PUMP_AUTHORIZED.getState();
                    int fuelPointId = response.data.get("FpId").asInt();
                    String strFuelPointId = response.data.get("FpId").asText();
                    String gradeId = response.data.get("TransInSupBuffer").get(0).get("FcGradeId").asText();
                    String trnSeqNumber = response.data.get("TransInSupBuffer").get(0).get("TransSeqNo").asText();
                    String trnInfoMask = response.data.get("TransInSupBuffer").get(0).get("TransInfoMask").get("value").asText();
                    long volume = response.data.get("TransInSupBuffer").get(0).get("Vol_e").asLong();
                    //String strVolume =response.data.get("TransInSupBuffer").get(0).get("Vol_e").asText();
                    long moneyDue = response.data.get("TransInSupBuffer").get(0).get("MoneyDue_e").asLong();
                    //String strMoneyDue = response.data.get("TransInSupBuffer").get(0).get("MoneyDue_e").asText();
                    ArrayList<String> infoItemsList = new ArrayList<>(4);
                    infoItemsList.add("51");
                    //v.add("61");
                    //v.add("62");
                    infoItemsList.add("64");
                    infoItemsList.add("65");
                    infoItemsList.add("66");
                    //v.add("71");
                    //v.add("73");
                    //v.add("74");
                    // get the current transaction for this fuel point and terminal with a transaction  status = 3
                    Transaction trx = transactionRepository.getCurrentTransaction(terminalId, trnStatus, fuelPointId);
                    FuelTransaction fTrx = transactionRepository.getFuelTransactionById(trx.getFuelTransactionId());

                    trx.setStatus(TransactionStatus.PUMP_FINISHED.getState());
                    trx.setFinalAmount(trx.getAuthorisedAmount() - moneyDue);

                    fTrx.setGradeId(gradeId);
                    fTrx.setVolume(volume);
                    fTrx.setMoneyDue(moneyDue);
                    fTrx.setTransSeqNumber(trnSeqNumber);
                    fTrx.setTransInfoMask(trnInfoMask);
                    transactionRepository.saveTransaction(trx, fTrx);
                    pss5000Service.FetchFuelTransaction(new SupTransactionRequest(strTerminalId, strFuelPointId, trnSeqNumber, infoItemsList));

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
    public void FuelPointPrePaidSetupComplete(String fuelpointId) {
        // authorise the fuel point now
        pss5000Service.AuthorizeFuellingPoint(new AuthorizeFuellingPointRequest(fuelpointId, String.valueOf(this.posId)));
    }

    @Override
    public void SetupComplete() throws InterruptedException {
        Log.i("onSetupComplete", "executing");
        //TODO: Add the scheduled timers here for export and publish of transaction data
        ScheduledExecutorService scheduledHeartbeatExecutorService = null;
        ScheduledExecutorService scheduledKioskExecutorService = null;
        ScheduledExecutorService scheduledPOSMasterFuelPriceExecutorService = null;

        Handler POSMasterThreadHandler = HandlerCompat.createAsync(Looper.myLooper());

        try {
            scheduledHeartbeatExecutorService = Executors.newSingleThreadScheduledExecutor();
            scheduledKioskExecutorService = Executors.newSingleThreadScheduledExecutor();
            scheduledPOSMasterFuelPriceExecutorService = Executors.newSingleThreadScheduledExecutor();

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
                       pss5000Service.Heartbeat(new HeartbeatRequest());
                    } catch (Exception e) {
                        Log.e("OPTService", "Heartbeat Failed", e);
                        serviceEvents.systemError("Out of Service",e);
                    }
                }
            }, 10, 10, TimeUnit.SECONDS);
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

    @Override
    public void FuelPriceUpdateComplete(String tempFuelPriceFile, String catalogId, String catalogType) {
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
            throw new RuntimeException(e);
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
                .build().inject(this);
        if (this.objectMapper == null)
            this.objectMapper = new ObjectMapper();

        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    configureLocalSqlite();
                    validateKiosk();
                    authenticateKiosk();

                    pss5000Service = new PSS5000Service(
                            configurationRepository.getConfigurationByName("forecourt_controller_ip").getValue(),
                            OPTService.this,
                           OPTService.this);

                    //postecService = new POSTECService("192.168.1.120",OPTService.this, OPTService.this);
                    //posId = Integer.parseInt(configurationRepository.getConfigurationByName("pos_id").getValue());

                } catch (IOException e) {
                    throw new RuntimeException(e);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        });
        /*Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                serviceEvents.systemError("Service Startup Failed",e);
            }
        });*/
        //Thread thread = new Thread(new OPTService$$ExternalSyntheticLambda0(this));
        try {
            thread.start();
            thread.join();
            this.handler.postDelayed(this.serviceRunnable, 0L);

        } catch (Exception exception) {
            this.serviceEvents.systemError("Service Configuration Failed", exception);
        }
        return START_STICKY;
    }

    public void registerClient(Activity activity) {
        this.serviceEvents = (IServiceEvents) activity;
    }

    public void PrepareCustomerReceipt(String paramString) {
        try {
            fetchUserReceiptData(((WhiteCardUser) this.objectMapper.getFactory().createParser(paramString).readValueAs(WhiteCardUser.class)).getUser());
            if(this.receipts == null || this.receipts.size() ==0)
            {
                this.serviceEvents.systemError("No Receipts Available",null);
            }
            else
            {
                this.serviceEvents.customerReceiptDataReady(this.receipts);
            }

        } catch (IOException iOException) {
            this.serviceEvents.systemError("Customer Receipt Failed", iOException);
        }
    }

    public void LogonForecourtController() {
        ArrayList<Integer> arrayList = new ArrayList(1);
        arrayList.add(0, Integer.valueOf(2));
        try {
            //DOMS Controller
            LogonRequest logonRequest = new LogonRequest("POS,RI,APPL_ID=OPT60,UNSO_TRBUFSTA_3,UNSO_INSTSTA_1,UNSO_FPSTA_3:MFDR=3", "0061", String.valueOf(posId), arrayList);
            this.pss5000Service.Logon(logonRequest);

            //POSTEC Controller
            //LogonRequest logonRequest = new LogonRequest("15","001","OPT61","1.00");
            //this.postecService.Logon(logonRequest);

        } catch (Exception exception) {
            this.serviceEvents.systemError("Forecourt Controller Logon Failed", exception);
        }
    }

    public class LocalBinder extends Binder {
        public OPTService getServiceInstance() {
            return OPTService.this;
        }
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
                    preparePrepaidTransactionRequest = new PreparePrepaidTransactionRequest(pumpNumber, String.valueOf(posId), "0", String.valueOf(transactionAmount));
                    this.pss5000Service.PreparePrepaidTransaction(preparePrepaidTransactionRequest);
                    break;
            }
            //preparePrepaidTransactionRequest.systemError("Out of Service", null);
        } catch (Exception exception) {
            this.serviceEvents.systemError("Whitecard Auth Failed", exception);
        }
    }

    private void applyFuelPriceUpdate(String fileName) {
        // use the file data to apply the new prices
        ArrayList<GradePrice> currentGradePrices = this.pss5000Service.getConfiguredGradePrices().getGradePrices();
        String currentPriceSetId = String.valueOf(this.pss5000Service.getConfiguredGradePrices().getPriceSetId());

        try {
            // read the file data from the POSMaster download
            ArrayList<String> fuelPriceFileData = readFuelPriceFile(fileName);
            String catalogId = fileName.substring(0, 36);
            String catalogType = fuelPriceFileData.get(0);

            String PriceSetActivationDateTime = fuelPriceFileData.get(3).replace(':', ' ').replace('-', ' ').replace('T', ' ').trim();
            PriceSetActivationDateTime = PriceSetActivationDateTime.substring(0, PriceSetActivationDateTime.indexOf('.'));
            PriceSetActivationDateTime = PriceSetActivationDateTime.replace(" ", "");
            ArrayList<String> priceGroupIds = this.pss5000Service.getConfiguredGradePrices().getPriceGroupId();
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
            // format price set message and send to controller
            ChangePriceSetRequest newPriceRequest = new ChangePriceSetRequest(currentPriceSetId, priceGroupIds, fuelGrades, priceGroups, PriceSetActivationDateTime);
            // apply fuel price change on forecourt controller
            pss5000Service.ChangeFuelPrices(newPriceRequest);
            // notify posmaster that catalog has been applied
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

    private void saveFuelControllerStatus(JsonNode paramJsonNode) {
        try {
            PSS5000Transaction pSS5000Transaction = new PSS5000Transaction();
            pSS5000Transaction.setTime(Instant.now().toEpochMilli());
            if (paramJsonNode.get("FpId") != null)
                pSS5000Transaction.setFpId(paramJsonNode.get("FpId").asInt());
            if (paramJsonNode.get("FpLockId") != null)
                pSS5000Transaction.setFpLockId(paramJsonNode.get("FpLockId").asInt());
            if (paramJsonNode.get("FcGradeId") != null)
                pSS5000Transaction.setFcGradeId(paramJsonNode.get("FcGradeId").asText());
            JsonNode jsonNode = paramJsonNode.get("FpMainState");
            if (jsonNode != null)
                pSS5000Transaction.setFpMainState(paramJsonNode.get("FpMainState").get("value").asText());
            if (paramJsonNode.get("FpSupplStatusPars") != null) {
                if (paramJsonNode.get("FpSupplStatusPars").get("FpSubStates2") != null)
                    pSS5000Transaction.setFpSubState2(paramJsonNode.get("FpSupplStatusPars").get("FpSubStates2").get("value").asText());
                if (paramJsonNode.get("FpSupplStatusPars").get("FpSubStates4") != null)
                    pSS5000Transaction.setFpSubState4(paramJsonNode.get("FpSupplStatusPars").get("FpSubStates4").get("value").asText());
                if (paramJsonNode.get("FpSupplStatusPars").get("FuellingDataMon_e") != null)
                    pSS5000Transaction.setFuellingDataMonE(paramJsonNode.get("FpSupplStatusPars").get("FuellingDataMon_e").asLong());
                if (paramJsonNode.get("FpSupplStatusPars").get("FuellingDataVol_e") != null)
                    pSS5000Transaction.setFuellingDataVolE(paramJsonNode.get("FpSupplStatusPars").get("FuellingDataVol_e").asLong());
            }
            if (pSS5000Transaction.getFpId() != 0 && pSS5000Transaction.getFpLockId() != 0 && !pSS5000Transaction.getFcGradeId().equals("00"))
                this.pss5000TransactionRepository.savePss5000Transaction(pSS5000Transaction);
            return;
        } catch (Exception exception) {
            throw exception;
        }
    }
private void exportKioskTransactions()
{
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
        OPTExport exportData =  this.transactionRepository.getPosMasterOrders(configurationRepository.getConfigurationByName("pos_id").getValue());
        // send transaction data to POSMaster

        boolean uploadResult = p.TransactionDataUpload(getBaseContext(), exportData,POSMasterCallBackManager);
        if(uploadResult){
            transactionRepository.setTransactionExported(exportData.getOrderIds());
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

    private void authenticateKiosk() throws Exception {
        try {
            AuthenticationRequest authenticationRequest = new AuthenticationRequest();

            authenticationRequest.setHash(this.configurationRepository.getConfigurationByName("kiosk_hash_key").getValue());
            Response response = this.kioskApiService.authenticateKiosk(authenticationRequest).execute();

            StringBuilder stringBuilder = new StringBuilder();
            String str = stringBuilder.append("Bearer ").append(((AuthenticationResponse) response.body()).getMessage()).toString();

            IConfigurationRepository iConfigurationRepository = this.configurationRepository;
            Configuration configuration = new Configuration("kiosk_bearer_token", str);
            iConfigurationRepository.addConfiguration(configuration);

        } catch (Exception exception) {
            throw exception;
        }
    }

    private void populateFuelGradeNames() throws InterruptedException {
        /*Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                serviceEvents.systemError("Service Startup Failed",e);
            }
        });*/
        Thread thread = new Thread(new Runnable() {
            public void run() {
                for (GradePrice gradePrice : OPTService.this.pss5000Service.getConfiguredGradePrices().getGradePrices())
                    gradePrice.setName(OPTService.this.configurationRepository.getConfigurationByName(gradePrice.getLabel()).getValue());
                for (FuelPoint fuelPoint : OPTService.this.pss5000Service.getConfiguredFuelPoints()) {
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
            //throw interruptedException;
        }
    }

    private void configureLocalSqlite() throws IOException, InterruptedException {
        ArrayList<Configuration> arrayList = new ArrayList();
        try {
            PropertyReader propertyReader = new PropertyReader(getBaseContext());
            this.propertyReader = propertyReader;
            this.properties = propertyReader.getMyProperties("kiosk.properties");

            arrayList.add(new Configuration("pos_id", BuildConfig.pos_id));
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
            arrayList.add(new Configuration("forecourt_controller_ip", this.properties.getProperty("forecourt_controller_ip")));
            arrayList.add(new Configuration("forecourt_controller_port", this.properties.getProperty("forecourt_controller_port")));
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

    private void fetchUserReceiptData(String paramString) {
        Log.i("ReceiptProcessActivity", "fetching receipts for: " + paramString);
        try {
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    receipts = transactionRepository.getWhitecardUserReceipt(paramString);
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
           /* Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread t, Throwable e) {
                    serviceEvents.systemError("Service Startup Failed",e);
                }
            });*/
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
           /* Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread t, Throwable e) {
                    serviceEvents.systemError("Service Startup Failed",e);
                }
            });*/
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
                        throw new RuntimeException(e);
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