package com.smartfuel.forecourtcontroller;

import android.util.Log;

import com.smartfuel.models.forecourt.GradePrice;
import com.smartfuel.models.forecourt.postec.request.AuthoriseDispenserRequest;
import com.smartfuel.models.forecourt.postec.request.DispenserInfoRequest;
import com.smartfuel.models.forecourt.postec.request.GradePriceRequest;
import com.smartfuel.models.forecourt.postec.request.GradePriceSetRequest;
import com.smartfuel.models.forecourt.postec.request.HoseGradeTankAssocRequest;
import com.smartfuel.models.forecourt.postec.request.LogonRequest;
import com.smartfuel.models.forecourt.FuelPoint;
import com.smartfuel.models.forecourt.GradePrices;
import com.smartfuel.models.forecourt.postec.request.SetOperatingScheduleRequest;
import com.smartfuel.models.forecourt.postec.request.StationConfigRequest;
import com.smartfuel.models.forecourt.postec.response.DispenserInfoResponse;
import com.smartfuel.models.forecourt.postec.response.DispenserStatusUpdate;
import com.smartfuel.models.forecourt.postec.response.GradePriceResponse;
import com.smartfuel.models.forecourt.postec.response.HoseGradeTankAssocResponse;
import com.smartfuel.models.forecourt.postec.response.LogonResponse;
import com.smartfuel.models.forecourt.postec.response.PCCResponse;
import com.smartfuel.models.forecourt.postec.response.StationConfigResponse;
import com.smartfuel.models.sqlite.ForecourtControllerTransaction;
import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.network.Constant;
import com.smartfuel.network.SocketConfig;
import com.smartfuel.network.TCPMessenger;
import com.smartfuel.network.UDPMessenger;

import java.time.Instant;
import java.util.ArrayList;

public class POSTECService extends ForecourtController implements IForecourtControllerService, TCPMessenger.Callback<String>, UDPMessenger.Callback<String> {
    private String forecourtControllerIP;
    private final PSS5000Service.Callback callbackHandler;
    private final SocketConfig socketConfig;
    private GradePrices configuredGradePrices;
    private int gradeCount;
    private int dispenserCount;
    private ArrayList<FuelPoint> configuredFuelPoints;
    private Thread udpNetwork;


    <T> POSTECService(String ipAddress, int port, PSS5000Service.Callback<T> callbackHandler) {
        this.forecourtControllerIP = ipAddress;
        this.callbackHandler = callbackHandler;
        socketConfig = new SocketConfig(port, Constant.DEFAULT_TIME_OUT);

    }

    public void onUDPResponse(String response) throws InterruptedException {
        Log.i("POSTEC Response", response);
        PCCResponse pccResponse = new PCCResponse(response);
        String responseType = pccResponse.getUdpResponseType();
        if (responseType.length() >= 22 && responseType.substring(responseType.length() - 23, responseType.length()).equals("Dispenser_status_update")) {
            responseType = "Dispenser_status_update";
        }
        switch (responseType) {
            case "Dispenser_status_update":
                this.callbackHandler.FuellingStatusUpdate(response);
                break;
            default:
                Log.i("UDP Message", responseType);
                break;

        }
    }

    public void onResponse(String response) throws InterruptedException {
        Log.i("POSTEC Response", response);
        PCCResponse pccResponse = new PCCResponse(response);

        switch (pccResponse.getTcpResponseType()) {
            case "Login_Client_Node":
                //validate that the login was successfully completed - LogonResponse will throw a Runtime Exception if the status response is not 2000
                //01 001 9970 09 2000 SB12.30 S6.36 17/03/16 Globalÿÿ H4.7 Ser#000012A067F5 0 Login_Client_Node
                try {
                    readUDPMessages(this);
                    LogonResponse logonResponse = new LogonResponse(response);
                    readConfiguration();
                    Log.i("POSTEC", "Logon Complete");
                } catch (RuntimeException re) {
                    Log.e("POSTEC controller login failed", re.getMessage());
                }
                break;
            case "Req_Station_Config":
                StationConfigResponse stationConfigResponse = new StationConfigResponse(response);
                // setup the number of dispensers and grades
                setupFuelPoints(stationConfigResponse);
                Log.i("Station Config - Dispenser Count:", String.valueOf(stationConfigResponse.getDispenserCount()));
                Log.i("Station Config - Grade Count:", String.valueOf(stationConfigResponse.getGradeCount()));
                // setup the site grades, names and prices
                //this.gradeCount = stationConfigResponse.getGradeCount()-1; // the grade count will be used to call and populate the grade price configuration.
                // for each grade - send a message to get the grade prices
                //this.callbackHandler.SetupComplete();
                break;
            case "Set_Operating_Schedule":
                //readConfiguration();
                break;
            case "Client_Login_Update":
                //TODO: Inspect this message and determine if node 01 is still alive
                //192.168.001.020 99 080 9973 07 3000 04 01 04 05 06 Client_Login_Update

                break;
            case "Req_Grade_Prices":
                //01 002 1422 02 2000 01 0 0 Req_Grade_Prices
                setupGradePrices(new GradePriceResponse(response));


                //this.callbackHandler.SetupComplete();
                break;
            case "Req_Dispenser_Info":
                DispenserInfoResponse dispResponse = new DispenserInfoResponse(response);
                /*
                For each hose at this dispenser get the send the message to get the grade details
                 */
                for(int x=1;x<=dispResponse.getHoseCount();x++)
                {
                    HoseGradeTankAssocRequest hgtaReq = new HoseGradeTankAssocRequest(dispResponse.getNodeNumber() ,dispResponse.getDispenserNumber(),x);
                    TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, hgtaReq.toString()), String.class, this);
                    TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);
                }

                break;
            case "Req_Hose_Grade_Tank_Ass":
                HoseGradeTankAssocResponse hgtaResponse = new HoseGradeTankAssocResponse(response);
                // using this response locate the associated dispenser in the configured fuel points and assign the grade details
                hgtaResponse.getDispenserNumber();
                FuelPoint currentFP = this.configuredFuelPoints.stream().filter(fuelPoint -> hgtaResponse.getDispenserNumber().equals(fuelPoint.getId())).findFirst().orElse(null);
                GradePrice currentGradePrice = this.configuredGradePrices.getGradePrices().stream().filter(gradePrice -> hgtaResponse.getGradeNumber().equals(gradePrice.getId())).findFirst().orElse(null);

                //Ensure only unique grades are add to a fuel point
                GradePrice currentFPGrade = currentFP.getGradePrices().stream().filter(gradePrice -> currentGradePrice.getId().equals(gradePrice.getId())).findFirst().orElse(null);
                if(currentFPGrade == null) {
                    currentFP.getGradePrices().add(currentGradePrice);
                }
                if (this.configuredGradePrices.getGradePrices().size() == this.gradeCount) {
                    this.callbackHandler.SetupComplete();
                    this.callbackHandler.ForecourtControllerReady();
                }

                break;
            default:
                Log.i("RESPONSE", pccResponse.getTcpResponseType());
                break;
        }

        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);
        Thread.sleep(1500);


        //this.callbackHandler.SetupComplete();
    }

    private void setupOperatingSchedule(int nodeNumber, int scheduleId) {
        SetOperatingScheduleRequest request;

        request = new SetOperatingScheduleRequest(nodeNumber, scheduleId);
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, request.toString()), String.class, this);
        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);

    }

    private void readUDPMessages(UDPMessenger.Callback<String> callback) {
        UDPMessenger messenger = UDPMessenger.getDefaultInstance();
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                while (true) {
                    messenger.readCommand(String.valueOf(socketConfig.port), String.class, callback);
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        };

        udpNetwork = new Thread(runnable);
        udpNetwork.start();

    }

    private void readConfiguration() throws InterruptedException {
        // send messages to get:
        // - Controller site configuration
        // The event handler will manage the setup and further events

        StationConfigRequest stationConfigRequest;
        stationConfigRequest = new StationConfigRequest(7);

        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, stationConfigRequest.toString()), String.class, this);
        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);

    }

    private void setupFuelPoints(StationConfigResponse response) {
/*
Use the StationConfigResponse to get the total dispenser count and total grade count.
Will need to maintain the total counts - to track completion progress.
For Each Dispenser - call the DispenserInfoRequest
For Each Grade - call the GradePriceRequest
Use a loop in this method to track setup completion
 */
        this.dispenserCount = response.getDispenserCount();
        this.gradeCount = response.getGradeCount()-1;
        this.configuredFuelPoints = new ArrayList<>();

        this.configuredGradePrices = new GradePrices();
        this.configuredGradePrices.setGradePrices(new ArrayList<GradePrice>());
        this.configuredGradePrices.setPriceSetId(1);

        for (int x = 1; x <= this.gradeCount; x++) {
            GradePriceRequest request = new GradePriceRequest(response.getNodeNumber(),x);
            TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, request.toString()), String.class, this);
            TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);
        }
        for (int y = 1; y <= this.dispenserCount; y++) {
            FuelPoint fuelPoint = new FuelPoint();
            fuelPoint.setId(String.format("%02d",y));
            fuelPoint.setState("02H");
            fuelPoint.setGradePrices(new ArrayList<GradePrice>());
            this.configuredFuelPoints.add(fuelPoint);
            DispenserInfoRequest request = new DispenserInfoRequest(response.getNodeNumber(), y);
            TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, request.toString()), String.class, this);
            TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);
        }
    }

    private void setupGradePrices(GradePriceResponse gradePriceResponse) {
        //TODO: Remove mock implementation for grades and prices
        //GradePrices configuredPrices = new GradePrices();
        //configuredPrices.setGradePrices(new ArrayList<GradePrice>());
        //configuredPrices.setPriceSetId(1);

        GradePrice gradePrice = new GradePrice();
        gradePrice.setId(String.format("%02d",gradePriceResponse.getGradeNumber()));
        gradePrice.setLabel("FG_" + String.format("%02d",gradePriceResponse.getGradeNumber()));
        gradePrice.setPrice(Float.valueOf(Float.parseFloat(String.valueOf(gradePriceResponse.getSchedule1Price() / 10.0F))));



        //configuredPrices.getGradePrices().add(gradePrice);
        this.configuredGradePrices.getGradePrices().add(gradePrice);
        //this.configuredGradePrices = configuredPrices;
    }

    @Override
    public void onError(Throwable throwable) {

    }

    @Override
    public <T> void AuthoriseFuellingPoint(String posId, T data) {
        Log.i("Auth Fuelling Point", data.getClass().getName());
    }

    @Override
    public void CancelFuelPointAuthorisation(String posId, String fuelpointId) {

    }


    @Override
    public void CompleteFuelTransaction(String posId, String fuelpointId, String trnSeqNumber, long volume, long fueldispensedAmount) {

    }

    @Override
    public void FetchFuelTransaction(String posId, int fuelpointId, String trnSeqNumber) {

    }

    @Override
    public void GetFuelPriceData() {

    }

    @Override
    public void Heartbeat() {
        String str = "Client Keepalive Msg" + "\r\n";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), String.class, this);
    }

    @Override
    public void Logon(String posId, String ApplicationId, String clientVersion) throws InterruptedException {

        LogonRequest request = new LogonRequest(Integer.parseInt(posId), ApplicationId, clientVersion);
        String str = request.toString();

        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), String.class, this);
        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);

    }


    @Override
    public void PreparePrepaidTransaction(String posId, String fuelpointId, String gradeId, String prepaidAmount) {
        AuthoriseDispenserRequest request = new AuthoriseDispenserRequest(7, Integer.parseInt(fuelpointId), Long.parseLong(prepaidAmount));
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, request.toString()), String.class, this);
        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);
    }
    //new Random(System.currentTimeMillis()).nextInt(999)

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

    }

    @Override
    public <T> ForecourtControllerTransaction getTransactionData(T response) {
        DispenserStatusUpdate dispenserStatusUpdate = new DispenserStatusUpdate((String) response);

        ForecourtControllerTransaction forecourtControllerTransaction = new ForecourtControllerTransaction();
        forecourtControllerTransaction.setTime(Instant.now().toEpochMilli());
        forecourtControllerTransaction.setFpId(dispenserStatusUpdate.getDispenserNumber());
        forecourtControllerTransaction.setFpLockId(dispenserStatusUpdate.getNodeNumber());
        forecourtControllerTransaction.setFcGradeId(String.valueOf(dispenserStatusUpdate.getGradeId()));
        forecourtControllerTransaction.setFuellingDataMonE(dispenserStatusUpdate.getAmount());
        return forecourtControllerTransaction;
    }


}
