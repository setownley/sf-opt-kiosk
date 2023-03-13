package com.smartfuel.forecourtcontroller;

import com.smartfuel.models.forecourt.PSS5000.ChangePriceSetRequest;
import com.smartfuel.models.forecourt.smartfuel.JPLResponse;

import java.util.ArrayList;

public interface IForecourtControllerService<T> {
    //public <T> void AuthoriseFuellingPoint(T data);

    void CancelFuelPointAuthorisation(String posId, String fuelpointId);

   // void CompleteFuelTransaction(String posId, String fuelpointId , String trnSeqNumber, long volume, long fueldispensedAmount);

    //void FetchFuelTransaction(String posId, String fuelpointId, String trnSeqNumber);

    void GetFuelPriceData();

    void Heartbeat();

    void Logon(String posId, String applicationId, String nodeNumber, String requestNumber, String clientVersion);

    void PreparePrepaidTransaction(String posId, String fuelpointId, String gradeId, String prepaidAmount);

    //void ChangeFuelPrices(String priceSetId, ArrayList<String> priceGroupIds, ArrayList<String> fuelGradeIds, ArrayList<String> priceGroups, String priceActivationDateTime);

   // void onResponse(JPLResponse response) throws InterruptedException;
    //void onResponse(String response) throws InterruptedException;

}
