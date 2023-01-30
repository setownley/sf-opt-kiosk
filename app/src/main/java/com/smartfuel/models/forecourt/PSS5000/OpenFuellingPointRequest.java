package com.smartfuel.models.forecourt.PSS5000;

import com.google.gson.GsonBuilder;
import org.json.JSONException;

public class OpenFuellingPointRequest {
    private final FcOpenFpRequestData data;

    private final String name = "open_Fp_req";

    private final String subCode = "00H";

    public OpenFuellingPointRequest(String paramString1, String paramString2, int paramInt) {
        this.data = new FcOpenFpRequestData(paramString1, paramString2, paramInt);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class FcOpenFpRequestData {
        private final String FpId;

        private final Integer FpOperationModeNo;

        private final String PosId;

        FcOpenFpRequestData(String param1String1, String param1String2, int param1Int) {
            this.FpId = param1String1;
            this.PosId = param1String2;
            this.FpOperationModeNo = Integer.valueOf(param1Int);
        }
    }
}
