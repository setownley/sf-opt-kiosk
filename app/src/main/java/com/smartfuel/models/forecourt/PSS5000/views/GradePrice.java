package com.smartfuel.models.forecourt.PSS5000.views;

public class GradePrice {
    String Id;

    String Label;

    String Name;

    Float Price;
    String PriceGroupId;

    public String getId() {
        return this.Id;
    }

    public String getLabel() {
        return this.Label;
    }

    public String getName() {
        return this.Name;
    }

    public Float getPrice() {
        return this.Price;
    }
public String getPriceGroupId(){return this.PriceGroupId;}
    public void setId(String paramString) {
        this.Id = paramString;
    }

    public void setLabel(String paramString) {
        this.Label = paramString;
    }

    public void setName(String paramString) {
        this.Name = paramString;
    }

    public void setPrice(Float paramFloat) {
        this.Price = paramFloat;
    }
    public void setPriceGroupId(String priceGroupId){
        this.PriceGroupId = priceGroupId;
    }
}
