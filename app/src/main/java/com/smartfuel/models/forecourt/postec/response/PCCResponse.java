package com.smartfuel.models.forecourt.postec.response;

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
    public PCCResponse(String responseData)  {
        this.data = responseData;

    }
    public String getTcpResponseType(){
        String[] msgResponse = this.data.split(" ");
        int msgSize = msgResponse.length - 1;
        return msgResponse[msgSize].substring(0, msgResponse[msgSize].length() - 2);
    }
    public String getUdpResponseType(){
        String[] msgResponse = this.data.split(" ");
        int msgSize = msgResponse.length - 1;
        return msgResponse[msgSize].substring(0, msgResponse[msgSize].length() - 1);
    }
    public String ToString() {
        return ToString();
    }

}
