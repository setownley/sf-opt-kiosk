package com.visionpay.external.FuelController;

import com.visionpay.external.FuelController.Message.JPLResponse;

import org.json.JSONException;

import java.io.IOException;
import java.util.Vector;

public interface IFC_PSS5000 {
    boolean Logon(String terminalId) throws IOException, JSONException;

    JPLResponse ChangeOperationMode(Integer mode) throws JSONException;

    JPLResponse OpenFp(String fpId, String PosId, Integer FcOperationMode) throws JSONException;

    JPLResponse CloseFp(String fpId) throws JSONException;

    JPLResponse FpStatus(String fpId) throws JSONException;

    JPLResponse GetPrices() throws JSONException;

    JPLResponse GetFpEffectivePrices(String FpId) throws JSONException;

    JPLResponse SetPrices(String FcPriceSetId, Vector<String> FcPriceGroupId, Vector<String> FcGradeId, Vector<Vector<String>> FcPriceGroups, String PriceSetActivationDateAndTime) throws JSONException;

    JPLResponse AuthorizeFp(String FpId, String PosId) throws JSONException;

    JPLResponse CancelFpAuthorization(String FpId, String PosId) throws JSONException;

    JPLResponse PreparePrepaidTransaction(Integer fpId, String PosId, String PresetGradeId, Integer PrepaidMoney) throws JSONException;

    JPLResponse UnlockSupTrans(String FpId, String TransSeqNo, String PosId) throws JSONException;

    JPLResponse SupTrans(String FpId, String TransSeqNo, String PosId, Vector<String> TransParId) throws JSONException;

    JPLResponse ClearSupTrans(String FpId, String PosId, String TransSeqNo, String Vol_e, String Money_e) throws JSONException;

    void DumpMessageQueue();
}
