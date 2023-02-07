package com.smartfuel.models.forecourt.PSS5000.views;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

public class GradePrices
{
    private int priceSetId;

    private ArrayList<String> priceGroupId;
    private ArrayList<GradePrice> gradePrices;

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
