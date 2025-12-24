package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import au.com.dmg.fusion.SaleToPOI;
import au.com.dmg.fusion.client.FusionClient;
import au.com.dmg.fusion.response.SaleToPOIResponse;
import au.com.dmg.fusion.response.TransactionStatusResponse;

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
public class DmgMalformedStatusTest {

    private DmgPreauthManager newMgr(OPTService ctx, IConfigurationRepository repo, com.smartfuel.service.IServiceEvents events, SecureConfigStore secure, IDmgPaymentRepository dmgRepo) {
        return new DmgPreauthManager(ctx, repo, events, secure, dmgRepo, r -> r.run());
    }

    @Test
    public void transactionStatus_malformedBody_treatedAsDeclined_preauth() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");

        String sid = "sid-bad";
        DmgPayment rec = new DmgPayment();
        rec.setServiceId(sid);
        rec.setPumpNumber(2);
        when(dmgRepo.getByServiceId(sid)).thenReturn(rec);
        when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            // Build TransactionStatusResponse where repeated body exists but PaymentResponse is null; Response also null
            TransactionStatusResponse ts = Mockito.mock(TransactionStatusResponse.class, Mockito.RETURNS_DEEP_STUBS);
            when(ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody().getPaymentResponse()).thenReturn(null);
            when(ts.getResponse()).thenReturn(null);

            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getTransactionStatusResponse()).thenReturn(ts);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            DmgPreauthManager mgr = newMgr(optService, repo, events, secure, dmgRepo);
            mgr.transactionStatusLoop(sid);

            // Repo state updated to DECLINED
            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeastOnce()).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("DECLINED", last.getState());

            // Decline callback via serviceEvents
            verify(events, atLeastOnce()).cardTransactionDeclined(eq("Declined"), anyString());
        }
    }
}

