package com.smartfuel.enums;

public enum TransactionType {
    SALE(0),
    REFUND(1),
    CANCELLED(2);
    private int type;
    public int getType(){return this.type;}

    private TransactionType(int type)
    {
        this.type = type;
    }

}
