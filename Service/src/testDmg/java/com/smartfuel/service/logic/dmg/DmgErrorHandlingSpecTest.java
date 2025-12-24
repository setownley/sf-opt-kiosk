package com.smartfuel.service.logic.dmg;

import static org.mockito.Mockito.*;

import au.com.dmg.fusion.SaleToPOI;
import au.com.dmg.fusion.client.FusionClient;
import au.com.dmg.fusion.exception.FusionException;
import au.com.dmg.fusion.response.SaleToPOIResponse;
import au.com.dmg.fusion.response.Response;
import au.com.dmg.fusion.response.ResponseResult;
import au.com.dmg.fusion.response.paymentresponse.PaymentResponse;
import au.com.dmg.fusion.data.ErrorCondition;

import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.security.SecureConfigStore;
import com.smartfuel.service.sqlite.models.DmgPayment;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.google.firebase.crashlytics.FirebaseCrashlytics;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgErrorHandlingSpecTest {

    @Test
    public void preauth_failureInProgress_switchesToStatusLoop() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");

        // Return a record for any serviceId looked up
        DmgPayment rec = new DmgPayment();
        when(dmgRepo.getByServiceId(anyString())).thenReturn(rec);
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
            when(r.getErrorCondition()).thenReturn(ErrorCondition.InProgress);
            when(pr.getResponse()).thenReturn(r);

            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getPaymentResponse()).thenReturn(pr);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            DmgPreauthManager real = new DmgPreauthManager(null, repo, events, secure, dmgRepo, cmd -> cmd.run());
            DmgPreauthManager mgr = Mockito.spy(real);
            doNothing().when(mgr).transactionStatusLoop(anyString());

            mgr.startPreauth("1", "01", 1000L);

            // Should switch to status reconciliation rather than marking declined immediately
            verify(mgr, times(1)).transactionStatusLoop(anyString());
            verify(events, never()).cardTransactionDeclined(anyString(), anyString());
        }
    }

    @Test
    public void preauth_fusionException_abortsWithNetworkError_thenStatus() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");

        // Return a record for any serviceId looked up
        DmgPayment rec = new DmgPayment();
        when(dmgRepo.getByServiceId(anyString())).thenReturn(rec);
        when(dmgRepo.upsert(any(DmgPayment.class))).thenReturn(1L);

        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            // Throw during read loop to trigger FusionException path
            when(client.readMessage()).thenThrow(new FusionException("net err"));

            DmgPreauthManager real = new DmgPreauthManager(null, repo, events, secure, dmgRepo, cmd -> cmd.run());
            DmgPreauthManager mgr = Mockito.spy(real);
            doNothing().when(mgr).transactionStatusLoop(anyString());
            doNothing().when(mgr).abortByServiceId(anyString(), anyString());

            mgr.startPreauth("1", "01", 1000L);

            // Must abort with Network Error, then go to status reconciliation
            verify(mgr, atLeastOnce()).abortByServiceId(anyString(), eq("Network Error"));
            verify(mgr, times(1)).transactionStatusLoop(anyString());
        }
    }
}

