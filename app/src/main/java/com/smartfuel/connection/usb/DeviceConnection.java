package com.smartfuel.connection.usb;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public abstract class DeviceConnection {
    protected UsbOutputStream outputStream;
    protected UsbInputStream inputStream;
    protected byte[] data;

    public DeviceConnection() {
        this.outputStream = null;
        this.inputStream = null;
        this.data = new byte[0];
    }

    public abstract DeviceConnection connect() throws ConnectionException;

    public abstract DeviceConnection disconnect();

    /**
     * Check if OutputStream is open.
     *
     * @return true if is connected
     */
    public boolean isConnected() {
        return this.outputStream != null;
    }

    /**
     * Add data to send.
     */
    public void write(byte[] bytes) {
        byte[] data = new byte[bytes.length + this.data.length];
        System.arraycopy(this.data, 0, data, 0, this.data.length);
        System.arraycopy(bytes, 0, data, this.data.length, bytes.length);
        this.data = data;
    }

    public String read() throws IOException, ConnectionException {

        if (!this.isConnected()) {
            throw new ConnectionException("Unable to read data from device.");
        }
        int size = this.inputStream.read();
        while (size!= -1) {
            size = this.inputStream.read();
        }
        return this.inputStream.getResponse();


    }

    /**
     * Send data to the device.
     */
    public void send() throws ConnectionException {
        this.send(0);
    }

    /**
     * Send data to the device.
     */
    public void send(int addWaitingTime) throws ConnectionException {
        if (!this.isConnected()) {
            throw new ConnectionException("Unable to send data to device.");
        }
        try {
            this.outputStream.write(this.data);
            this.outputStream.flush();
            int waitingTime = addWaitingTime + this.data.length / 16;
            this.data = new byte[0];
            if (waitingTime > 0) {

                Thread.sleep(waitingTime);
            }
        } catch (IOException | InterruptedException e) {
            throw new ConnectionException(e.getMessage());
        }
    }
}