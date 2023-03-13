package com.smartfuel.forecourtcontroller;

import android.util.Log;

import com.smartfuel.models.forecourt.postec.GradePriceRequest;
import com.smartfuel.models.forecourt.postec.LogonRequest;
import com.smartfuel.models.forecourt.FuelPoint;
import com.smartfuel.models.forecourt.GradePrices;
import com.smartfuel.network.Constant;
import com.smartfuel.network.SocketConfig;
import com.smartfuel.network.TCPMessenger;

import java.util.ArrayList;

public class POSTECService extends ForecourtController  implements IForecourtControllerService, TCPMessenger.Callback<String>{
    private String forecourtControllerIP;
    private final PSS5000Service.Callback callbackHandler;
    private final SocketConfig socketConfig;

    <T> POSTECService(String ipAddress, int port, PSS5000Service.Callback<T> callbackHandler) {
        this.forecourtControllerIP = ipAddress;
            this.callbackHandler = callbackHandler;
         socketConfig = new SocketConfig(port, Constant.DEFAULT_TIME_OUT);
    }

    public void onResponse(String response) throws InterruptedException {
        Log.i("POSTEC Response",response);
        String[] msgResponse = response.split(" ");
        int msgSize = msgResponse.length-1;
        String responseType = msgResponse[msgSize].substring(0,msgResponse[msgSize].length()-2);
        switch (responseType){
            case"Login_Client_Node":
                //validate that the login was sucessful
                if(msgResponse[4].equals("2000")){
                    Log.i("POSTEC Controller Response","Login Successfull");
                    // send message to get the available grade, prices and fuel points (dispensers)
                    readConfiguration();
                }
                break;
        }
        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);
        Thread.sleep(1500);
        //this.callbackHandler.SetupComplete();
    }

    private void readConfiguration() {
        // send messages to get:
        // - Grades
        // looks like the POSTEC controller needs seperate messages for each grade
        GradePriceRequest request = new GradePriceRequest("01","002","01");
        String str = request.toString();

        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), String.class, this);
        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);
        // - Prices
        // - Dispensers
    }

    @Override
    public void onError(Throwable throwable) {

    }

    @Override
    public <T> void AuthoriseFuellingPoint(String posId,T data) {

    }

    @Override
    public void CancelFuelPointAuthorisation(String posId, String fuelpointId) {

    }


    @Override
    public void CompleteFuelTransaction(String posId, String fuelpointId , String trnSeqNumber, long volume, long fueldispensedAmount){

    }

    @Override
    public void FetchFuelTransaction(String posId, int fuelpointId, String trnSeqNumber) {

    }

    @Override
    public void GetFuelPriceData() {

    }

    @Override
    public void Heartbeat() {
        String str = "Client Keepalive Msg"+ "\r\n";
        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), String.class, this);
    }

    @Override
    public void Logon(String posId, String ApplicationId, String nodeNumber, String requestNumber, String clientVersion) {
        LogonRequest request = new LogonRequest(nodeNumber,requestNumber,ApplicationId,clientVersion);
        String str = request.toString();

        TCPMessenger.getInstance(socketConfig).sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), String.class, this);
        TCPMessenger.getInstance(socketConfig).readCommand(this.forecourtControllerIP, String.class, this);
    }


    @Override
    public void PreparePrepaidTransaction(String posId, String fuelpointId, String gradeId,String prepaidAmount) {

    }
@Override
    public ArrayList<FuelPoint> getConfiguredFuelPoints() {
        return null;
    }
    @Override
    public GradePrices getConfiguredGradePrices() {
        return null;
    }

    @Override
    public void ChangeFuelPrices(String priceSetId, ArrayList<String> priceGroupIds, ArrayList<String> fuelGradeIds, ArrayList<String> priceGroups, String priceActivationDateTime) {

    }


}
