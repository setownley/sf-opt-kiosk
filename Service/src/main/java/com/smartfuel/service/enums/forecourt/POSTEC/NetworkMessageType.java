package com.smartfuel.service.enums.forecourt.POSTEC;

public enum NetworkMessageType {
    TCP(0),
    UDP(1);

    private int type;
    public int getType(){return this.type;}

    private NetworkMessageType(int type)
    {
        this.type = type;
    }
}
