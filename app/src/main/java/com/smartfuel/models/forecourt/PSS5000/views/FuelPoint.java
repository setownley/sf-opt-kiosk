package com.smartfuel.models.forecourt.PSS5000.views;

import java.util.ArrayList;

public class FuelPoint {
    ArrayList<GradePrice> GradePrices;

    String Id;

    String State;

    public ArrayList<GradePrice> getGradePrices() {
        return this.GradePrices;
    }

    public String getId() {
        return this.Id;
    }

    public String getState() {
        return this.State;
    }

    public void setGradePrices(ArrayList<GradePrice> paramArrayList) {
        this.GradePrices = paramArrayList;
    }

    public void setId(String paramString) {
        this.Id = paramString;
    }

    public void setState(String paramString) {
        this.State = paramString;
    }
}
