package com.smartfuel.models.forecourt.postec;

public class GradePriceRequest extends baseRequest {
    private char[] gradeNumber = new char[2];
    private char[] cashCreditFlag = new char[1];
    private char[] priceType = new char[1];
    public GradePriceRequest(String nodeNumber, String requestNumber,String GradeNumber){
        super.setNodeNumber(nodeNumber.toCharArray());
        super.setRequestNumber(requestNumber.toCharArray());
        super.setParameterCount("03".toCharArray());
        this.gradeNumber = GradeNumber.toCharArray();
        this.priceType = "0".toCharArray();
        this.cashCreditFlag = "0".toCharArray();
        super.setFunctionName("Req_Grade_Prices".toCharArray());
    }
    @Override
    public String toString(){
        StringBuilder returnValue = new StringBuilder();
        returnValue.append(super.getNodeNumber());
        returnValue.append(" ");
        returnValue.append(super.getRequestNumber());
        returnValue.append(" ");
        returnValue.append(super.getParameterCount());
        returnValue.append(" ");
        returnValue.append(this.gradeNumber);
        returnValue.append(" ");
        returnValue.append(this.cashCreditFlag);
        returnValue.append(" ");
        returnValue.append(this.priceType);
        returnValue.append(" ");
        returnValue.append(super.getFunctionName());
        returnValue.append(super.generateMessageCheckSum(returnValue.toString()));
        returnValue.append("\r\n");
        return returnValue.toString();
    }
}
