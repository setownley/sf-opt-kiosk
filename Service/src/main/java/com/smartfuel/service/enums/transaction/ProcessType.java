package com.smartfuel.service.enums.transaction;

public enum ProcessType {
    PAYMENT(0),
    CAPTURE(1),
    REVERSAL(2),
    MAGREAD(3),
    RECEIPT(4),
    //WHITECARD(5),
    CANCEL(99);


    private int processType;

    public int getProcessType()
    {
        return this.processType;
    }
    private ProcessType(int processType)
    {
        this.processType = processType;
    }
}
