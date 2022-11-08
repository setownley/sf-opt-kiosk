package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

import java.util.Vector;

public class FcInfoRequest {
    private final String name;
    private final String subCode;
    private final FcInfoRequest.FcInfoRequestData data;

    public FcInfoRequest(String FpId, Vector<String> FpInfoItems){
        this.name = "FpInfo_req";
        this.subCode = "00H";
        this.data = new FcInfoRequestData(FpId, FpInfoItems);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }
    public class FcInfoRequestData{
        private final String FpId;
        private final Vector<String> FpInfoItemId;
        FcInfoRequestData(String FpId, Vector<String> FpInfoItemId)
        {
            this.FpId = FpId;
            this.FpInfoItemId = FpInfoItemId;
        }
    }
}
