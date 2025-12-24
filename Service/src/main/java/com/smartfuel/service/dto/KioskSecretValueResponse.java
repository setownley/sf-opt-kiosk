package com.smartfuel.service.dto;

import com.smartfuel.service.models.kiosk.response.BaseResponse;

public class KioskSecretValueResponse extends BaseResponse {
    private String value;

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}

