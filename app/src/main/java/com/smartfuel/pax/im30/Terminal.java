package com.smartfuel.pax.im30;

import com.google.gson.Gson;
import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.connection.usb.DeviceConnection;
import com.smartfuel.models.transaction.IM30Transaction;

import java.io.IOException;


public class Terminal{
    public TerminalCommands terminalCommands = null;


    public Terminal (DeviceConnection terminalConnection) throws ConnectionException
    {
        this(terminalConnection != null ? new TerminalCommands(terminalConnection) : null);
    }
    public Terminal(TerminalCommands terminalCommands) throws ConnectionException {

        if (terminalCommands != null) {
            this.terminalCommands = terminalCommands.connect();
        }
    }
    public Terminal disconnectTerminal() {
        if (this.terminalCommands != null) {
            this.terminalCommands.disconnect();
            this.terminalCommands = null;
        }
        return this;
    }
    public Terminal sendTerminalCommand(IM30Transaction transaction) throws ConnectionException, IOException {
        Gson gson = new Gson();
        this.terminalCommands.sendCommand(gson.toJson(transaction));

        return this;
    }
    public Terminal readTerminalMessages() throws IOException, ConnectionException {
        this.terminalCommands.readCommand();
        return this;
    }
}
