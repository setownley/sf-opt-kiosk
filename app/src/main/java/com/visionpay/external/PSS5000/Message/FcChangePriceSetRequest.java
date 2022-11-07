package com.visionpay.external.PSS5000.Message;

import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.json.JSONException;

import java.util.Vector;

public class FcChangePriceSetRequest {
    private final String name;
    private final String subCode;
    private final FcChangePriceSetRequestData data;

    public FcChangePriceSetRequest(String FcPriceSetId, Vector<String> FcPriceGroupId, Vector<String> FcGradeId, Vector<Vector<String>> FcPriceGroups, String PriceSetActivationDateAndTime) {
        this.name = "FcPriceSet_req";
        this.subCode = "00H";
        this.data = new FcChangePriceSetRequestData(FcPriceSetId, FcPriceGroupId, FcGradeId,FcPriceGroups, PriceSetActivationDateAndTime);
    }

    public String GetJson() throws JSONException {
        Gson json = new GsonBuilder().create();
        return json.toJson(this);
    }

    public class FcChangePriceSetRequestData {
        private final String FcPriceSetId;
        private final Vector<String> FcPriceGroupId;
        private final Vector<String> FcGradeId;
        private final Vector<Vector<String>> FcPriceGroups;
        private final String PriceSetActivationDateAndTime;

        FcChangePriceSetRequestData(String FcPriceSetId, Vector<String> FcPriceGroupId, Vector<String> FcGradeId, Vector<Vector<String>> FcPriceGroups, String PriceSetActivationDateAndTime){
            this.FcPriceSetId = FcPriceSetId;
            this.FcPriceGroupId = FcPriceGroupId;
            this.FcGradeId = FcGradeId;
            this.FcPriceGroups = FcPriceGroups;
            this.PriceSetActivationDateAndTime = PriceSetActivationDateAndTime;
        }
    }
}

