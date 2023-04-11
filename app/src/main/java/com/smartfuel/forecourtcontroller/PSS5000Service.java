package com.smartfuel.forecourtcontroller;

import android.util.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.smartfuel.models.forecourt.FuelTransaction;
import com.smartfuel.models.forecourt.PSS5000.AuthorizeFuellingPointRequest;
import com.smartfuel.models.forecourt.PSS5000.CancelFuellingPointAuthorizeRequest;
import com.smartfuel.models.forecourt.PSS5000.ChangePriceSetRequest;
import com.smartfuel.models.forecourt.PSS5000.ClearSupTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.HeartbeatRequest;
import com.smartfuel.models.forecourt.PSS5000.JPLResponse;
import com.smartfuel.models.forecourt.PSS5000.LogonRequest;
import com.smartfuel.models.forecourt.PSS5000.PreparePrepaidTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.PriceSetRequest;
import com.smartfuel.models.forecourt.PSS5000.SupTransactionRequest;
import com.smartfuel.models.forecourt.FuelPoint;
import com.smartfuel.models.forecourt.GradePrice;
import com.smartfuel.models.forecourt.GradePrices;
import com.smartfuel.models.sqlite.ForecourtControllerTransaction;
import com.smartfuel.network.Constant;
import com.smartfuel.network.SocketConfig;
import com.smartfuel.network.TCPMessenger;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;

public class PSS5000Service extends ForecourtController implements IForecourtControllerService, TCPMessenger.Callback<JPLResponse> {
    private final Callback callbackHandler;

    private ArrayList<FuelPoint> configuredFuelPoints;

    private GradePrices configuredGradePrices;

    private final String forecourtControllerIP;

    private Gson json;
    private final SocketConfig socketConfig;

    <T> PSS5000Service(String paramString, int port, Callback<T> paramCallback) {
        this.forecourtControllerIP = paramString;
        this.json = (new GsonBuilder()).create();
        this.callbackHandler = paramCallback;
        socketConfig = new SocketConfig(port, Constant.DEFAULT_TIME_OUT);
    }

    private void readConfiguration(JPLResponse paramJPLResponse) {
        Iterator<JsonNode> iterator;
        JsonNode jsonNode = paramJPLResponse.data.findValue("messages");
        String responseName = jsonNode.get(0).get("name").asText();
        switch (responseName) {
            default:
                break;
            case "FpSupTransBufStatus_resp":
                break;
            case "FpStatus_resp":
                Log.i("MultiMsg Response Type", jsonNode.asText());
                iterator = paramJPLResponse.data.findValue("messages").elements();
                if (iterator != null)
                    setupFuelPoints(iterator);
                GetFuelPriceData();
                break;
        }
        Log.i("MultiMsgResponse", paramJPLResponse.toString());
    }

    private void setupFuelPoints(Iterator<JsonNode> paramIterator) {
        this.configuredFuelPoints = new ArrayList<>();
        while (paramIterator.hasNext()) {
            JsonNode jsonNode1 = paramIterator.next();
            FuelPoint fuelPoint = new FuelPoint();
            fuelPoint.setId(jsonNode1.get("data").get("FpId").asText());
            fuelPoint.setState(jsonNode1.get("data").get("FpMainState").get("value").asText());
            JsonNode jsonNode2 = jsonNode1.get("data").get("FpSupplStatusPars").get("FpAvailableGrades");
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
        }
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
    public <T> void AuthoriseFuellingPoint(String posId, T response) {
        JPLResponse data = (JPLResponse) response;

        AuthorizeFuellingPointRequest request = new AuthorizeFuellingPointRequest(posId,data.data.get("FpId").asText());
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
    public void CompleteFuelTransaction(String posId, String fuelpointId, String trnSeqNumber, long volume, long fueldispensedAmount) {
        ClearSupTransactionRequest request = new ClearSupTransactionRequest(posId, fuelpointId, trnSeqNumber, String.valueOf(volume), String.valueOf(fueldispensedAmount));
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
        SupTransactionRequest request = new SupTransactionRequest(posId, String.valueOf(fuelpointId), trnSeqNumber, infoItemsList);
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
        try {
            TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
        } catch (Exception e) {
            throw e;
        }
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
    public void PreparePrepaidTransaction(String posId, String fuelpointId, String gradeId, String prepaidAmount) {
        PreparePrepaidTransactionRequest request = new PreparePrepaidTransactionRequest(posId, fuelpointId, gradeId, prepaidAmount);
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public void ChangeFuelPrices(String priceSetId, ArrayList<String> priceGroupIds, ArrayList<String> fuelGradeIds, ArrayList<String> priceGroups, String priceActivationDateTime) {
        ChangePriceSetRequest request = new ChangePriceSetRequest(priceSetId, priceGroupIds, fuelGradeIds, priceGroups, priceActivationDateTime);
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
    public void onError(Throwable paramThrowable) {
        this.callbackHandler.Error(paramThrowable);
    }
@Override
public String parseResponse(String response, String lookupfield) throws IOException {
    ObjectMapper objectMapper = new ObjectMapper();
    JPLResponse jplResponse =objectMapper.getFactory().createParser(response).readValueAs(JPLResponse.class);
    String output = null;
    switch (lookupfield){
        case "FpId":
        case "TransSeqNo":
            output = jplResponse.data.get(lookupfield).asText();
            break;
        case "volume":
            output = String.valueOf(jplResponse.data.get("TransPars").get("Vol_e").asLong());
            break;
        case "money":
            output = String.valueOf(jplResponse.data.get("TransPars").get("Money_e").asLong());
            break;
        case "gradeId":
            output = jplResponse.data.get("TransPars").get("FcGradeId").asText();
            break;
        case "price":
            output = String.valueOf(jplResponse.data.get("TransPars").get("Price_e").asLong());
            break;
    }
    return output;
}

    public void onResponse(JPLResponse paramJPLResponse) throws InterruptedException {
        /*Log.i("TCPMessenger: Response Name", paramJPLResponse.name);
        Log.i("TCPMessenger: Response SubCode", paramJPLResponse.subCode);
        Log.i("TCPMessenger: Response Direction", String.valueOf(paramJPLResponse.mDirection));
        Log.i("TCPMessenger: Response Source", String.valueOf(paramJPLResponse.mSource));
        Log.i("TCPMessenger: Response Solicited", String.valueOf(paramJPLResponse.solicited));*/

        String str = paramJPLResponse.name;
        String responseName = paramJPLResponse.name;
        switch (responseName) {
            case "FpSupTransBufStatus_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                if (paramJPLResponse.subCode.equals("03H") && paramJPLResponse.data.get("TransInSupBuffer").elements().hasNext()) {
                    this.callbackHandler.FuelTransactionComplete(paramJPLResponse);
                }
                break;
            case "FpSupTrans_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                this.callbackHandler.ClearFuelTransactionBuffer(paramJPLResponse);
                break;
            case "FcSwInstallStatus_resp":
                Thread.sleep(1500);
                this.callbackHandler.SetupComplete();
                break;

            case "FcPriceSet_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                try {
                    setupGradePrices(paramJPLResponse.data);
                    this.callbackHandler.ForecourtControllerReady();
                } catch (Exception exception) {
                    this.callbackHandler.Error(exception);
                }
                break;
            case "MultiMessage_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                readConfiguration(paramJPLResponse);
                break;
            case "prepare_PrepaidTrans_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                this.callbackHandler.FuelPointPrePaidSetupComplete(paramJPLResponse);
                break;
            case "RejectMessage_resp":
                Exception exception = new Exception(paramJPLResponse.data.get("RejectInfoText").asText());
                Log.e("PSS5000Service", "Controller Rejected Message", exception);
                this.callbackHandler.Error(exception);
                break;
            case "FpStatus_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                if (paramJPLResponse.subCode.equals("03H")) {
                    this.callbackHandler.FuellingStatusUpdate(paramJPLResponse);
                }
                break;
            case "authorize_Fp_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                this.callbackHandler.FuelPointAuthorized(paramJPLResponse.data.get("FpId").asText());
                break;
            case "change_FcPriceSet_resp": // need a method which will send a price status request to the controller
                GetFuelPriceData();
                break;
            case "FcPriceSetStatus_resp":
            case "TankControlStatus_resp":
            case "FcLogon_resp":
            case "jpl":
            case "heartbeat":
            case "FcOperationModeStatus_resp":
            case "FcStatus_resp":
                Log.i("ForecourtControllerService", "No Action performed");
                break;
            default:
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                break;
        }

        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, JPLResponse.class, this);
    }
@Override
public <T> ForecourtControllerTransaction getTransactionData(T response){
JPLResponse r = (JPLResponse)response;

    ForecourtControllerTransaction forecourtControllerTransaction = new ForecourtControllerTransaction();
    forecourtControllerTransaction.setTime(Instant.now().toEpochMilli());
    if (r.data.get("FpId") != null)
        forecourtControllerTransaction.setFpId(r.data.get("FpId").asInt());
    if (r.data.get("FpLockId") != null)
        forecourtControllerTransaction.setFpLockId(r.data.get("FpLockId").asInt());
    if (r.data.get("FcGradeId") != null)
        forecourtControllerTransaction.setFcGradeId(r.data.get("FcGradeId").asText());
    JsonNode jsonNode = r.data.get("FpMainState");
    if (jsonNode != null)
        forecourtControllerTransaction.setFpMainState(r.data.get("FpMainState").get("value").asText());
    if (r.data.get("FpSupplStatusPars") != null) {
        if (r.data.get("FpSupplStatusPars").get("FpSubStates2") != null)
            forecourtControllerTransaction.setFpSubState2(r.data.get("FpSupplStatusPars").get("FpSubStates2").get("value").asText());
        if (r.data.get("FpSupplStatusPars").get("FpSubStates4") != null)
            forecourtControllerTransaction.setFpSubState4(r.data.get("FpSupplStatusPars").get("FpSubStates4").get("value").asText());
        if (r.data.get("FpSupplStatusPars").get("FuellingDataMon_e") != null)
            forecourtControllerTransaction.setFuellingDataMonE(r.data.get("FpSupplStatusPars").get("FuellingDataMon_e").asLong());
        if (r.data.get("FpSupplStatusPars").get("FuellingDataVol_e") != null)
            forecourtControllerTransaction.setFuellingDataVolE(r.data.get("FpSupplStatusPars").get("FuellingDataVol_e").asLong());
    }
    return  forecourtControllerTransaction;
}

    public void setConfiguredFuelPoints(ArrayList<FuelPoint> paramArrayList) {
        this.configuredFuelPoints = paramArrayList;
    }

    public void setConfiguredGradePrices(ArrayList<GradePrice> paramArrayList) {
        this.configuredGradePrices.setGradePrices(paramArrayList);
    }

    @Override
    public <T> FuelTransaction getFuelTransactionDetails(T response) {

        JPLResponse r = (JPLResponse) response;

        FuelTransaction ft = null;

        if (r.subCode.equals("03H")) {
            ft = new FuelTransaction();
            ft.setFuelPointId(r.data.get("FpId").asInt());
            ft.setFuelGradeId(r.data.get("TransInSupBuffer").get(0).get("FcGradeId").asText());
            ft.setSeqNumber(r.data.get("TransInSupBuffer").get(0).get("TransSeqNo").asText());
            ft.setInfoMask(r.data.get("TransInSupBuffer").get(0).get("TransInfoMask").get("value").asText());
            ft.setMoneyDue(r.data.get("TransInSupBuffer").get(0).get("MoneyDue_e").asLong());
            ft.setVolume(r.data.get("TransInSupBuffer").get(0).get("Vol_e").asLong());
        } else if (r.subCode.equals("00H"))
        {
            ft = new FuelTransaction();
            ft.setFuelPointId(r.data.get("FpId").asInt());
            ft.setSeqNumber(r.data.get("TransSeqNo").asText());
            ft.setFuelGradeId(r.data.get("TransPars").get("FcGradeId").asText());
            ft.setMoneyDue(r.data.get("TransPars").get("Money_e").asLong());
            ft.setVolume(r.data.get("TransPars").get("Vol_e").asLong());
            ft.setPrice(r.data.get("TransPars").get("Price_e").asLong());
        }
        return ft;
    }


}
