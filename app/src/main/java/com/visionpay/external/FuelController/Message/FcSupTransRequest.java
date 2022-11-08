package com.visionpay.external.FuelController.Message;

        import com.google.gson.Gson;
        import com.google.gson.GsonBuilder;

        import org.json.JSONException;

        import java.util.Vector;

public class FcSupTransRequest {
    private final String name;
    private final String subCode;
    private final FcSupTransRequestData data;

    public FcSupTransRequest(String FpId, String TransSeqNo, String PosId, Vector<String> TransParId) {
        this.name = "FpSupTrans_req";
        this.subCode = "00H";
        this.data = new FcSupTransRequestData(FpId,TransSeqNo,PosId, TransParId);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcSupTransRequestData {
        private final String FpId;
        private final String TransSeqNo;
        private final String PosId;
        private final Vector<String> TransParId;

        FcSupTransRequestData(String FpId, String TransSeqNo, String PosId, Vector<String> TransParId) {
            this.FpId = FpId;
            this.PosId = PosId;
            this.TransSeqNo = TransSeqNo;
            this.TransParId = TransParId;
        }
    }
}
