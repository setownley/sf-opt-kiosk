package com.smartfuel.network;

public class SocketConfig {
    public int port;

    public int timeOut;

    public SocketConfig(int paramInt1, int paramInt2) {
        this.port = paramInt1;
        this.timeOut = paramInt2;
    }

    public boolean equals(Object paramObject) {
        boolean bool = true;
        if (this == paramObject)
            return true;
        if (paramObject == null || getClass() != paramObject.getClass())
            return false;
        paramObject = paramObject;
        if (this.port != ((SocketConfig)paramObject).port)
            return false;
        if (this.timeOut != ((SocketConfig)paramObject).timeOut)
            bool = false;
        return bool;
    }

    public int hashCode() {
        return this.port * 31 + this.timeOut;
    }
}

