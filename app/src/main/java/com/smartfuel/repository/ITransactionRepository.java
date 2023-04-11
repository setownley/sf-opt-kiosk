package com.smartfuel.repository;

import com.smartfuel.models.posmaster.OPTExport;
import com.smartfuel.models.posmaster.Order;
import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.CardReceipt;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import java.util.List;

public interface ITransactionRepository {
    Transaction getCurrentTransaction(int terminalId, int transactionStatus, int pumpNumber);

    FuelTransaction getFuelTransactionById(long paramLong);

    Transaction getTransactionById(long paramLong);

    OPTExport getPosMasterOrders(String posId);

    List<Transaction> getTransactionsForPublish();

    List<WhiteCardReceipt> getWhitecardUserReceipt(String whitecardUserId);
    List<CardReceipt> getCardUserReceipt(String cardSignature);

    long saveTransaction(Transaction paramTransaction, FuelTransaction paramFuelTransaction);
    void setTransactionExported(List<String> orderIds);
}
