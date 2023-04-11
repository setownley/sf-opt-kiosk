package com.smartfuel.models.forecourt.postec.response;

import com.smartfuel.enums.NetworkMessageType;

public class HoseGradeTankAssocResponse extends BaseResponse{
    private String dispenserNumber;
    private int hoseNumber;
    private String gradeNumber;
    public HoseGradeTankAssocResponse(String response) {
        super(response, NetworkMessageType.TCP);
        super.read();
        this.dispenserNumber = super.responseData[5];
        this.hoseNumber = Integer.parseInt(super.responseData[6]);
        this.gradeNumber = super.responseData[7];
    }

    public String getDispenserNumber() {
        return dispenserNumber;
    }

    public int getHoseNumber() {
        return hoseNumber;
    }

    public String getGradeNumber() {
        return gradeNumber;
    }
}
