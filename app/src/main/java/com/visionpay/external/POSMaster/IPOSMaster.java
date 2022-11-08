package com.visionpay.external.POSMaster;

import java.util.Vector;

public interface IPOSMaster {
    Vector<String> HeartBeat();

    void CatalogApplied(String CatalogId, String CatalogType);

    boolean UploadTransaction(Vector<Vector<String>> Orders, Vector<Vector<String>> OrderItems, Vector<Vector<String>> Transactions, Vector<Vector<String>> FuelTransactions);
}
