package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FcCancelAuthorizeRequest {
    private final String name;
    private final String subCode;
    private final FcCancelAuthorizeRequestData data;

    public FcCancelAuthorizeRequest(String FpId, String PosId) {
        this.name = "cancel_FpAuth_req";
        this.subCode = "00H";
        this.data = new FcCancelAuthorizeRequestData(FpId,PosId);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcCancelAuthorizeRequestData {
        private final String FpId;
        private final String PosId;

        FcCancelAuthorizeRequestData(String FpId, String PosId) {
            this.FpId = FpId;
            this.PosId = PosId;
        }
    }
}
