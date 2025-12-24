package com.smartfuel.service.sqlite.models;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(indices = {@Index(value = {"serviceId"}, unique = true)})
public class DmgPayment {
    @NonNull
    @PrimaryKey(autoGenerate = true)
    private long id;

    private Long transactionId; // link to Transaction.id when known

    private String serviceId;   // DMG ServiceID (unique per auth flow)

    private String poiTxnId;    // POITransactionID.TransactionID (required for reversal)
    private String poiTxnTs;    // POITransactionID.TimeStamp (required for reversal)

    private String saleTxnId;   // SaleTransactionID.TransactionID (optional, useful for audit)
    private String saleTxnTs;   // SaleTransactionID.TimeStamp

    private Long authorisedAmount; // cents
    private Integer pumpNumber;    // which pump this relates to

    private String op;          // PREAUTH/CAPTURE/REVERSAL (last op)
    private String state;       // app-defined state machine if needed

    private Long createdAt;     // epoch millis

    	// SF-39 / DMG: SaleReferenceID (UUID) linking preauth, completion, reversal
    	private String saleReferenceId;

    // RRN and STAN from pre-auth response (required for completion to avoid terminal RRN prompt)
    private String rrn;             // Retrieval Reference Number from PaymentAcquirerData
    private String stan;            // System Trace Audit Number from PaymentAcquirerData

    // New fields for completion/void ops
    private Long finalAmount;       // cents captured
    private String captureServiceId;   // ServiceID used for completion
    private String reversalServiceId;  // ServiceID used for preauth reversal
    private Long completedAt;         // epoch millis when captured/reversed

    // DMG native receipts (decoded XHTML from PaymentResponse.PaymentReceipt[])
    private String customerReceiptXhtml; // DocumentQualifier = SaleReceipt (Completion receipt - overwrites pre-auth)
    private String merchantReceiptXhtml; // DocumentQualifier = CashierReceipt (Completion receipt - overwrites pre-auth)
    private Boolean requiresSignature;   // RequiredSignatureFlag on CashierReceipt

    // Pre-auth receipts (stored separately so both can be included in email)
    private String customerReceiptXhtmlPreAuth; // DocumentQualifier = SaleReceipt from Pre-Auth response
    private String merchantReceiptXhtmlPreAuth; // DocumentQualifier = CashierReceipt from Pre-Auth response

    	public String getSaleReferenceId() { return saleReferenceId; }
    	public void setSaleReferenceId(String saleReferenceId) { this.saleReferenceId = saleReferenceId; }

    public String getRrn() { return rrn; }
    public void setRrn(String rrn) { this.rrn = rrn; }

    public String getStan() { return stan; }
    public void setStan(String stan) { this.stan = stan; }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public Long getTransactionId() { return transactionId; }
    public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }

    public String getServiceId() { return serviceId; }
    public void setServiceId(String serviceId) { this.serviceId = serviceId; }

    public String getPoiTxnId() { return poiTxnId; }
    public void setPoiTxnId(String poiTxnId) { this.poiTxnId = poiTxnId; }

    public String getPoiTxnTs() { return poiTxnTs; }
    public void setPoiTxnTs(String poiTxnTs) { this.poiTxnTs = poiTxnTs; }

    public String getSaleTxnId() { return saleTxnId; }
    public void setSaleTxnId(String saleTxnId) { this.saleTxnId = saleTxnId; }

    public String getSaleTxnTs() { return saleTxnTs; }
    public void setSaleTxnTs(String saleTxnTs) { this.saleTxnTs = saleTxnTs; }

    public Long getAuthorisedAmount() { return authorisedAmount; }
    public void setAuthorisedAmount(Long authorisedAmount) { this.authorisedAmount = authorisedAmount; }

    public Integer getPumpNumber() { return pumpNumber; }
    public void setPumpNumber(Integer pumpNumber) { this.pumpNumber = pumpNumber; }

    public String getOp() { return op; }
    public void setOp(String op) { this.op = op; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public Long getCreatedAt() { return createdAt; }
    public void setCreatedAt(Long createdAt) { this.createdAt = createdAt; }

    public Long getFinalAmount() { return finalAmount; }
    public void setFinalAmount(Long finalAmount) { this.finalAmount = finalAmount; }

    public String getCaptureServiceId() { return captureServiceId; }
    public void setCaptureServiceId(String captureServiceId) { this.captureServiceId = captureServiceId; }

    public String getReversalServiceId() { return reversalServiceId; }
    public void setReversalServiceId(String reversalServiceId) { this.reversalServiceId = reversalServiceId; }

    public Long getCompletedAt() { return completedAt; }
    public void setCompletedAt(Long completedAt) { this.completedAt = completedAt; }

    public String getCustomerReceiptXhtml() { return customerReceiptXhtml; }
    public void setCustomerReceiptXhtml(String customerReceiptXhtml) { this.customerReceiptXhtml = customerReceiptXhtml; }

    public String getMerchantReceiptXhtml() { return merchantReceiptXhtml; }
    public void setMerchantReceiptXhtml(String merchantReceiptXhtml) { this.merchantReceiptXhtml = merchantReceiptXhtml; }

    public Boolean getRequiresSignature() { return requiresSignature; }
    public void setRequiresSignature(Boolean requiresSignature) { this.requiresSignature = requiresSignature; }

    public String getCustomerReceiptXhtmlPreAuth() { return customerReceiptXhtmlPreAuth; }
    public void setCustomerReceiptXhtmlPreAuth(String customerReceiptXhtmlPreAuth) { this.customerReceiptXhtmlPreAuth = customerReceiptXhtmlPreAuth; }

    public String getMerchantReceiptXhtmlPreAuth() { return merchantReceiptXhtmlPreAuth; }
    public void setMerchantReceiptXhtmlPreAuth(String merchantReceiptXhtmlPreAuth) { this.merchantReceiptXhtmlPreAuth = merchantReceiptXhtmlPreAuth; }
}

