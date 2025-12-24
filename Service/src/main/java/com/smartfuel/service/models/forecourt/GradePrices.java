package com.smartfuel.service.models.forecourt;

import java.util.ArrayList;

public class GradePrices
{
    private int priceSetId;

    private ArrayList<String> priceGroupId;
    private ArrayList<GradePrice> gradePrices = new ArrayList<>();

    public ArrayList<String> getPriceGroupId() {
        return priceGroupId;
    }

    public void setPriceGroupId(ArrayList<String> priceGroupId) {
        this.priceGroupId = priceGroupId;
    }
    public int getPriceSetId() {
        return priceSetId;
    }

    public void setPriceSetId(int priceSetId) {
        this.priceSetId = priceSetId;
    }

    public ArrayList<GradePrice> getGradePrices() {
        return gradePrices;
    }

    public void setGradePrices(ArrayList<GradePrice> gradePrices) {
        this.gradePrices = gradePrices;
    }
}
