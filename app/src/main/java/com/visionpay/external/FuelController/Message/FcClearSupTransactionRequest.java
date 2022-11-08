package com.visionpay.external.FuelController.Message;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

public class FcClearSupTransactionRequest {
    private final String name;
    private final String subCode;
    private final FcClearSupTransactionRequestData data;

    public FcClearSupTransactionRequest(String FpId, String PosId, String TransSeqNo, String Vol_e, String Money_e) {
        this.name = "clear_FpSupTrans_req";
        this.subCode = "00H";
        this.data = new FcClearSupTransactionRequestData(FpId, PosId, TransSeqNo, Vol_e, Money_e);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcClearSupTransactionRequestData {
        private final String FpId;
        private final String TransSeqNo;
        private final String PosId;
        private final String Vol;
        private final String Money;

        FcClearSupTransactionRequestData(String FpId, String PosId, String TransSeqNo, String Vol_e, String Money_e) {
            this.FpId = FpId;
            this.PosId = PosId;
            this.TransSeqNo = TransSeqNo;
            this.Vol = Vol_e;
            this.Money = Money_e;
        }
    }
}
