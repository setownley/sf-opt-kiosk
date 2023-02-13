package com.smartfuel.models.forecourt.PSS5000;

import org.json.JSONException;
import com.google.gson.GsonBuilder;

public class AuthorizeFuellingPointRequest {
    private final FcAuthorizeFuellingPointRequestData data;

    private final String name = "authorize_Fp_req";

    private final String subCode = "02H";

    public AuthorizeFuellingPointRequest(String fuelpointId, String posId) {
        this.data = new FcAuthorizeFuellingPointRequestData(fuelpointId, posId);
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
            this.AuthorizePars = new AuthorizeFuellingPointRequest.AuthorizePars(posId, "21");
        }
    }
}
