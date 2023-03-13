package com.smartfuel.models.forecourt.postec;

import com.google.gson.JsonObject;

import org.json.JSONException;

public class PCCResponse<T> {
    private final String data;

    public String getData() {
        return data;
    }

    public PCCResponse(){
        this.data = null;
    }
    public PCCResponse(JsonObject paramJsonObject) throws JSONException {
        this.data = paramJsonObject.get("data").getAsString();
    }
    public String ToString() {
        return ToString();
    }
}
