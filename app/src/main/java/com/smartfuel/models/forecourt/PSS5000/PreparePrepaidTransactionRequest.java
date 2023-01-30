package com.smartfuel.models.forecourt.PSS5000;

import com.google.gson.GsonBuilder;
import org.json.JSONException;

public class PreparePrepaidTransactionRequest {
    private final PreparePrepaidTransactionRequestData data;

    private final String name = "prepare_PrepaidTrans_req";

    private final String subCode = "00H";

    public PreparePrepaidTransactionRequest(String paramString1, String paramString2, String paramString3, String paramString4) {
        this.data = new PreparePrepaidTransactionRequestData(paramString1, paramString2, paramString3, paramString4);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class PreparePrepaidTransactionRequestData {
        private final String FpId;

        private final String PosId;

        private final String PrepaidMoney;

        private final String PresetGradeId;

        PreparePrepaidTransactionRequestData(String param1String1, String param1String2, String param1String3, String param1String4) {
            this.FpId = param1String1;
            this.PosId = param1String2;
            this.PresetGradeId = param1String3;
            this.PrepaidMoney = param1String4;
        }
    }
}
