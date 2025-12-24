package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import au.com.dmg.fusion.SaleToPOI;
import au.com.dmg.fusion.client.FusionClient;
import au.com.dmg.fusion.response.SaleToPOIResponse;
import au.com.dmg.fusion.response.Response;
import au.com.dmg.fusion.response.ResponseResult;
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
public class DmgStatusFallbackTest {

    private DmgPreauthManager newMgr(OPTService ctx, IConfigurationRepository repo, com.smartfuel.service.IServiceEvents events, SecureConfigStore secure, IDmgPaymentRepository dmgRepo) {
        return new DmgPreauthManager(ctx, repo, events, secure, dmgRepo, r -> r.run());
    }

    @Test
    public void transactionStatus_success_updatesRepoAndCallsApproved() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");

        // Existing preauth record for this serviceId
        String sid = "sid-123";
        DmgPayment rec = new DmgPayment();
        rec.setServiceId(sid);
        rec.setPumpNumber(5);
        when(dmgRepo.getByServiceId(sid)).thenReturn(rec);

        // Mock Fusion client and static factory
        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            // Build TransactionStatusResponse with nested PaymentResponse -> Response(Success)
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
            mgr.transactionStatusLoop(sid);

            // Repo state updated to AUTHORIZED
            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeast(1)).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("AUTHORIZED", last.getState());

            // Callback to OPTService on approval
            verify(optService, atLeastOnce()).onDmgPreauthApproved(eq(sid), eq("5"), anyLong(), nullable(String.class), nullable(com.smartfuel.service.models.transaction.DmgCardAcquirerData.class));
        }
    }

    @Test
    public void transactionStatus_declined_updatesRepoAndCallsDeclined() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");

        String sid = "sid-DECL";
        DmgPayment rec = new DmgPayment();
        rec.setServiceId(sid);
        rec.setPumpNumber(7);
        when(dmgRepo.getByServiceId(sid)).thenReturn(rec);

        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            TransactionStatusResponse ts = Mockito.mock(TransactionStatusResponse.class);
            Response resp = Mockito.mock(Response.class);
            when(resp.getAdditionalResponse()).thenReturn("Declined for status");
            when(ts.getResponse()).thenReturn(resp);

            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getTransactionStatusResponse()).thenReturn(ts);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

            DmgPreauthManager mgr = newMgr(optService, repo, events, secure, dmgRepo);
            mgr.transactionStatusLoop(sid);

            // Repo state updated to DECLINED
            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeast(1)).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("DECLINED", last.getState());

            // Decline callback via serviceEvents
            verify(events, atLeastOnce()).cardTransactionDeclined(eq("Declined for status"), anyString());
        }
    }
}

