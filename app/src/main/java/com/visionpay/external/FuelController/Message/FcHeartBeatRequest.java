package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FcHeartBeatRequest {
    private final String name;
    private final String subCode;

    public FcHeartBeatRequest() {
        this.name = "heartbeat";
        this.subCode = "00H";

    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }
}
