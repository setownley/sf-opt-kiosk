package com.smartfuel.enums;

public enum TransactionProcessType {
    PAYMENT(0),
    CAPTURE(1),
    REVERSAL(2),
    MAGREAD(3),
    CANCEL(99);


    private int processType;

    public int getProcessType()
    {
        return this.processType;
    }
    private TransactionProcessType(int processType)
    {
        this.processType = processType;
    }
}
