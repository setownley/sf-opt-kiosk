package com.visionpay.external;

import com.visionpay.external.PSS5000.Message.JPLResponse;

import org.json.JSONException;

import java.io.IOException;
import java.util.Vector;

public interface IFC_PSS5000 {
    boolean Logon(String terminalId) throws IOException, JSONException;
    JPLResponse ChangeOperationMode(Integer mode);
    JPLResponse OpenFp(String fpId, String PosId, Integer FcOperationMode);
    JPLResponse CloseFp(String fpId);
    JPLResponse FpStatus(String fpId);
    JPLResponse GetPrices() throws JSONException;
    JPLResponse GetFpEffectivePrices(String FpId);
    JPLResponse SetPrices(String FcPriceSetId, Vector<String> FcPriceGroupId, Vector<String> FcGradeId,	Vector<Vector<String>> FcPriceGroups, String PriceSetActivationDateAndTime);
    JPLResponse AuthorizeFp(String FpId, String PosId);
    JPLResponse CancelFpAuthorization(String FpId, String PosId);
    JPLResponse PreparePrepaidTransaction(Integer fpId, String PosId, String PresetGradeId, Integer PrepaidMoney);
    JPLResponse UnlockSupTrans(String FpId, String TransSeqNo, String PosId);
    JPLResponse SupTrans(String FpId, String TransSeqNo, String PosId, Vector<String> TransParId);
    JPLResponse ClearSupTrans(String FpId, String PosId, String TransSeqNo, String Vol_e, String Money_e);
    void DumpMessageQueue();
}
