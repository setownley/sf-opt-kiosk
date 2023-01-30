package com.smartfuel.models.kiosk;

public class TransactionRequest {
    public String accountId;

    public String accountType;

    public String applicationId;

    public float authorisedAmount;

    public int authorizationID;

    public String cardSignature;

    public String cvm;

    public float finalAmount;

    public FuelTransaction fuelTransaction;

    public float gstAmount;

    public String hostResponse;

    public String kioskId;

    public int panSeqNo;

    public String processor;

    public int responseCode;

    public int stan;

    public int status;

    public String storeId;

    public int terminalId;

    public int terminalTransactionId;

    public String transactionDateTime;

    public int type;

    public String userId;

    public String vehicleOdometer;

    public String vehicleRegistration;

    public String getAccountId() {
        return this.accountId;
    }

    public String getAccountType() {
        return this.accountType;
    }

    public String getApplicationId() {
        return this.applicationId;
    }

    public float getAuthorisedAmount() {
        return this.authorisedAmount;
    }

    public int getAuthorizationID() {
        return this.authorizationID;
    }

    public String getCardSignature() {
        return this.cardSignature;
    }

    public String getCvm() {
        return this.cvm;
    }

    public float getFinalAmount() {
        return this.finalAmount;
    }

    public FuelTransaction getFuelTransaction() {
        return this.fuelTransaction;
    }

    public float getGstAmount() {
        return this.gstAmount;
    }

    public String getHostResponse() {
        return this.hostResponse;
    }

    public String getKioskId() {
        return this.kioskId;
    }

    public int getPanSeqNo() {
        return this.panSeqNo;
    }

    public String getProcessor() {
        return this.processor;
    }

    public int getResponseCode() {
        return this.responseCode;
    }

    public int getStan() {
        return this.stan;
    }

    public int getStatus() {
        return this.status;
    }

    public String getStoreId() {
        return this.storeId;
    }

    public int getTerminalId() {
        return this.terminalId;
    }

    public int getTerminalTransactionId() {
        return this.terminalTransactionId;
    }

    public String getTransactionDateTime() {
        return this.transactionDateTime;
    }

    public int getType() {
        return this.type;
    }

    public String getUserId() {
        return this.userId;
    }

    public String getVehicleOdometer() {
        return this.vehicleOdometer;
    }

    public String getVehicleRegistration() {
        return this.vehicleRegistration;
    }

    public void setAccountId(String paramString) {
        this.accountId = paramString;
    }

    public void setAccountType(String paramString) {
        this.accountType = paramString;
    }

    public void setApplicationId(String paramString) {
        this.applicationId = paramString;
    }

    public void setAuthorisedAmount(float paramFloat) {
        this.authorisedAmount = paramFloat;
    }

    public void setAuthorizationID(int paramInt) {
        this.authorizationID = paramInt;
    }

    public void setCardSignature(String paramString) {
        this.cardSignature = paramString;
    }

    public void setCvm(String paramString) {
        this.cvm = paramString;
    }

    public void setFinalAmount(float paramFloat) {
        this.finalAmount = paramFloat;
    }

    public void setFuelTransaction(FuelTransaction paramFuelTransaction) {
        this.fuelTransaction = paramFuelTransaction;
    }

    public void setGstAmount(float paramFloat) {
        this.gstAmount = paramFloat;
    }

    public void setHostResponse(String paramString) {
        this.hostResponse = paramString;
    }

    public void setKioskId(String paramString) {
        this.kioskId = paramString;
    }

    public void setPanSeqNo(int paramInt) {
        this.panSeqNo = paramInt;
    }

    public void setProcessor(String paramString) {
        this.processor = paramString;
    }

    public void setResponseCode(int paramInt) {
        this.responseCode = paramInt;
    }

    public void setStan(int paramInt) {
        this.stan = paramInt;
    }

    public void setStatus(int paramInt) {
        this.status = paramInt;
    }

    public void setStoreId(String paramString) {
        this.storeId = paramString;
    }

    public void setTerminalId(int paramInt) {
        this.terminalId = paramInt;
    }

    public void setTerminalTransactionId(int paramInt) {
        this.terminalTransactionId = paramInt;
    }

    public void setTransactionDateTime(String paramString) {
        this.transactionDateTime = paramString;
    }

    public void setType(int paramInt) {
        this.type = paramInt;
    }

    public void setUserId(String paramString) {
        this.userId = paramString;
    }

    public void setVehicleOdometer(String paramString) {
        this.vehicleOdometer = paramString;
    }

    public void setVehicleRegistration(String paramString) {
        this.vehicleRegistration = paramString;
    }

    public static class FuelTransaction {
        public float fuelAmount;

        public String fuelGradeId;

        public String fuelGradeName;

        public float fuelPrice;

        public float fuelVolume;

        public int pumpNumber;

        public int transactionSeqNumber;
    }
}
