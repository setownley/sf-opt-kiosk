package com.smartfuel.repository;

import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import java.util.List;

public interface ITransactionRepository {
    Transaction getCurrentTransaction(int paramInt1, int paramInt2, int paramInt3);

    FuelTransaction getFuelTransactionById(long paramLong);

    Transaction getTransactionById(long paramLong);

    List<Transaction> getTransactionsForExport();

    List<Transaction> getTransactionsForPublish();

    List<WhiteCardReceipt> getWhitecardUserReceipt(String paramString);

    long saveTransaction(Transaction paramTransaction, FuelTransaction paramFuelTransaction);
}
