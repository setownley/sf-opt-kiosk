package com.smartfuel.service.messages.forecourt.POSTEC.enums;

public enum NetworkMessageType {
    TCP (0), UDP (1);

    public final int type;

    private NetworkMessageType(int type) {
        this.type = type;
    }

    public int getType() {
        return type;
    }
}
