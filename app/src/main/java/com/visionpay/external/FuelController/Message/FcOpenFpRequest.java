package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FcOpenFpRequest {
    private final String name;
    private final String subCode;
    private final FcOpenFpRequestData data;

    public FcOpenFpRequest(String FpId, String PosId, int FpOperationModeNo) {
        this.name = "open_Fp_req";
        this.subCode = "00H";
        this.data = new FcOpenFpRequestData(FpId, PosId, FpOperationModeNo);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcOpenFpRequestData {
        private final String FpId;
        private final String PosId;
        private final Integer FpOperationModeNo;

        FcOpenFpRequestData(String FpId, String PosId, int FpOperationModeNo) {
            this.FpId = FpId;
            this.PosId = PosId;
            this.FpOperationModeNo = FpOperationModeNo;
        }
    }
}

