package com.smartfuel.service.models.kiosk.response;

public class BaseResponse {
    private String message;

    private boolean success;

    public String getMessage() {
        return this.message;
    }

    public boolean isSuccess() {
        return this.success;
    }

    public void setMessage(String paramString) {
        this.message = paramString;
    }

    public void setSuccess(boolean paramBoolean) {
        this.success = paramBoolean;
    }
}
