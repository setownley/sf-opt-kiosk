package com.smartfuel.models.forecourt.PSS5000;

import com.google.gson.GsonBuilder;
import org.json.JSONException;

public class ClearSupTransactionRequest {
    private final FcClearSupTransactionRequestData data;

    private final String name = "clear_FpSupTrans_req";

    private final String subCode = "00H";

    public ClearSupTransactionRequest(String paramString1, String paramString2, String paramString3, String paramString4, String paramString5) {
        this.data = new FcClearSupTransactionRequestData(paramString1, paramString2, paramString3, paramString4, paramString5);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class FcClearSupTransactionRequestData {
        private final String FpId;

        private final String Money;

        private final String PosId;

        private final String TransSeqNo;

        private final String Vol;

        FcClearSupTransactionRequestData(String param1String1, String param1String2, String param1String3, String param1String4, String param1String5) {
            this.FpId = param1String1;
            this.PosId = param1String2;
            this.TransSeqNo = param1String3;
            this.Vol = param1String4.substring(Math.max(0, param1String4.length() - 6));
            this.Money = param1String5.substring(Math.max(0, param1String5.length() - 6));
        }
    }
}
