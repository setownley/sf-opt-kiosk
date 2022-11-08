package com.visionpay.external.FuelController.Message;

        import com.google.gson.Gson;
        import com.google.gson.GsonBuilder;

        import org.json.JSONException;

public class FcPreparePrepaidTransRequest {
    private final String name;
    private final String subCode;
    private final FcPreparePrepaidTransRequestData data;

    public FcPreparePrepaidTransRequest(String FpId, String PosId, String PresetGradeId, String PrepaidMoney) {
        this.name = "prepare_PrepaidTrans_req";
        this.subCode = "00H";
        this.data = new FcPreparePrepaidTransRequestData(FpId,PosId,PresetGradeId,PrepaidMoney);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcPreparePrepaidTransRequestData {
        private final String FpId;
        private final String PosId;
        private final String PresetGradeId;
        private final String PrepaidMoney;

        FcPreparePrepaidTransRequestData(String FpId, String PosId, String PresetGradeId, String PrepaidMoney) {
            this.FpId = FpId;
            this.PosId = PosId;
            this.PresetGradeId = PresetGradeId;
            this.PrepaidMoney = PrepaidMoney;
        }
    }
}
