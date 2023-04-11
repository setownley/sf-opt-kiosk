package com.smartfuel.repository;

import com.smartfuel.models.posmaster.OPTExport;
import com.smartfuel.models.posmaster.Order;
import com.smartfuel.models.posmaster.OrderItem;
import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.models.sqlite.IFuelTransactionDao;
import com.smartfuel.models.sqlite.ITransactionDao;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.CardReceipt;
import com.smartfuel.models.transaction.WhiteCardReceipt;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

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

    public OPTExport getPosMasterOrders(String posId) {
        OPTExport exportData = new OPTExport();
        List<Order> orders = this.ITransactionDao.getPosMasterOrders(posId);
        List<String> ordersIds = new ArrayList<String>();
        for (Order o : orders)
        {
            ordersIds.add(o.getTerminalTransactionId());
        }

        List<OrderItem> orderItems = this.ITransactionDao.getPosMasterOrderItems(ordersIds);
        List<com.smartfuel.models.posmaster.FuelTransaction> fuelTransactions = ITransactionDao.getPosMasterFuelTransactions(ordersIds);
        List<com.smartfuel.models.posmaster.Transaction> transactions = ITransactionDao.getPosMasterTransactions(ordersIds);

        exportData.setOrderIds(ordersIds);
        exportData.setOrders(orders);
        exportData.setOrderItems(orderItems);
        exportData.setFuelTransactions(fuelTransactions);
        exportData.setTransactions(transactions);

        return exportData;
    }

    public List<Transaction> getTransactionsForPublish() {
        return this.ITransactionDao.getPublishableTransactions();
    }

    public List<WhiteCardReceipt> getWhitecardUserReceipt(String paramString) {
        return this.ITransactionDao.getWhiteCardReceiptData(paramString);
    }

    @Override
    public List<CardReceipt> getCardUserReceipt(String cardSignature) {
        return this.ITransactionDao.getCardReceiptData(cardSignature);
    }


    public long saveTransaction(Transaction paramTransaction, FuelTransaction paramFuelTransaction) {
        paramTransaction.setFuelTransactionId(this.IFuelTransactionDao.upsertFuelTransaction(paramFuelTransaction));
        return this.ITransactionDao.upsertTransaction(paramTransaction);
    }

    @Override
    public void setTransactionExported(List<String> orderIds) {
        this.ITransactionDao.updateTransactionExportStatus(orderIds);
    }
}