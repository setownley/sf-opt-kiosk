package com.smartfuel.models.forecourt.postec.response;

import com.smartfuel.enums.NetworkMessageType;

/*
01 006 0123 04 2000 04 S Confirm_Transaction
 01 = client node number
 006 = request number
 0123 = sequence number
 04 = number of parameters
 2000 = socket success code (2) + PCC success code (000)
 04 = Dispenser number
 S = Transaction type
 */
public class ConfirmTransactionResponse extends BaseResponse{
    private int dispenserNumber;
    private char transactionType;

    public ConfirmTransactionResponse(String response) throws RuntimeException{
        super(response, NetworkMessageType.TCP);
        super.read();
        this.dispenserNumber = Integer.parseInt(super.responseData[5]);
        this.transactionType = super.responseData[6].toCharArray()[0];
    }

    public int getDispenserNumber() {
        return dispenserNumber;
    }

    public char getTransactionType() {
        return transactionType;
    }
}
