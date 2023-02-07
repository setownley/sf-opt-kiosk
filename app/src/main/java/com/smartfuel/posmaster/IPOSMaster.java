package com.smartfuel.posmaster;

import android.content.Context;

import com.smartfuel.models.posmaster.OPTExport;
import com.smartfuel.models.posmaster.Order;
import com.smartfuel.models.posmaster.fuelPriceUpdateResponse;
import com.smartfuel.models.sqlite.Transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

public interface IPOSMaster {
    void HeartBeat(Context serviceContext,final IPOSMasterCallBack<fuelPriceUpdateResponse> callBack);
    void CatalogApplied(final Context serviceContext, final String CatalogId, final String CatalogType);
    boolean TransactionDataUpload(final Context serviceContext,final OPTExport exportData,final IPOSMasterCallBack<fuelPriceUpdateResponse> callBack);
}
