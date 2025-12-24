package com.smartfuel.service.repository;

import com.smartfuel.service.sqlite.models.DmgPayment;

import java.util.List;

public interface IDmgPaymentRepository {
    DmgPayment getByServiceId(String serviceId);
    DmgPayment getByCaptureServiceId(String serviceId);
    DmgPayment getByReversalServiceId(String serviceId);
    DmgPayment getByTransactionId(long transactionId);
    long upsert(DmgPayment rec);
    void linkTransaction(String serviceId, long transactionId);
    List<DmgPayment> findByState(String state);
    DmgPayment latestByState(String state);
}

