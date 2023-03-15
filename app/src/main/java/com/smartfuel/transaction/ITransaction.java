package com.smartfuel.transaction;

import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.IM30Transaction;
import com.smartfuel.service.IServiceEvents;

import java.io.IOException;

public interface ITransaction {
    void Initialise(IM30Transaction transactionData) throws ConnectionException, IOException;
    void Capture(Transaction transactionData) throws IOException, ConnectionException;
    void Cancel(IM30Transaction transactionData) throws IOException, ConnectionException;
    void Reversal(Transaction transactionData) throws IOException, ConnectionException;
    void Monitor(final ITransactionCallbackManager callBack) throws ConnectionException, IOException;
}
