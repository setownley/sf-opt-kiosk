package com.smartfuel.models.forecourt.postec.response;

import com.smartfuel.enums.NetworkMessageType;

/*
01 008 0123 03 2000 04 Save_Transaction
 01 = client node number
 008 = request number
 0123 = sequence number
 03 = number of parameters
 2000 = socket success code (2) + PCC success code (000)
 04 = Dispenser number
 */
public class SaveTransactionResponse extends BaseResponse{
private int dispenserNumber;
    public SaveTransactionResponse(String response){
        super(response, NetworkMessageType.TCP);
        super.read();
        this.dispenserNumber = Integer.parseInt(super.responseData[5]);
    }

    public int getDispenserNumber() {
        return dispenserNumber;
    }
}
