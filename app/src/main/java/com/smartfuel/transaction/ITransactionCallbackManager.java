package com.smartfuel.transaction;

import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.IM30Transaction;
import com.smartfuel.models.transaction.IM30TransactionBroadcast;

public interface ITransactionCallbackManager {
    void CardTransactionUpdate(IM30TransactionBroadcast broadcast);

    void CardTransactionReadComplete(IM30TransactionBroadcast broadcast);

    void CardTransactionTerminalFailed(IM30TransactionBroadcast broadcast);

    void CardTransactionAuthorised(IM30TransactionBroadcast broadcast);

    void CardTransactionDeclined(IM30TransactionBroadcast broadcast);

    void CardTransactionCaptureComplete(IM30TransactionBroadcast broadcast);
    void CardTransactionTimeout(IM30TransactionBroadcast broadcast);
    void CardTransactionCancelled(IM30TransactionBroadcast broadcast);
    void CardTransactionCaptureFailed(IM30TransactionBroadcast broadcast);
    void CardTransactionReversalFailed(IM30TransactionBroadcast broadcast);
}