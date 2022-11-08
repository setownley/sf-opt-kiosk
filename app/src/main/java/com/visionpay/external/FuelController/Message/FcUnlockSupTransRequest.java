package com.visionpay.external.FuelController.Message;

        import com.google.gson.Gson;
        import com.google.gson.GsonBuilder;

        import org.json.JSONException;

public class FcUnlockSupTransRequest {
    private final String name;
    private final String subCode;
    private final FcUnlockSupTransRequestData data;

    public FcUnlockSupTransRequest(String FpId, String TransSeqNo, String PosId) {
        this.name = "unlock_FpSupTrans_req";
        this.subCode = "00H";
        this.data = new FcUnlockSupTransRequestData(FpId,PosId,TransSeqNo);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcUnlockSupTransRequestData {
        private final String FpId;
        private final String TransSeqNo;
        private final String PosId;

        FcUnlockSupTransRequestData(String FpId, String PosId, String TransSeqNo) {
            this.FpId = FpId;
            this.PosId = PosId;
            this.TransSeqNo = TransSeqNo;
        }
    }
}
