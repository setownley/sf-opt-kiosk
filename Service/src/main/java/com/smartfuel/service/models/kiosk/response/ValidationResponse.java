package com.smartfuel.service.models.kiosk.response;

public class ValidationResponse extends BaseResponse {
    private String id;
    private String name;
    private String validateHash;
    private StoreResponse store;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getValidateHash() {
        return validateHash;
    }

    public void setValidateHash(String validateHash) {
        this.validateHash = validateHash;
    }

    public StoreResponse getStore() {
        return store;
    }

    public void setStore(StoreResponse store) {
        this.store = store;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }
}
