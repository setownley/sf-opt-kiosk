package com.smartfuel.pax.im30;

import android.util.Log;

import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.connection.usb.DeviceConnection;

import java.io.IOException;

public class TerminalCommands {
    private DeviceConnection terminalConnection;
    public String Data;
    public TerminalCommands(DeviceConnection terminalConnection){
        this.terminalConnection = terminalConnection;
        Data = "";
    }

    public TerminalCommands connect() throws ConnectionException {
        this.terminalConnection.connect();
        return this;
    }
    public void disconnect() {
        this.terminalConnection.disconnect();
    }
    public TerminalCommands reset() {
        if (!this.terminalConnection.isConnected()) {
            return this;
        }
        return this;
    }
    public TerminalCommands sendCommand(String transactionData) throws ConnectionException, IOException {
        Log.i("Terminal Connection State",String.valueOf(terminalConnection.isConnected()));
        Log.i("TerminalCommand",transactionData);

        this.terminalConnection.write(transactionData.getBytes());

        this.terminalConnection.send();
        

        return this;
    }
    public TerminalCommands readCommand() throws IOException, ConnectionException {
            Data = this.terminalConnection.read();
            return this;
    }
}
