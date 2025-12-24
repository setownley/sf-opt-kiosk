package com.smartfuel.service.repository;
import com.smartfuel.service.sqlite.models.ForecourtControllerTransaction;

public interface IForecourtControllerTransactionRepository {
    void clearForecourtTransaction(int posId, int fuelpointId, String fuelgradeId);

    void saveForecourtTransaction(ForecourtControllerTransaction forecourtControllerTransaction);
}

