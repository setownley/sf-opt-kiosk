package com.smartfuel.repository;

import com.smartfuel.models.sqlite.ForecourtControllerTransaction;

public interface IPSS5000TransactionRespository {
    void clearPss5000Transaction(int posId, int fuelpointId, String fuelgradeId);

    void savePss5000Transaction(ForecourtControllerTransaction paramForecourtControllerTransaction);
}
