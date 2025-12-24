package com.smartfuel.service.models.posmaster;

public class Order {
    public String getTerminalTransactionId() {
        return terminalTransactionId;
    }

    public void setTerminalTransactionId(String terminalTransactionId) {
        this.terminalTransactionId = terminalTransactionId;
    }

    public String getTransactionDate() {
        return transactionDate;
    }

    public void setTransactionDate(String transactionDate) {
        this.transactionDate = transactionDate;
    }

    public String getAmount() {
        return amount;
    }

    public void setAmount(String amount) {
        this.amount = amount;
    }

    public String getDiscount() {
        return discount;
    }

    public void setDiscount(String discount) {
        this.discount = discount;
    }

    public String getTerminalId() {
        return terminalId;
    }

    public void setTerminalId(String terminalId) {
        this.terminalId = terminalId;
    }

    public String getPaymentType() {
        return paymentType;
    }

    public void setPaymentType(String paymentType) {
        this.paymentType = paymentType;
    }
    @Override
    public String toString(){
        return terminalTransactionId + "," + transactionDate + "," + amount + "," + discount + "," + terminalId + "," + paymentType;
    }
    private String terminalTransactionId;
    private String transactionDate;
    private String amount;
    private String discount;
    private String terminalId;
    private String paymentType;
}

