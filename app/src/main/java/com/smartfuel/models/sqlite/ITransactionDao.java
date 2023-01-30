package com.smartfuel.models.sqlite;

import com.smartfuel.models.transaction.WhiteCardReceipt;

import java.util.List;

public interface ITransactionDao {
    Transaction getCurrentTransaction(int paramInt1, int paramInt2, int paramInt3);

    List<Transaction> getExportableTransactions();

    List<Transaction> getPublishableTransactions();

    Transaction getTransactionById(long paramLong);

    List<WhiteCardReceipt> getWhiteCardReceiptData(String paramString);

    long upsertTransaction(Transaction paramTransaction);
}
