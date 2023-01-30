package com.smartfuel.repository;

import com.smartfuel.models.sqlite.PSS5000Transaction;

public interface IPSS5000TransactionRespository {
    void clearPss5000Transaction(int paramInt1, int paramInt2, String paramString);

    void savePss5000Transaction(PSS5000Transaction paramPSS5000Transaction);
}
