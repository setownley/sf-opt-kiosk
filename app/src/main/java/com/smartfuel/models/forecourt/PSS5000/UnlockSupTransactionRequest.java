package com.smartfuel.models.forecourt.PSS5000;

import com.google.gson.GsonBuilder;
import org.json.JSONException;

public class UnlockSupTransactionRequest {
    private final UnlockSupTransactionRequestData data;

    private final String name = "unlock_FpSupTrans_req";

    private final String subCode = "00H";

    public UnlockSupTransactionRequest(String paramString1, String paramString2, String paramString3) {
        this.data = new UnlockSupTransactionRequestData(paramString1, paramString3, paramString2);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class UnlockSupTransactionRequestData {
        private final String FpId;

        private final String PosId;

        private final String TransSeqNo;

        UnlockSupTransactionRequestData(String param1String1, String param1String2, String param1String3) {
            this.FpId = param1String1;
            this.PosId = param1String2;
            this.TransSeqNo = param1String3;
        }
    }
}
