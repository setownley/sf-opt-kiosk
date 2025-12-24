package com.smartfuel.service.models.transaction;

public class WhiteCardUser {
    String user;

    String vehicleOdometer;

    String vehicleRegistration;

    public String getUser() {
        return this.user;
    }

    public String getVehicleOdometer() {
        return this.vehicleOdometer;
    }

    public String getVehicleRegistration() {
        return this.vehicleRegistration.toUpperCase();
    }

    public void setUser(String paramString) {
        this.user = paramString;
    }

    public void setVehicleOdometer(String paramString) {
        this.vehicleOdometer = paramString;
    }

    public void setVehicleRegistration(String paramString) {
        this.vehicleRegistration = paramString;
    }
}
