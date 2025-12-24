package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import au.com.dmg.fusion.SaleToPOI;
import au.com.dmg.fusion.client.FusionClient;
import au.com.dmg.fusion.response.SaleToPOIResponse;
import au.com.dmg.fusion.response.Response;
import au.com.dmg.fusion.response.ResponseResult;
import au.com.dmg.fusion.response.paymentresponse.PaymentResponse;

import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.security.SecureConfigStore;
import com.smartfuel.service.sqlite.models.DmgPayment;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.smartfuel.service.logic.dmg.DmgCredentials;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgCaptureVoidFlowTest {

    private DmgPreauthManager newMgr(IConfigurationRepository repo, IServiceEvents events, SecureConfigStore secure, IDmgPaymentRepository dmgRepo) {
        return new DmgPreauthManager(null, repo, events, secure, dmgRepo, r -> r.run());
    }

    @Test
    public void captureByTransaction_success_updatesRepoAndClearsToken() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        // Credentials + token
        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");
        when(secure.decryptString("dmg.token.preSid")).thenReturn("tok");

        // Existing preauth record linked to transaction
        long trxId = 42L;
        DmgPayment rec = new DmgPayment();
        rec.setTransactionId(trxId);
        rec.setServiceId("preSid");
        rec.setPoiTxnId("POI-AAA");
        rec.setPoiTxnTs("2023-08-12T12:00:00Z");
        when(dmgRepo.getByTransactionId(trxId)).thenReturn(rec);

        // Mock Fusion client and static factory
        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            // Build a PaymentResponse -> Response(Success)
            PaymentResponse pr = Mockito.mock(PaymentResponse.class);
            Response r = Mockito.mock(Response.class);
            when(r.getResult()).thenReturn(ResponseResult.Success);
            when(pr.getResponse()).thenReturn(r);

            // Wrap into a SaleToPOIResponse and return it (as SaleToPOI) from client
            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getPaymentResponse()).thenReturn(pr);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            // Synchronous executor → call completes inline; stub upsert to succeed
            when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

            long finalAmt = 1234L;
            DmgPreauthManager mgr = newMgr(repo, events, secure, dmgRepo);
            mgr.captureByTransaction(trxId, finalAmt);

            // Verify repo final state and token cleanup
            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeast(1)).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("CAPTURED", last.getState());
            assertEquals(Long.valueOf(finalAmt), last.getFinalAmount());
            verify(secure, atLeastOnce()).deleteEncrypted("dmg.token.preSid");
        }
    }

    @Test
    public void voidByTransaction_success_updatesRepoAndClearsToken() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");
        when(secure.decryptString("dmg.token.preSid")).thenReturn("tok");

        long trxId = 43L;
        DmgPayment rec = new DmgPayment();
        rec.setTransactionId(trxId);
        rec.setServiceId("preSid");
        rec.setPoiTxnId("POI-AAA");
        rec.setPoiTxnTs("2023-08-12T12:00:00Z");
        when(dmgRepo.getByTransactionId(trxId)).thenReturn(rec);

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

            // Wrap into a SaleToPOIResponse and return it (as SaleToPOI) from client
            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getPaymentResponse()).thenReturn(pr);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            // Synchronous executor -> call completes inline; stub upsert to succeed
            when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

            // Use a spy manager; stub reflective builder to avoid SDK coupling flakiness
            DmgPreauthManager real = new DmgPreauthManager(null, repo, events, secure, dmgRepo, cmd -> cmd.run());
            DmgPreauthManager mgr = Mockito.spy(real);
            // Return an instance of the real ReversalRequest type so reflection-based client.sendMessage(...) succeeds
            Class<?> revClass = Class.forName("au.com.dmg.fusion.request.reversalrequest.ReversalRequest");
            Object revReq = Mockito.mock(revClass);
            Mockito.doReturn(revReq)
                    .when(mgr)
                    .buildReversalRequestReflective(Mockito.any(DmgCredentials.class), Mockito.anyString(), Mockito.anyString(), Mockito.anyString());

            mgr.voidByTransaction(trxId);

            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeast(1)).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("REVERSED", last.getState());
            assertNotNull(last.getCompletedAt());
            verify(secure, atLeastOnce()).deleteEncrypted("dmg.token.preSid");
        }
    }
}

