package com.smartfuel.repository;

import com.smartfuel.models.sqlite.IPSS5000TransactionDao;
import com.smartfuel.models.sqlite.ForecourtControllerTransaction;
import javax.inject.Inject;

public class PSS5000TransactionDataSource implements IPSS5000TransactionRespository {
    private final IPSS5000TransactionDao IPSS5000TransactionDao;

    @Inject
    public PSS5000TransactionDataSource(IPSS5000TransactionDao paramIPSS5000TransactionDao) {
        this.IPSS5000TransactionDao = paramIPSS5000TransactionDao;
    }

    public void clearPss5000Transaction(int posId, int fuelpointId, String fuelGradeId) {
        this.IPSS5000TransactionDao.deletePss5000Transaction(posId, fuelpointId, fuelGradeId);
    }

    public void savePss5000Transaction(ForecourtControllerTransaction paramForecourtControllerTransaction) {
        this.IPSS5000TransactionDao.upsertPss5000Transaction(paramForecourtControllerTransaction);
    }
}
