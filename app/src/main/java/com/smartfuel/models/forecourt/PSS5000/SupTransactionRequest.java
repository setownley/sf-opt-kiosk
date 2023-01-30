package com.smartfuel.models.forecourt.PSS5000;

import com.google.gson.GsonBuilder;
import java.util.ArrayList;
import org.json.JSONException;

public class SupTransactionRequest {
    private final SupTransactionRequestData data;

    private final String name = "FpSupTrans_req";

    private final String subCode = "00H";

    public SupTransactionRequest(String paramString1, String paramString2, String paramString3, ArrayList<String> paramArrayList) {
        this.data = new SupTransactionRequestData(paramString1, paramString2, paramString3, paramArrayList);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class SupTransactionRequestData {
        private final String FpId;

        private final String PosId;

        private final ArrayList<String> TransParId;

        private final String TransSeqNo;

        SupTransactionRequestData(String param1String1, String param1String2, String param1String3, ArrayList<String> param1ArrayList) {
            this.FpId = param1String1;
            this.PosId = param1String3;
            this.TransSeqNo = param1String2;
            this.TransParId = param1ArrayList;
        }
    }
}
