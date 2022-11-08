package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FcCloseFpRequest {
    private final String name;
    private final String subCode;
    private final FcCloseFpRequestData data;

    public FcCloseFpRequest(String FpId) {
        this.name = "close_Fp_req";
        this.subCode = "00H";
        this.data = new FcCloseFpRequestData(FpId);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcCloseFpRequestData {
        private final String FpId;

        FcCloseFpRequestData(String FpId) {
            this.FpId = FpId;
        }
    }
}

