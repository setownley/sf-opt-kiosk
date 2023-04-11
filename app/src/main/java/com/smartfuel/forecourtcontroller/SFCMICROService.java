package com.smartfuel.forecourtcontroller;

import android.util.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.smartfuel.models.forecourt.PSS5000.ChangePriceSetRequest;
import com.smartfuel.models.forecourt.smartfuel.AuthorizeFuellingPointRequest;
import com.smartfuel.models.forecourt.smartfuel.CancelFuellingPointAuthorizeRequest;
import com.smartfuel.models.forecourt.smartfuel.ClearSupTransactionRequest;
import com.smartfuel.models.forecourt.smartfuel.HeartbeatRequest;
import com.smartfuel.models.forecourt.smartfuel.JPLResponse;
import com.smartfuel.models.forecourt.smartfuel.LogonRequest;
import com.smartfuel.models.forecourt.smartfuel.PreparePrepaidTransactionRequest;
import com.smartfuel.models.forecourt.smartfuel.PriceSetRequest;
import com.smartfuel.models.forecourt.smartfuel.SupTransactionRequest;
import com.smartfuel.models.forecourt.FuelPoint;
import com.smartfuel.models.forecourt.GradePrice;
import com.smartfuel.models.forecourt.GradePrices;
import com.smartfuel.models.sqlite.ForecourtControllerTransaction;
import com.smartfuel.network.Constant;
import com.smartfuel.network.SocketConfig;
import com.smartfuel.network.TCPMessenger;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;

public class SFCMICROService extends ForecourtController implements IForecourtControllerService, TCPMessenger.Callback<JPLResponse> {
    private final Callback callbackHandler;

    private ArrayList<FuelPoint> configuredFuelPoints;

    private GradePrices configuredGradePrices;

    private String forecourtControllerIP;

    private Gson json;
    private final SocketConfig socketConfig;

    <T> SFCMICROService(String controllerIP, int port, Callback<T> callback) {
        this.forecourtControllerIP = controllerIP;
        this.json = (new GsonBuilder()).create();
        this.callbackHandler = callback;
        socketConfig = new SocketConfig(port, Constant.DEFAULT_TIME_OUT);
    }
    private void readConfiguration(JPLResponse paramJPLResponse) {
        Iterator<JsonNode> iterator;

        switch (paramJPLResponse.name) {
            default:
                break;
            case "FpSupTransBufStatus_resp":
                break;
            case "FpStatus_resp":
                Log.i("MultiMsg Response Type", paramJPLResponse.data.asText());
                //iterator = paramJPLResponse.data.findValue("FpId").elements();
                //if (iterator != null)
                    setupFuelPoints(paramJPLResponse.data);
                GetFuelPriceData();
                break;
        }
        Log.i("MultiMsgResponse", paramJPLResponse.toString());
    }
    private void setupFuelPoints(JsonNode fuelpointJsonNode) {
        this.configuredFuelPoints = new ArrayList<>();
        //while (paramIterator.hasNext()) {
            //JsonNode jsonNode1 = paramIterator.next();
            FuelPoint fuelPoint = new FuelPoint();
            fuelPoint.setId(fuelpointJsonNode.get("FpId").asText());
            fuelPoint.setState(fuelpointJsonNode.get("FpMainState").get("value").asText());
            JsonNode jsonNode2 = fuelpointJsonNode.get("FpSupplStatusPars").get("FpAvailableGrades");
            if (jsonNode2 != null) {
                ArrayList<GradePrice> arrayList = new ArrayList();
                Iterator<JsonNode> iterator = jsonNode2.elements();
                while (iterator.hasNext()) {
                    JsonNode jsonNode = iterator.next();
                    GradePrice gradePrice = new GradePrice();
                    gradePrice.setId(jsonNode.asText());
                    gradePrice.setLabel("FG_" + jsonNode.asText());
                    arrayList.add(gradePrice);
                }
                fuelPoint.setGradePrices(arrayList);
            }
            this.configuredFuelPoints.add(fuelPoint);
        //}
    }
    private void setupGradePrices(JsonNode paramJsonNode) {
        GradePrices configuredPrices = new GradePrices();
        configuredPrices.setGradePrices(new ArrayList<GradePrice>());

        configuredPrices.setPriceSetId(paramJsonNode.get("FcPriceSetId").asInt());

        ArrayList<String> priceGroupIds = new ArrayList<>();
        for (Iterator<JsonNode> it = paramJsonNode.findValues("FcPriceGroupId").get(0).elements(); it.hasNext(); ) {
            JsonNode n = it.next();
            priceGroupIds.add(n.asText());
        }
        configuredPrices.setPriceGroupId(priceGroupIds);
        Iterator<JsonNode> gradeIterator = ((JsonNode) paramJsonNode.findValues("FcGradeId").get(0)).elements();
        Iterator<JsonNode> priceIterator = ((JsonNode) paramJsonNode.findValues("FcPriceGroups").get(0)).get(0).elements();
        while (gradeIterator.hasNext() && priceIterator.hasNext()) {
            paramJsonNode = gradeIterator.next();
            JsonNode jsonNode = priceIterator.next();

            GradePrice gradePrice = new GradePrice();
            gradePrice.setId(paramJsonNode.asText());
            gradePrice.setLabel("FG_" + paramJsonNode.asText());
            gradePrice.setPrice(Float.valueOf(Float.parseFloat(jsonNode.asText()) / 10.0F));

            configuredPrices.getGradePrices().add(gradePrice);

            this.configuredGradePrices = configuredPrices;

            for (FuelPoint fuelPoint : this.configuredFuelPoints) {
                if (fuelPoint.getGradePrices() != null)
                    for (GradePrice gradePrice1 : fuelPoint.getGradePrices()) {
                        if (gradePrice1.getId().equals(paramJsonNode.asText()))
                            gradePrice1.setPrice(Float.valueOf(Float.parseFloat(jsonNode.asText()) / 10.0F));
                    }
            }
        }
    }
    @Override
    public <T> void AuthoriseFuellingPoint(String posId, T data) {
        JPLResponse r = (JPLResponse) data;
        AuthorizeFuellingPointRequest request = new AuthorizeFuellingPointRequest(r);
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public void CancelFuelPointAuthorisation(String posId, String fuelpointId) {
        CancelFuellingPointAuthorizeRequest request = new CancelFuellingPointAuthorizeRequest(posId, fuelpointId);
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public void CompleteFuelTransaction(String posId, String fuelpointId , String trnSeqNumber, long volume, long fueldispensedAmount){
        ClearSupTransactionRequest request = new ClearSupTransactionRequest(posId,fuelpointId,trnSeqNumber,String.valueOf(volume),String.valueOf(fueldispensedAmount));
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public void FetchFuelTransaction(String posId, int fuelpointId, String trnSeqNumber) {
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
        SupTransactionRequest request = new SupTransactionRequest(posId,String.valueOf(fuelpointId),trnSeqNumber,infoItemsList);
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public void GetFuelPriceData() {
        PriceSetRequest request = new PriceSetRequest("00H");
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public void Heartbeat() {
        String str = "\002" + this.json.toJson(new HeartbeatRequest()) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public void Logon(String posId, String applicationId, String clientVersion) {
        ArrayList<Integer> arrayList = new ArrayList(1);
        arrayList.add(0, Integer.valueOf(2));
        LogonRequest request = new LogonRequest("POS,RI,APPL_ID=" + applicationId + ",UNSO_TRBUFSTA_3,UNSO_INSTSTA_1,UNSO_FPSTA_3:MFDR=3", "0061", String.valueOf(posId), arrayList);
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, JPLResponse.class, this);
    }

    @Override
    public void PreparePrepaidTransaction(String posId, String fuelpointId, String gradeId,String prepaidAmount) {
        PreparePrepaidTransactionRequest request = new PreparePrepaidTransactionRequest(posId,fuelpointId,gradeId, prepaidAmount);
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public ArrayList<FuelPoint> getConfiguredFuelPoints() {
        return this.configuredFuelPoints;
    }

    @Override
    public GradePrices getConfiguredGradePrices() {
        return this.configuredGradePrices;
    }

    @Override
    public void ChangeFuelPrices(String priceSetId, ArrayList<String> priceGroupIds, ArrayList<String> fuelGradeIds, ArrayList<String> priceGroups, String priceActivationDateTime) {
        com.smartfuel.models.forecourt.PSS5000.ChangePriceSetRequest request = new ChangePriceSetRequest(priceSetId, priceGroupIds, fuelGradeIds, priceGroups, priceActivationDateTime);
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    public void onResponse(JPLResponse response) throws InterruptedException {
  /*Log.i("TCPMessenger: Response Name", paramJPLResponse.name);
        Log.i("TCPMessenger: Response SubCode", paramJPLResponse.subCode);
        Log.i("TCPMessenger: Response Direction", String.valueOf(paramJPLResponse.mDirection));
        Log.i("TCPMessenger: Response Source", String.valueOf(paramJPLResponse.mSource));
        Log.i("TCPMessenger: Response Solicited", String.valueOf(paramJPLResponse.solicited));*/

        String str = response.name;
        String responseName = response.name;
        switch (responseName) {
            case "FpSupTransBufStatus_resp":
                Log.i("ForecourtControllerService", response.name);
                if (response.subCode.equals("03H") && response.data.get("TransInSupBuffer").elements().hasNext()) {
                    this.callbackHandler.FuelTransactionComplete(response);
                }
                break;
            case "FpSupTrans_resp":
                Log.i("ForecourtControllerService", response.name);
                this.callbackHandler.ClearFuelTransactionBuffer(response);
                break;
            case "FcInstallStatus_resp"://"FcSwInstallStatus_resp":
                //Thread.sleep(1500);
                //this.callbackHandler.SetupComplete();
                break;

            case "FcPriceSet_resp":
                Log.i("ForecourtControllerService", response.name);
                try {
                    setupGradePrices(response.data);
                    this.callbackHandler.ForecourtControllerReady();
                } catch (Exception exception) {
                    this.callbackHandler.Error(exception);
                }
                break;
            case "MultiMessage_resp":
                Log.i("ForecourtControllerService", response.name);
                //readConfiguration(response);
                break;
            case "prepare_PrepaidTrans_resp":
                Log.i("ForecourtControllerService", response.name);
                this.callbackHandler.FuelPointPrePaidSetupComplete(response.data.get("FpId").asText());
                break;
            case "RejectMessage_resp":
                Exception exception = new Exception(response.data.get("RejectInfoText").asText());
                Log.e("PSS5000Service", "Controller Rejected Message", exception);
                this.callbackHandler.Error(exception);
                break;
            case "FpStatus_resp":
                Log.i("ForecourtControllerService", response.name);
                if (response.subCode.equals("03H")) {
                    readConfiguration(response);
                    this.callbackHandler.FuellingStatusUpdate(response);
                }
                break;
            case "authorize_Fp_resp":
                Log.i("ForecourtControllerService", response.name);
                this.callbackHandler.FuelPointAuthorized(response.data.get("FpId").asText());
                break;
            case "change_FcPriceSet_resp": // need a method which will send a price status request to the controller
                GetFuelPriceData();
                break;
            case "FcPriceSetStatus_resp":
                Thread.sleep(1500);
                this.callbackHandler.SetupComplete();
                break;
            case "TankControlStatus_resp":
            case "FcLogon_resp":
            case "jpl":
            case "heartbeat":
            case "FcOperationModeStatus_resp":
            case "FcStatus_resp":
                Log.i("ForecourtControllerService", "No Action performed");
                break;
            default:
                Log.i("ForecourtControllerService", response.name);
                break;
        }

        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, JPLResponse.class, this);
    }

    @Override
    public void onError(Throwable paramThrowable) {
        this.callbackHandler.Error(paramThrowable);
    }

    @Override
    public <T> ForecourtControllerTransaction getTransactionData(T response){
        JPLResponse r = (JPLResponse)response;

        ForecourtControllerTransaction pSS5000Transaction = new ForecourtControllerTransaction();
        pSS5000Transaction.setTime(Instant.now().toEpochMilli());
        if (r.data.get("FpId") != null)
            pSS5000Transaction.setFpId(r.data.get("FpId").asInt());
        if (r.data.get("FpLockId") != null)
            pSS5000Transaction.setFpLockId(r.data.get("FpLockId").asInt());
        if (r.data.get("FcGradeId") != null)
            pSS5000Transaction.setFcGradeId(r.data.get("FcGradeId").asText());
        JsonNode jsonNode = r.data.get("FpMainState");
        if (jsonNode != null)
            pSS5000Transaction.setFpMainState(r.data.get("FpMainState").get("value").asText());
        if (r.data.get("FpSupplStatusPars") != null) {
            if (r.data.get("FpSupplStatusPars").get("FpSubStates2") != null)
                pSS5000Transaction.setFpSubState2(r.data.get("FpSupplStatusPars").get("FpSubStates2").get("value").asText());
            if (r.data.get("FpSupplStatusPars").get("FpSubStates4") != null)
                pSS5000Transaction.setFpSubState4(r.data.get("FpSupplStatusPars").get("FpSubStates4").get("value").asText());
            if (r.data.get("FpSupplStatusPars").get("FuellingDataMon_e") != null)
                pSS5000Transaction.setFuellingDataMonE(r.data.get("FpSupplStatusPars").get("FuellingDataMon_e").asLong());
            if (r.data.get("FpSupplStatusPars").get("FuellingDataVol_e") != null)
                pSS5000Transaction.setFuellingDataVolE(r.data.get("FpSupplStatusPars").get("FuellingDataVol_e").asLong());
        }
        return  pSS5000Transaction;
    }
}
