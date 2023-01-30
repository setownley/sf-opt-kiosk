package com.smartfuel.models.forecourt.PSS5000;

import org.json.JSONException;
import com.google.gson.GsonBuilder;

public class AuthorizeFuellingPointRequest {
    private final FcAuthorizeFuellingPointRequestData data;

    private final String name = "authorize_Fp_req";

    private final String subCode = "02H";

    public AuthorizeFuellingPointRequest(String paramString1, String paramString2) {
        this.data = new FcAuthorizeFuellingPointRequestData(paramString1, paramString2);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class AuthorizePars {
        private final String AutoLockId;

        private final String SmId;

        AuthorizePars(String param1String1, String param1String2) {
            this.AutoLockId = param1String1;
            this.SmId = param1String2;
        }
    }

    public class FcAuthorizeFuellingPointRequestData {
        private final AuthorizeFuellingPointRequest.AuthorizePars AuthorizePars;

        private final String FpId;

        private final String PosId;

        FcAuthorizeFuellingPointRequestData(String param1String1, String param1String2) {
            this.FpId = param1String1;
            this.PosId = param1String2;
            this.AuthorizePars = new AuthorizeFuellingPointRequest.AuthorizePars(param1String2, "21");
        }
    }
}
