package com.smartfuel.service.enums.transaction;

public enum TransactionType {
    SALE(0),
    SALE_ACCOUNT(1),
    REFUND(2),
    CANCELLED(3);
    private int type;
    public int getType(){return this.type;}
    private TransactionType(int type)
    {
        this.type = type;
    }

}
