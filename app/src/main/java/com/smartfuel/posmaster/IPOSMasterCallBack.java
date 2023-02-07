package com.smartfuel.posmaster;

public interface IPOSMasterCallBack<T> {
    void onComplete(POSMasterAPIResponse<T> result);
}