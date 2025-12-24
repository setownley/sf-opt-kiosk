package com.smartfuel.service.messages.forecourt.PSS5000.request;

import com.google.gson.GsonBuilder;
import org.json.JSONException;

public class HeartbeatRequest {
    private final String name = "heartbeat";

    private final String subCode = "00H";

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }
}
