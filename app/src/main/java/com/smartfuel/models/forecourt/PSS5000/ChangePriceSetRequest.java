package com.smartfuel.models.forecourt.PSS5000;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import org.json.JSONException;

public class ChangePriceSetRequest {
    private final FcChangePriceSetRequestData data;

    private final String name = "change_FcPriceSet_req";

    private final String subCode = "00H";

    public ChangePriceSetRequest(String paramString1, JsonArray paramJsonArray1, JsonArray paramJsonArray2, JsonArray paramJsonArray3, String paramString2) {
        this.data = new FcChangePriceSetRequestData(paramString1, paramJsonArray1, paramJsonArray2, paramJsonArray3, paramString2);
    }

    public String GetJson() throws JSONException {
        return (new GsonBuilder()).create().toJson(this);
    }

    public class FcChangePriceSetRequestData {
        private final JsonArray FcGradeId;

        private final JsonArray FcPriceGroupId;

        private final JsonArray FcPriceGroups;

        private final String FcPriceSetId;

        private final String PriceSetActivationDateAndTime;

        FcChangePriceSetRequestData(String param1String1, JsonArray param1JsonArray1, JsonArray param1JsonArray2, JsonArray param1JsonArray3, String param1String2) {
            this.FcPriceSetId = param1String1;
            this.FcPriceGroupId = param1JsonArray1;
            this.FcGradeId = param1JsonArray2;
            JsonArray jsonArray = new JsonArray(1);
            this.FcPriceGroups = jsonArray;
            jsonArray.add((JsonElement)param1JsonArray3);
            this.PriceSetActivationDateAndTime = param1String2;
        }
    }
}
