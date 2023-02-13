package com.smartfuel.service;

import com.google.gson.GsonBuilder;
import com.smartfuel.models.forecourt.POSTEC.LogonRequest;
import com.smartfuel.models.forecourt.PSS5000.AuthorizeFuellingPointRequest;
import com.smartfuel.models.forecourt.PSS5000.CancelFuellingPointAuthorizeRequest;
import com.smartfuel.models.forecourt.PSS5000.ClearSupTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.HeartbeatRequest;
import com.smartfuel.models.forecourt.PSS5000.JPLResponse;
import com.smartfuel.models.forecourt.PSS5000.PreparePrepaidTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.PriceSetRequest;
import com.smartfuel.models.forecourt.PSS5000.SupTransactionRequest;
import com.smartfuel.network.TCPMessenger;

public class POSTECService implements IForecourtControllerService, TCPMessenger.Callback<JPLResponse>{
    private String forecourtControllerIP;
    private final PSS5000Service.Callback callbackHandler;

    <T> POSTECService(String ipAddress, OPTService OPTService, PSS5000Service.Callback<T> callbackHandler) {
        this.forecourtControllerIP = ipAddress;
            this.callbackHandler = callbackHandler;
    }
    @Override
    public void onResponse(JPLResponse response) throws InterruptedException {

    }

    @Override
    public void onError(Throwable throwable) {

    }

    @Override
    public void AuthorizeFuellingPoint(AuthorizeFuellingPointRequest paramAuthorizeFuellingPointRequest) {

    }

    @Override
    public void CancelFuellingPointAuthorize(CancelFuellingPointAuthorizeRequest paramCancelFuellingPointAuthorizeRequest) {

    }

    @Override
    public void CompleteFuelTransaction(ClearSupTransactionRequest paramClearSupTransactionRequest) {

    }

    @Override
    public void FetchFuelTransaction(SupTransactionRequest paramSupTransactionRequest) {

    }

    @Override
    public void GetFuelPriceData(PriceSetRequest paramPriceSetRequest) {

    }

    @Override
    public void Heartbeat(HeartbeatRequest paramHeartbeatRequest) {

    }

    @Override
    public void Logon(com.smartfuel.models.forecourt.PSS5000.LogonRequest paramLogonRequest) {

    }

    public void Logon(LogonRequest logonRequest) {
        String str = logonRequest.toString() + "\r\n";
        TCPMessenger.getDefaultInstance().sendCommand(new TCPMessenger.Request(this.forecourtControllerIP, str), JPLResponse.class, this);
    }

    @Override
    public void PreparePrepaidTransaction(PreparePrepaidTransactionRequest paramPreparePrepaidTransactionRequest) {

    }
}
