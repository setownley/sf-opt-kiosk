package com.visionpay.external.PSS5000.Message;

import static com.visionpay.external.Common.MessageDirection.IN;
import static com.visionpay.external.Common.MessageSource.PSS5000;

import com.visionpay.external.Common;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.Serializable;

public class JPLResponse {
    public final Common.MessageDirection mDirection;
    public final Common.MessageSource mSource;
    public final JSONObject data;
    public final String name;
    public final String subCode;
    public final boolean solicited;

    public JPLResponse(JSONObject json) throws JSONException {
        this.mDirection = IN;
        this.mSource = PSS5000;
        this.data = json.getJSONObject("data");
        this.name = json.getString("name");
        this.subCode = json.has("subCode") ? json.getString("subCode") : "";
        this.solicited = json.has("solicited") ? true: false;
    }

    public String ToString(){
        return this.ToString();
    }


}
