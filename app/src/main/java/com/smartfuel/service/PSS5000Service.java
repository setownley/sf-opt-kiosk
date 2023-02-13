package com.smartfuel.service;

import android.util.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
import com.smartfuel.models.forecourt.PSS5000.views.FuelPoint;
import com.smartfuel.models.forecourt.PSS5000.views.GradePrice;
import com.smartfuel.models.forecourt.PSS5000.views.GradePrices;
import com.smartfuel.network.TCPMessenger;
import com.smartfuel.repository.IConfigurationRepository;

import java.util.ArrayList;
import java.util.Iterator;

public class PSS5000Service implements IForecourtControllerService, TCPMessenger.Callback<JPLResponse> {
    private final Callback callbackHandler;

    private ArrayList<FuelPoint> configuredFuelPoints;

    private GradePrices configuredGradePrices;

    private String forecourtControllerIP;

    private Gson json;

    <T> PSS5000Service(String paramString, OPTService paramOPTService, Callback<T> paramCallback) {
        this.forecourtControllerIP = paramString;
        this.json = (new GsonBuilder()).create();
        this.callbackHandler = paramCallback;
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
                GetFuelPriceData(new PriceSetRequest("00H"));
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

    public void AuthorizeFuellingPoint(AuthorizeFuellingPointRequest paramAuthorizeFuellingPointRequest) {
        String str = "\002" + this.json.toJson(paramAuthorizeFuellingPointRequest) + "\003";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    public void CancelFuellingPointAuthorize(CancelFuellingPointAuthorizeRequest paramCancelFuellingPointAuthorizeRequest) {
        String str = "\002" + this.json.toJson(paramCancelFuellingPointAuthorizeRequest) + "\003";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    public void CompleteFuelTransaction(ClearSupTransactionRequest paramClearSupTransactionRequest) {
        String str = "\002" + this.json.toJson(paramClearSupTransactionRequest) + "\003";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    public void FetchFuelTransaction(SupTransactionRequest paramSupTransactionRequest) {
        String str = "\002" + this.json.toJson(paramSupTransactionRequest) + "\003";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    public void GetFuelPriceData(PriceSetRequest paramPriceSetRequest) {
        String str = "\002" + this.json.toJson(paramPriceSetRequest) + "\003";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    public void Heartbeat(HeartbeatRequest paramHeartbeatRequest) {
        String str = "\002" + this.json.toJson(paramHeartbeatRequest) + "\003";
        try {
            TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
        }
        catch (Exception e){
            throw e;
        }
    }

    public void Logon(LogonRequest paramLogonRequest) {
        String str = "\002" + this.json.toJson(paramLogonRequest) + "\003";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
        TCPMessenger.getDefaultInstance().readCommand(this.forecourtControllerIP, JPLResponse.class, this);
    }

    public void PreparePrepaidTransaction(PreparePrepaidTransactionRequest paramPreparePrepaidTransactionRequest) {
        String str = "\002" + this.json.toJson(paramPreparePrepaidTransactionRequest) + "\003";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    public void ChangeFuelPrices(ChangePriceSetRequest request)
    {
        String str = "\002" + this.json.toJson(request) + "\003";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    public ArrayList<FuelPoint> getConfiguredFuelPoints() {
        return this.configuredFuelPoints;
    }

    public GradePrices getConfiguredGradePrices() {
        return this.configuredGradePrices;
    }

    public void onError(Throwable paramThrowable) {
        this.callbackHandler.Error(paramThrowable);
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
                if(paramJPLResponse.subCode.equals("03H") && paramJPLResponse.data.get("TransInSupBuffer").elements().hasNext()) {
                    this.callbackHandler.FuelTransactionComplete(paramJPLResponse);
                }
                break;
            case "FpSupTrans_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                this.callbackHandler.ClearFuelTransactionBuffer(paramJPLResponse);
                break;
            case "FcSwInstallStatus_resp":
                Thread.sleep(1000);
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
                this.callbackHandler.FuelPointPrePaidSetupComplete(paramJPLResponse.data.get("FpId").asText());
                break;
            case "RejectMessage_resp":
                Exception exception = new Exception(paramJPLResponse.data.get("RejectInfoText").asText());
                Log.e("PSS5000Service", "Controller Rejected Message", exception);
                this.callbackHandler.Error(exception);
                break;
            case "FpStatus_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                if(paramJPLResponse.subCode.equals("03H")) {
                    this.callbackHandler.FuelStatusUpdate(paramJPLResponse);
                }
                break;
            case "authorize_Fp_resp":
                Log.i("ForecourtControllerService", paramJPLResponse.name);
                this.callbackHandler.FuelPointAuthorized(paramJPLResponse.data.get("FpId").asText());
                break;
            case "change_FcPriceSet_resp": // need a method which will send a price status request to the controller
                GetFuelPriceData(new PriceSetRequest());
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

        TCPMessenger.getDefaultInstance().readCommand(this.forecourtControllerIP, JPLResponse.class, this);
    }

    public void setConfiguredFuelPoints(ArrayList<FuelPoint> paramArrayList) {
        this.configuredFuelPoints = paramArrayList;
    }

    public void setConfiguredGradePrices(ArrayList<GradePrice> paramArrayList) {
        this.configuredGradePrices.setGradePrices(paramArrayList);
    }

    public static interface Callback<T> {
        void ClearFuelTransactionBuffer(JPLResponse param1JPLResponse);

        void FuelStatusUpdate(JPLResponse param1JPLResponse) throws InterruptedException;

        void FuelTransactionComplete(JPLResponse param1JPLResponse);

        void Error(Throwable param1Throwable);

        void FuelPointAuthorized(String param1String) throws InterruptedException;

        void FuelPointPrePaidSetupComplete(String param1String);

        void SetupComplete() throws InterruptedException;
        void ForecourtControllerReady() throws InterruptedException;
        void FuelPriceUpdateComplete(String tempFuelPriceFile, String catalogId, String catalogType);
    }
}
