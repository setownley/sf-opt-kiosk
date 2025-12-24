package com.smartfuel.service.models.transaction;

public class DmgCardAcquirerData {
    private String cardSignature;      // Masked PAN
    private String panSeqNumber;       // PAN sequence number
    private String cvm;                // "PIN" or "NONE"
    private String cardExpiryDate;     // YYMM or similar
    private String aid;                // EMV AID
    private String applicationLabel;   // EMV app label
    private Integer atc;               // EMV ATC

    private String authorisationId;    // Auth code / approval code
    private String tid;                // Terminal ID

    // Preserve leading zeros from acquirer response (canonical string values)
    private String stanStr;            // STAN as provided by acquirer
    private String rrnStr;             // RRN as provided by acquirer

    // Optional numeric forms for legacy code paths
    private Integer stan;              // STAN (numeric)
    private Integer rrn;               // RRN (numeric)

    private String responseCode;       // Host response code
    private String hostResponse;       // Host response text/message

    public String getCardSignature() { return cardSignature; }
    public void setCardSignature(String cardSignature) { this.cardSignature = cardSignature; }

    public String getPanSeqNumber() { return panSeqNumber; }
    public void setPanSeqNumber(String panSeqNumber) { this.panSeqNumber = panSeqNumber; }

    public String getCvm() { return cvm; }
    public void setCvm(String cvm) { this.cvm = cvm; }

    public String getCardExpiryDate() { return cardExpiryDate; }
    public void setCardExpiryDate(String cardExpiryDate) { this.cardExpiryDate = cardExpiryDate; }

    public String getAid() { return aid; }
    public void setAid(String aid) { this.aid = aid; }

    public String getApplicationLabel() { return applicationLabel; }
    public void setApplicationLabel(String applicationLabel) { this.applicationLabel = applicationLabel; }

    public Integer getAtc() { return atc; }
    public void setAtc(Integer atc) { this.atc = atc; }

    public String getAuthorisationId() { return authorisationId; }
    public void setAuthorisationId(String authorisationId) { this.authorisationId = authorisationId; }

    public String getTid() { return tid; }
    public void setTid(String tid) { this.tid = tid; }

    public String getStanStr() { return stanStr; }
    public void setStanStr(String stanStr) { this.stanStr = stanStr; }

    public String getRrnStr() { return rrnStr; }
    public void setRrnStr(String rrnStr) { this.rrnStr = rrnStr; }

    public Integer getStan() { return stan; }
    public void setStan(Integer stan) { this.stan = stan; }

    public Integer getRrn() { return rrn; }
    public void setRrn(Integer rrn) { this.rrn = rrn; }

    public String getResponseCode() { return responseCode; }
    public void setResponseCode(String responseCode) { this.responseCode = responseCode; }

    public String getHostResponse() { return hostResponse; }
    public void setHostResponse(String hostResponse) { this.hostResponse = hostResponse; }
}

