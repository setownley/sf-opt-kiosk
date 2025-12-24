package com.smartfuel.service.models.forecourt;

public class FuelTransaction {
    private int fuelPointId;
    private String fuelGradeId;
    private String SeqNumber;
    private String InfoMask;
    private long volume;
    private long moneyDue;
    private long price;

    public int getFuelPointId() {
        return fuelPointId;
    }

    public void setFuelPointId(int fuelPointId) {
        this.fuelPointId = fuelPointId;
    }

    public String getFuelGradeId() {
        return fuelGradeId;
    }

    public void setFuelGradeId(String fuelGradeId) {
        this.fuelGradeId = fuelGradeId;
    }

    public String getSeqNumber() {
        return SeqNumber;
    }

    public void setSeqNumber(String seqNumber) {
        SeqNumber = seqNumber;
    }

    public String getInfoMask() {
        return InfoMask;
    }

    public void setInfoMask(String infoMask) {
        InfoMask = infoMask;
    }

    public long getVolume() {
        return volume;
    }

    public void setVolume(long volume) {
        this.volume = volume;
    }

    public long getMoneyDue() {
        return moneyDue;
    }

    public void setMoneyDue(long moneyDue) {
        this.moneyDue = moneyDue;
    }

    public long getPrice() {
        return price;
    }

    public void setPrice(long price) {
        this.price = price;
    }
}
