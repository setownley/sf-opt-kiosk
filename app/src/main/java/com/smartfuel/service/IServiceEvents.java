package com.smartfuel.service;

import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.transaction.CardReceipt;
import com.smartfuel.models.transaction.WhiteCardReceipt;

import java.util.List;

public interface IServiceEvents {
    void customerReceiptDataReady(List<WhiteCardReceipt> paramList);
    void customerCardReceiptDataReady(List<CardReceipt> cardReceipts);

    void pumpAuthorised(long trxNumber, int fuelPointId);

    void serviceReady();

    void systemError(String paramString, Throwable paramThrowable);

    void whiteCardUserRejected(UserResponse paramUserResponse);

    void cardTransactionDeclined(String bankResponse, String cardMask);

    void cardTransactionInProgress(String pumpNo, long processAmount);
}

