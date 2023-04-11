package com.smartfuel.models.forecourt.postec.response;

import com.smartfuel.enums.NetworkMessageType;

public class DispenserInfoResponse extends BaseResponse{
    private int dispenserNumber;
    private int hoseCount;

    public DispenserInfoResponse(String response) {
        super(response, NetworkMessageType.TCP);
        super.read();
        this.dispenserNumber = Integer.parseInt(super.responseData[5]);
        this.hoseCount = Integer.parseInt(super.responseData[8]);
    }

    public int getDispenserNumber() {
        return dispenserNumber;
    }

    public int getHoseCount() {
        return hoseCount;
    }
}
