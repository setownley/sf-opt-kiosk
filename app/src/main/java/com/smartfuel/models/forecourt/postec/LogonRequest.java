package com.smartfuel.models.forecourt.postec;

public class LogonRequest extends baseRequest {
    private char[] appVersion = new char[7];
    private char[] clientVersion = new char[5];
    private char[] clientOption = new char[1];

    public LogonRequest(String nodeNumber
            , String requestNumber
            , String appVersion
            , String clientVersion){

        super.setNodeNumber(nodeNumber.toCharArray());
        super.setRequestNumber(requestNumber.toCharArray());
        super.setParameterCount("04".toCharArray());
        super.setFunctionName("Login_Client_Node".toCharArray());
        this.appVersion = appVersion.toCharArray();
        this.clientVersion = clientVersion.toCharArray();
        this.clientOption = "0".toCharArray();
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
        returnValue.append(this.appVersion);
        returnValue.append(" ");
        returnValue.append(this.clientVersion);
        returnValue.append(" ");
        returnValue.append(this.clientOption);
        returnValue.append(" ");
        returnValue.append(super.getFunctionName());
        returnValue.append(super.generateMessageCheckSum(returnValue.toString()));
        returnValue.append("\r\n");
        return returnValue.toString();
    }
}
