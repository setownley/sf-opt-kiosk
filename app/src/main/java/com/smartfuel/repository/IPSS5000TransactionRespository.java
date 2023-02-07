package com.smartfuel.repository;

import com.smartfuel.models.sqlite.PSS5000Transaction;

public interface IPSS5000TransactionRespository {
    void clearPss5000Transaction(int posId, int fuelpointId, String fuelgradeId);

    void savePss5000Transaction(PSS5000Transaction paramPSS5000Transaction);
}
