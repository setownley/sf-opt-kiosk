package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

import java.util.Vector;

public class FCLogonRequest  {
    private final String name;
    private final String subCode;
    private final FCLogonRequestData data;

    public FCLogonRequest(String FcAccessCode, String CountryCode, String PosVersionID, Vector<Integer> UnsolicitedApcList)
    {
        this.name = "FcLogon_req";
        this.subCode = "00H";
        this.data = new FCLogonRequestData(FcAccessCode, CountryCode, PosVersionID, UnsolicitedApcList);
    }
    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }
    public class FCLogonRequestData{
        private final String FcAccessCode;
        private final String CountryCode;
        private final String PosVersionId;
        private final Vector<Integer> UnsolicitedApcList;

        FCLogonRequestData(String FcAccessCode, String CountryCode, String PosVersionID, Vector<Integer> UnsolicitedApcList)
        {
            this.FcAccessCode = FcAccessCode;
            this.CountryCode = CountryCode;
            this.PosVersionId = PosVersionID;
            this.UnsolicitedApcList = UnsolicitedApcList;
        }
    }
}
