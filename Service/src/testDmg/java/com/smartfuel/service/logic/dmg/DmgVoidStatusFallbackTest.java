package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import au.com.dmg.fusion.SaleToPOI;
import au.com.dmg.fusion.client.FusionClient;
import au.com.dmg.fusion.response.Response;
import au.com.dmg.fusion.response.ResponseResult;
import au.com.dmg.fusion.response.SaleToPOIResponse;
import au.com.dmg.fusion.response.TransactionStatusResponse;
import au.com.dmg.fusion.response.paymentresponse.PaymentResponse;

import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.smartfuel.service.OPTService;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.security.SecureConfigStore;
import com.smartfuel.service.sqlite.models.DmgPayment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgVoidStatusFallbackTest {

    private DmgPreauthManager newMgr(OPTService ctx, IConfigurationRepository repo, com.smartfuel.service.IServiceEvents events, SecureConfigStore secure, IDmgPaymentRepository dmgRepo) {
        return new DmgPreauthManager(ctx, repo, events, secure, dmgRepo, r -> r.run());
    }

    @Test
    public void voidStatus_success_updatesRepoAndCallsComplete() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");

        String preSid = "pre-2";
        String revSid = "rev-1";
        DmgPayment rec = new DmgPayment();
        rec.setServiceId(preSid);
        rec.setReversalServiceId(revSid);
        rec.setTransactionId(84L);
        when(dmgRepo.getByServiceId(revSid)).thenReturn(null);
        when(dmgRepo.getByReversalServiceId(revSid)).thenReturn(rec);

        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            PaymentResponse pr = Mockito.mock(PaymentResponse.class);
            Response r = Mockito.mock(Response.class);
            when(r.getResult()).thenReturn(ResponseResult.Success);
            when(pr.getResponse()).thenReturn(r);

            TransactionStatusResponse ts = Mockito.mock(TransactionStatusResponse.class, Mockito.RETURNS_DEEP_STUBS);
            when(ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody().getPaymentResponse()).thenReturn(pr);
            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getTransactionStatusResponse()).thenReturn(ts);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

            DmgPreauthManager mgr = newMgr(optService, repo, events, secure, dmgRepo);
            mgr.transactionStatusLoop(revSid);

            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeast(1)).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("REVERSED", last.getState());
            verify(optService, atLeastOnce()).onDmgVoidComplete(84L);
        }
    }

    @Test
    public void voidStatus_failure_updatesRepoAndCallsFailed() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");

        String revSid = "rev-DECL";
        DmgPayment rec = new DmgPayment();
        rec.setReversalServiceId(revSid);
        rec.setTransactionId(91L);
        when(dmgRepo.getByServiceId(revSid)).thenReturn(null);
        when(dmgRepo.getByReversalServiceId(revSid)).thenReturn(rec);

        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            TransactionStatusResponse ts = Mockito.mock(TransactionStatusResponse.class);
            Response resp = Mockito.mock(Response.class);
            when(resp.getAdditionalResponse()).thenReturn("Void status declined");
            when(ts.getResponse()).thenReturn(resp);
            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getTransactionStatusResponse()).thenReturn(ts);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

            DmgPreauthManager mgr = newMgr(optService, repo, events, secure, dmgRepo);
            mgr.transactionStatusLoop(revSid);

            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeast(1)).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("REVERSAL_FAILED", last.getState());
            verify(optService, atLeastOnce()).onDmgVoidFailed(91L, "Void status declined");
        }
    }
}

