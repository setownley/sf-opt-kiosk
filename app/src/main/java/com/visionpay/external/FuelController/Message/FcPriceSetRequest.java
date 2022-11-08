package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FcPriceSetRequest {
    private final String name;
    private final String subCode;
    private final FcPriceSetRequest.FCPriceSetRequestData data;

    public FcPriceSetRequest(String PriceSetType){
        this.name = "FcPriceSet_req";
        this.subCode = "00H";
        this.data = new FCPriceSetRequestData(PriceSetType);
    }
    public FcPriceSetRequest(){
        this.name = "FcPriceSet_req";
        this.subCode = "00H";
        this.data = new FCPriceSetRequestData("");
    }
    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }
    public class FCPriceSetRequestData{
        private final String PriceSetType;
        FCPriceSetRequestData(String PriceSetType)
        {
            this.PriceSetType = PriceSetType;
        }
    }
}
