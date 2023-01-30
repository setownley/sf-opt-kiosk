package com.smartfuel.models.sqlite;

public interface IPSS5000TransactionDao {
    void deletePss5000Transaction(int paramInt1, int paramInt2, String paramString);

    void upsertPss5000Transaction(PSS5000Transaction paramPSS5000Transaction);
}
