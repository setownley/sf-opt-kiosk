package com.smartfuel.models.forecourt.smartfuel;

import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class AuthorizeFuellingPointRequest {
    private final FcAuthorizeFuellingPointRequestData data;

    private final String name = "authorize_Fp_req";

    private final String subCode = "02H";

    public AuthorizeFuellingPointRequest(JPLResponse data) {
        this.data = new FcAuthorizeFuellingPointRequestData(data.data.get("FpId").asText(), data.data.get("fpLockId").asText());
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class AuthorizePars {
        private final String AutoLockId;

        private final String SmId;

        AuthorizePars(String posId, String smId) {
            this.AutoLockId = posId;
            this.SmId = smId;
        }
    }

    public class FcAuthorizeFuellingPointRequestData {
        private final AuthorizeFuellingPointRequest.AuthorizePars AuthorizePars;

        private final String FpId;

        private final String PosId;

        FcAuthorizeFuellingPointRequestData(String fuelPointId, String posId) {
            this.FpId = fuelPointId;
            this.PosId = posId;
            this.AuthorizePars = new AuthorizePars(posId, "21");
        }
    }
}
