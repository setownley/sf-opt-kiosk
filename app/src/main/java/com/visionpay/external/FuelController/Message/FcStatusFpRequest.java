package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FcStatusFpRequest {
    private final String name;
    private final String subCode;
    private final FcStatusFpRequestData data;

    public FcStatusFpRequest(String FpId) {
        this.name = "close_Fp_req";
        this.subCode = "00H";
        this.data = new FcStatusFpRequestData(FpId);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcStatusFpRequestData {
        private final String FpId;

        FcStatusFpRequestData(String FpId) {
            this.FpId = FpId;
        }
    }
}

