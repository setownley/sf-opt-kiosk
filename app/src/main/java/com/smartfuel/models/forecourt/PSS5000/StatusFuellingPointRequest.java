package com.smartfuel.models.forecourt.PSS5000;

import com.google.gson.GsonBuilder;
import org.json.JSONException;

public class StatusFuellingPointRequest {
    private final StatusFuellingPointRequestData data;

    private final String name = "close_Fp_req";

    private final String subCode = "00H";

    public StatusFuellingPointRequest(String paramString) {
        this.data = new StatusFuellingPointRequestData(paramString);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class StatusFuellingPointRequestData {
        private final String FpId;

        StatusFuellingPointRequestData(String param1String) {
            this.FpId = param1String;
        }
    }
}
