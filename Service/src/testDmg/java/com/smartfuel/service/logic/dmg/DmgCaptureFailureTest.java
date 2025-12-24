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

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgCaptureFailureTest {

    @Test
    public void capture_failure_setsStateAndPreservesToken() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");
        when(secure.decryptString("dmg.token.preSid")).thenReturn("tok");

        long trxId = 100L;
        DmgPayment rec = new DmgPayment();
        rec.setTransactionId(trxId);
        rec.setServiceId("preSid");
        rec.setPoiTxnId("POI-AAA");
        rec.setPoiTxnTs("2023-08-12T12:00:00Z");
        when(dmgRepo.getByTransactionId(trxId)).thenReturn(rec);
        when(dmgRepo.upsert(any(DmgPayment.class))).thenReturn(1L);

        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            PaymentResponse pr = Mockito.mock(PaymentResponse.class);
            Response r = Mockito.mock(Response.class);
            when(r.getResult()).thenReturn(ResponseResult.Failure);
            when(r.getAdditionalResponse()).thenReturn("Capture Declined");
            when(pr.getResponse()).thenReturn(r);

            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getPaymentResponse()).thenReturn(pr);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            DmgPreauthManager mgr = new DmgPreauthManager(null, repo, events, secure, dmgRepo, cmd -> cmd.run());
            mgr.captureByTransaction(trxId, 500L);

            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeast(1)).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("CAPTURE_FAILED", last.getState());
            verify(secure, never()).deleteEncrypted("dmg.token.preSid");
        }
    }
}

