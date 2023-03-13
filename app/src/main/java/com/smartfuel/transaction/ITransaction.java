package com.smartfuel.transaction;

import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.models.transaction.IM30Transaction;

import java.io.IOException;

public interface ITransaction {
    void Authorise(IM30Transaction transactionData) throws ConnectionException, IOException;
    void Capture(IM30Transaction transactionData);
    void Cancel(IM30Transaction transactionData) throws IOException, ConnectionException;
    void Reversal(IM30Transaction transactionData);
    void Monitor() throws ConnectionException, IOException;
}
