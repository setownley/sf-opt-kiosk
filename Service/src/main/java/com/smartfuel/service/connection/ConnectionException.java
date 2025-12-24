package com.smartfuel.service.connection;

public class ConnectionException extends Exception {
    public ConnectionException(String exceptionMessage) {
        super(exceptionMessage);
    }
    public ConnectionException(Exception e) {
        super(e);
    }
    public ConnectionException(String exceptionMessage, Exception e) {
        super(exceptionMessage, e);
    }
}

