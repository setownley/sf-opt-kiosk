package com.smartfuel.models.forecourt.postec;

import android.util.Log;

public class baseRequest {
    private char[] nodeNumber = new char[2];
    private char[] requestNumber = new char[3];
    private char[] parameterCount = new char[2];
    private char[] functionName = new char[32];

    public char[] getNodeNumber() {
        return nodeNumber;
    }

    public void setNodeNumber(char[] nodeNumber) {
        this.nodeNumber = nodeNumber;
    }

    public char[] getRequestNumber() {
        return requestNumber;
    }

    public void setRequestNumber(char[] requestNumber) {
        this.requestNumber = requestNumber;
    }

    public char[] getParameterCount() {
        return parameterCount;
    }

    public void setParameterCount(char[] parameterCount) {
        this.parameterCount = parameterCount;
    }

    public char[] getFunctionName() {
        return functionName;
    }

    public void setFunctionName(char[] functionName) {
        this.functionName = functionName;
    }
    public String generateMessageCheckSum(String message){
        //byte[] buf = message.getBytes(Charset.forName(StandardCharsets.US_ASCII.name()));
        byte[] buf = message.getBytes();
        int sum = 0;
        for(int i=0; i<buf.length; i++) {
            sum = sum + buf[i];
        }
        sum =  Math.floorMod(sum, 256); //sum%256;//
        sum =  sum%64; //3Fh ;sum<<63
        sum = sum + 48; //30h
        Log.i("generateMessageCheckSum", String.valueOf(sum)) ;
        return Character.toString((char)sum);

    }
}
