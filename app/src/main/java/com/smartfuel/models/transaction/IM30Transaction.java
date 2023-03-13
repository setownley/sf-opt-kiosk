package com.smartfuel.models.transaction;

import com.smartfuel.enums.TransactionProcessType;

public class IM30Transaction {
    private String externalDeviceToken;
    private String externalReference;
    private long transactionAmount;
    private int transactionCurrency;
    private int processType;

    public IM30Transaction(String externalDeviceToken, String externalReference, long transactionAmount, int transactionCurrency, TransactionProcessType processType)
    {
        this.externalDeviceToken = externalDeviceToken;
        this.externalReference = externalReference;
        this.transactionAmount = transactionAmount;
        this.transactionCurrency = transactionCurrency;
        this.processType = processType.getProcessType();
    }

}
