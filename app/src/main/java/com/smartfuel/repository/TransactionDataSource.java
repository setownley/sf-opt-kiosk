package com.smartfuel.repository;

import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.models.sqlite.IFuelTransactionDao;
import com.smartfuel.models.sqlite.ITransactionDao;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import java.util.List;
import javax.inject.Inject;

public class TransactionDataSource implements ITransactionRepository, IFuelTransactionRepository {
    private final IFuelTransactionDao IFuelTransactionDao;

    private final ITransactionDao ITransactionDao;

    @Inject
    public TransactionDataSource(ITransactionDao paramITransactionDao, IFuelTransactionDao paramIFuelTransactionDao) {
        this.ITransactionDao = paramITransactionDao;
        this.IFuelTransactionDao = paramIFuelTransactionDao;
    }

    public Transaction getCurrentTransaction(int paramInt1, int paramInt2, int paramInt3) {
        return this.ITransactionDao.getCurrentTransaction(paramInt1, paramInt2, paramInt3);
    }

    public FuelTransaction getFuelTransactionById(long paramLong) {
        return this.IFuelTransactionDao.getFuelTransactionById(paramLong);
    }

    public Transaction getTransactionById(long paramLong) {
        return this.ITransactionDao.getTransactionById(paramLong);
    }

    public List<Transaction> getTransactionsForExport() {
        return this.ITransactionDao.getExportableTransactions();
    }

    public List<Transaction> getTransactionsForPublish() {
        return this.ITransactionDao.getPublishableTransactions();
    }

    public List<WhiteCardReceipt> getWhitecardUserReceipt(String paramString) {
        return this.ITransactionDao.getWhiteCardReceiptData(paramString);
    }

    public long saveTransaction(Transaction paramTransaction, FuelTransaction paramFuelTransaction) {
        paramTransaction.setFuelTransactionId(this.IFuelTransactionDao.upsertFuelTransaction(paramFuelTransaction));
        return this.ITransactionDao.upsertTransaction(paramTransaction);
    }
}