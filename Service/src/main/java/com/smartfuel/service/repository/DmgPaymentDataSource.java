package com.smartfuel.service.repository;

import androidx.annotation.Nullable;

import com.smartfuel.service.sqlite.dao.IDmgPayment;
import com.smartfuel.service.sqlite.models.DmgPayment;

import java.util.Collections;
import java.util.List;

public class DmgPaymentDataSource implements IDmgPaymentRepository {
    private final IDmgPayment dao;

    public DmgPaymentDataSource(IDmgPayment dao) {
        this.dao = dao;
    }

    @Override
    public @Nullable DmgPayment getByServiceId(String serviceId) {
        try { return dao.getByServiceId(serviceId); } catch (Exception e) { return null; }
    }

    @Override
    public @Nullable DmgPayment getByCaptureServiceId(String serviceId) {
        try { return dao.getByCaptureServiceId(serviceId); } catch (Exception e) { return null; }
    }

    @Override
    public @Nullable DmgPayment getByReversalServiceId(String serviceId) {
        try { return dao.getByReversalServiceId(serviceId); } catch (Exception e) { return null; }
    }

    @Override
    public @Nullable DmgPayment getByTransactionId(long transactionId) {
        try { return dao.getByTransactionId(transactionId); } catch (Exception e) { return null; }
    }

    @Override
    public long upsert(DmgPayment rec) {
        try { return dao.upsert(rec); } catch (Exception e) { return -1L; }
    }

    @Override
    public void linkTransaction(String serviceId, long transactionId) {
        try { dao.linkTransaction(serviceId, transactionId); } catch (Exception ignored) {}
    }

    @Override
    public List<DmgPayment> findByState(String state) {
        try { return dao.findByState(state); } catch (Exception e) { return Collections.emptyList(); }
    }

    @Override
    public DmgPayment latestByState(String state) {
        try { return dao.latestByState(state); } catch (Exception e) { return null; }
    }
}

