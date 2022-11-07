package com.visionpay.external.PSS5000.Message;

        import com.google.gson.Gson;
        import com.google.gson.GsonBuilder;

        import org.json.JSONException;
        import org.json.JSONObject;

public class FcAuthorizeFuellingPointRequest {
    private final String name;
    private final String subCode;
    private final FcAuthorizeFuellingPointRequestData data;

    public FcAuthorizeFuellingPointRequest(String FpId, String PosId) {
        this.name = "authorize_Fp_req";
        this.subCode = "02H";
        this.data = new FcAuthorizeFuellingPointRequestData(FpId,PosId);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcAuthorizeFuellingPointRequestData {
        private final AuthorizePars AuthorizePars;
        private final String PosId;
        private final String FpId;

        FcAuthorizeFuellingPointRequestData(String FpId, String PosId) {
            this.FpId = FpId;
            this.PosId = PosId;
            this.AuthorizePars = new AuthorizePars(PosId,"21");

        }
    }
    public class AuthorizePars{
        private final String AutoLockId;
        private final String SmId;
        AuthorizePars(String AutoLockId, String SmId){
            this.AutoLockId = AutoLockId;
            this.SmId = SmId;
        }
    }
}
