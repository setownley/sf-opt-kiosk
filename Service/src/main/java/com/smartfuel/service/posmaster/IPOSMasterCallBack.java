package com.smartfuel.service.posmaster;

public interface IPOSMasterCallBack<T> {
    void onComplete(POSMasterAPIResponse<T> result);
}
