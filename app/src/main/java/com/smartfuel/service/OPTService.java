package com.smartfuel.service;

import android.app.Activity;
import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.Nullable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfuel.BuildConfig;
import com.smartfuel.PropertyReader;
import com.smartfuel.models.forecourt.PSS5000.JPLResponse;
import com.smartfuel.models.forecourt.PSS5000.LogonRequest;
import com.smartfuel.models.forecourt.PSS5000.PreparePrepaidTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.views.FuelPoint;
import com.smartfuel.models.forecourt.PSS5000.views.GradePrice;
import com.smartfuel.models.kiosk.AuthenticationRequest;
import com.smartfuel.models.kiosk.AuthenticationResponse;
import com.smartfuel.models.kiosk.TransactionRequest;
import com.smartfuel.models.kiosk.TransactionResponse;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.kiosk.ValidationRequest;
import com.smartfuel.models.kiosk.ValidationResponse;
import com.smartfuel.models.sqlite.Configuration;
import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.models.sqlite.PSS5000Transaction;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.models.transaction.WhiteCardUser;
import com.smartfuel.modules.KioskModule;
import com.smartfuel.modules.NetworkModule;
import com.smartfuel.modules.OptModule;
import com.smartfuel.repository.IConfigurationRepository;
import com.smartfuel.repository.IPSS5000TransactionRespository;
import com.smartfuel.repository.ITransactionRepository;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.inject.Inject;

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

    @Override
    public void ClearFuelTransactionBuffer(JPLResponse response) {

    }

    @Override
    public void FuelStatusUpdate(JPLResponse response) {

    }

    @Override
    public void FuelTransactionComplete(JPLResponse response) {

    }

    @Override
    public void onError(Throwable throwable) {
        Log.e("OPTService", "onError", throwable);
        this.serviceEvents.systemError("OPTService Failed", throwable);
    }

    @Override
    public void onFuelPointAuthorized(String param1String) {

    }

    @Override
    public void onFuelPointPrePaidSetupComplete(String param1String) {

    }

    @Override
    public void onSetupComplete() throws InterruptedException {

    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return this.mBinder;
    }

    @Override
    public void onCreate () {
        super.onCreate();
    }

    @Override
    public int onStartCommand (Intent paramIntent,int paramInt1, int paramInt2){
        /*DaggerIKioskComponent
                .builder()
                .kioskModule(new KioskModule(this))
                .optModule(new OptModule(this))
                .networkModule(new NetworkModule(this))
                .build().inject(this);*/
        if (this.objectMapper == null)
            this.objectMapper = new ObjectMapper();

        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    configureLocalSqlite();
                    validateKiosk();
                    authenticateKiosk();
                    populateFuelGradeNames();

                } catch (IOException e) {
                    throw new RuntimeException(e);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        });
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
    public void PrepareCustomerReceipt (String paramString){
        try {
            fetchUserReceiptData(((WhiteCardUser) this.objectMapper.getFactory().createParser(paramString).readValueAs(WhiteCardUser.class)).getUser());
            this.serviceEvents.customerReceiptDataReady(this.receipts);
        } catch (IOException iOException) {
            this.serviceEvents.systemError("Customer Receipt Failed", iOException);
        }
    }
    public void LogonForecourtController () {
        ArrayList<Integer> arrayList = new ArrayList(1);
        arrayList.add(0, Integer.valueOf(2));
        try {
            LogonRequest logonRequest = new LogonRequest("POS,RI,APPL_ID=OPT60,UNSO_TRBUFSTA_3,UNSO_INSTSTA_1,UNSO_FPSTA_3:MFDR=3", "0061", "60", arrayList);
            this.pss5000Service.Logon(logonRequest);
        } catch (Exception exception) {
            this.serviceEvents.systemError("Forecourt Controller Logon Failed", exception);
        }
    }
    public class LocalBinder extends Binder {
        public OPTService getServiceInstance() {
            return OPTService.this;
        }
    }

    public void AuthoriseWhiteCardTransaction (String paramString1, String paramString2,
                                               long paramLong){
        try {
            
            PreparePrepaidTransactionRequest preparePrepaidTransactionRequest = null;
            switch (authoriseWhiteCardTransaction((WhiteCardUser) this.objectMapper.getFactory().createParser(paramString1).readValueAs(WhiteCardUser.class), paramString2, paramLong)) {
                case 12:
                    this.serviceEvents.systemError("Card Auth Declined", null);
                    return;
                case 2:
                    preparePrepaidTransactionRequest = new PreparePrepaidTransactionRequest(paramString2, String.valueOf(this.posId), "0", String.valueOf(paramLong));
                    this.pss5000Service.PreparePrepaidTransaction(preparePrepaidTransactionRequest);
                    return;
            }
            //preparePrepaidTransactionRequest.systemError("Out of Service", null);
        } catch (Exception exception) {
            this.serviceEvents.systemError("Whitecard Auth Failed", exception);
        }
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
                    transactionRequest.setType(transaction.getType());
                    transactionRequest.setStatus(transaction.getStatus());
                    transactionRequest.setAuthorisedAmount((float) transaction.getAuthorisedAmount());
                    transactionRequest.setFinalAmount((float) transaction.getFinalAmount());
                    transactionRequest.setGstAmount((float) (transaction.getFinalAmount() / 11.0D));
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
                    transactionRequest.fuelTransaction.fuelAmount = (float) fuelTransaction.getMoney();
                    transactionRequest.fuelTransaction.fuelVolume = (float) fuelTransaction.getVolume();
                    transactionRequest.fuelTransaction.fuelPrice = (float) fuelTransaction.getPrice();
                    transactionRequest.fuelTransaction.fuelGradeId = fuelTransaction.getGradeId();
                    TransactionRequest.FuelTransaction fuelTransaction1 = transactionRequest.fuelTransaction;
                    IConfigurationRepository iConfigurationRepository = this.configurationRepository;
                    StringBuilder stringBuilder2 = new StringBuilder();
                    fuelTransaction1.fuelGradeName = iConfigurationRepository.getConfigurationByName(stringBuilder2.append("FG_").append(fuelTransaction.getGradeId()).toString()).getValue();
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
        Thread thread = new Thread(new Runnable() {
            public void run() {
                for (GradePrice gradePrice : OPTService.this.pss5000Service.getConfiguredGradePrices())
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
            throw interruptedException;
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
            return;

        } catch (Exception exception) {
            throw exception;
        }

    }
    private void fetchUserReceiptData (String paramString){
        Log.i("ReceiptProcessActivity", "fetching receipts for: " + paramString);
        try {
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    transactionRepository.getWhitecardUserReceipt(paramString);
                }
            });

            thread.start();
            thread.join();
        } catch (Exception exception) {
            this.serviceEvents.systemError("Receipt Data Failed", exception);
        }
    }
    private void validateKiosk () throws IOException {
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
                    kioskApiService.getKioskUserDetail(paramWhiteCardUser.getUser(),configurationRepository.getConfigurationByName("kiosk_bearer_token").getValue());
                }
            });
            thread.start();
            thread.join();
            return atomicReference.get();
        } catch (Exception exception) {
            throw exception;
        }
    }
    private int authoriseWhiteCardTransaction(WhiteCardUser paramWhiteCardUser, String paramString, long paramLong) throws InterruptedException {
        AtomicInteger atomicInteger = new AtomicInteger(99);
        try {
           Thread thread = new Thread(new Runnable() {
               @Override
               public void run() {

               }
           });
            thread.start();
            thread.join();
            return atomicInteger.get();
        } catch (Exception exception) {
            throw exception;
        }
    }

}