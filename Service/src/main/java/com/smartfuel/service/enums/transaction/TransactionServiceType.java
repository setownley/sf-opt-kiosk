package com.smartfuel.service.enums.transaction;

public enum TransactionServiceType {
    USB(0),
    PAXService(1),
    Fake(2),
    DMG(3);
    private int type;
    public int getServiceType(){return this.type;}
    private TransactionServiceType(int type)
    {
        this.type = type;
    }
}

