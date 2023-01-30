package com.smartfuel.models.forecourt.PSS5000;

import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class CancelFuellingPointAuthorizeRequest {
    private final FcCancelAuthorizeRequestData data;

    private final String name = "cancel_FpAuth_req";

    private final String subCode = "00H";

    public CancelFuellingPointAuthorizeRequest(String paramString1, String paramString2) {
        this.data = new FcCancelAuthorizeRequestData(paramString1, paramString2);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class FcCancelAuthorizeRequestData {
        private final String FpId;

        private final String PosId;

        FcCancelAuthorizeRequestData(String param1String1, String param1String2) {
            this.FpId = param1String1;
            this.PosId = param1String2;
        }
    }
}
