package com.smartfuel.forecourtcontroller;

import com.google.gson.GsonBuilder;
import com.smartfuel.models.forecourt.FuelPoint;
import com.smartfuel.models.forecourt.FuelTransaction;
import com.smartfuel.models.forecourt.GradePrices;
import com.smartfuel.models.forecourt.PSS5000.JPLResponse;
import com.smartfuel.models.sqlite.ForecourtControllerTransaction;

import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;

public abstract class ForecourtController implements IForecourtControllerService {


    public static interface Callback<T> {
        <T>void ClearFuelTransactionBuffer(T response);

        <T> void FuellingStatusUpdate(T response) throws InterruptedException;

        <T> void FuelTransactionComplete(T response);

        void Error(Throwable exception);

        void FuelPointAuthorized(String fuelpointId) throws InterruptedException;

        <T> void FuelPointPrePaidSetupComplete(T data) throws InterruptedException;

        void SetupComplete() throws InterruptedException;

        void ForecourtControllerReady() throws InterruptedException;

        //<T> void FuelPriceUpdateComplete(String tempFuelPriceFile, String catalogId, String catalogType);

    }

    public <T>void AuthoriseFuellingPoint(String posId, T response){};

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }
    public ArrayList<FuelPoint> getConfiguredFuelPoints(){
        return null;
    }
    public GradePrices getConfiguredGradePrices() {
        return null;
    }
    public String parseResponse(String response, String lookupfield) throws IOException {
        return null;

    }
    public<T> ForecourtControllerTransaction getTransactionData(T response){
        return null;
    }
    //public <T> void CompleteFuelTransaction(T data){}

    //public void GetFuelPriceData(){}

    public <T> FuelTransaction getFuelTransactionDetails(T data){return  null;}

    //public abstract void CancelFuelPointAuthorisation(String posId, String fuelpointId);

    public abstract void CompleteFuelTransaction(String posId, String fuelpointId, String trnSeqNumber, long volume, long fueldispensedAmount);

    public void FetchFuelTransaction(String posId, int fuelpointId, String trnSeqNumber) {}
    //public void Heartbeat(){};
    public void ChangeFuelPrices(String priceSetId, ArrayList<String> priceGroupIds, ArrayList<String> fuelGradeIds, ArrayList<String> priceGroups, String priceActivationDateTime) {}
    //public void Logon(String posId, String applicationId, String nodeNumber, String requestNumber, String clientVersion) {}
   // public void PreparePrepaidTransaction(String posId, String fuelpointId, String gradeId, String prepaidAmount){}
}
