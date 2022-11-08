package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FcChangeOperationModeRequest {
    private final String name;
    private final String subCode;
    private final FcChangeOperationModeRequestData data;

    public FcChangeOperationModeRequest(Integer FcOperationModeNo) {
        this.name = "change_FcOperationModeNo_req";
        this.subCode = "00H";
        this.data = new FcChangeOperationModeRequestData(FcOperationModeNo);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcChangeOperationModeRequestData {
        private final Integer FcOperationModeNo;

        FcChangeOperationModeRequestData(Integer FcOperationModeNo) {
            this.FcOperationModeNo = FcOperationModeNo;
        }
    }
}
