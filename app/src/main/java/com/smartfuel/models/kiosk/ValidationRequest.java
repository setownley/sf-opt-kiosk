package com.smartfuel.models.kiosk;

import com.smartfuel.models.sqlite.Configuration;

import java.util.List;

public class ValidationRequest {
    public List<Configuration> configs;

    public String deviceID;

    public String id;

    public String validCode;
}
