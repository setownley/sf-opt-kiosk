package com.visionpay.external.PSS5000.Message;


import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FCPriceSetRequest {
    private final String name;
    private final String subCode;
    private final FCPriceSetRequest.FCPriceSetRequestData data;

    public FCPriceSetRequest(String PriceSetType){
        this.name = "FcPriceSet_req";
        this.subCode = "00H";
        this.data = new FCPriceSetRequestData(PriceSetType);
    }
    public FCPriceSetRequest(){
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
