package com.smartfuel.service.connection;

public interface IDeviceConnection {

    IDeviceConnection connect() throws ConnectionException;

    IDeviceConnection disconnect();

    boolean isConnected();

    void write(byte[] bytes);

    String read() throws ConnectionException;

    void send() throws ConnectionException;

    void send(int addWaitingTime) throws ConnectionException;
}