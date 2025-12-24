package com.smartfuel.service.logic.dmg;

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
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgTokenLifecycleTest {

    private DmgPreauthManager newMgr(OPTService ctx, IConfigurationRepository repo, com.smartfuel.service.IServiceEvents events, SecureConfigStore secure, IDmgPaymentRepository dmgRepo) {
        return new DmgPreauthManager(ctx, repo, events, secure, dmgRepo, r -> r.run());
    }

    private void stubCreds(SecureConfigStore secure) {
        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");
    }

    @Test
    public void preauth_success_storesToken() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);
        stubCreds(secure);

        String sid = "sid-preauth";
        DmgPayment rec = new DmgPayment();
        rec.setServiceId(sid);
        rec.setPumpNumber(3);
        when(dmgRepo.getByServiceId(sid)).thenReturn(rec);
        when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

        FusionClient client = Mockito.mock(FusionClient.class);
        try (MockedStatic<DmgFusionClientFactory> mocked = Mockito.mockStatic(DmgFusionClientFactory.class);
             MockedStatic<FirebaseCrashlytics> crash = Mockito.mockStatic(FirebaseCrashlytics.class)) {
            FirebaseCrashlytics crMock = Mockito.mock(FirebaseCrashlytics.class);
            crash.when(FirebaseCrashlytics::getInstance).thenReturn(crMock);
            mocked.when(() -> DmgFusionClientFactory.create(Mockito.any())).thenReturn(client);

            PaymentResponse pr = Mockito.mock(PaymentResponse.class, Mockito.RETURNS_DEEP_STUBS);
            Response r = Mockito.mock(Response.class);
            when(r.getResult()).thenReturn(ResponseResult.Success);
            when(pr.getResponse()).thenReturn(r);
            // Deep stub token chain
            when(pr.getPaymentResult().getPaymentInstrumentData().getCardData().getPaymentToken().getTokenValue()).thenReturn("tok-123");

            TransactionStatusResponse ts = Mockito.mock(TransactionStatusResponse.class, Mockito.RETURNS_DEEP_STUBS);
            when(ts.getRepeatedMessageResponse().getRepeatedResponseMessageBody().getPaymentResponse()).thenReturn(pr);

            SaleToPOIResponse s2pr = Mockito.mock(SaleToPOIResponse.class);
            when(s2pr.getTransactionStatusResponse()).thenReturn(ts);
            when(client.readMessage()).thenReturn((SaleToPOI) s2pr);

            DmgPreauthManager mgr = newMgr(optService, repo, events, secure, dmgRepo);
            mgr.transactionStatusLoop(sid);

            // Verify token persisted
            verify(secure, atLeastOnce()).storeEncrypted(eq("dmg.token." + sid), eq("tok-123"));
        }
    }

    @Test
    public void capture_success_deletesTokenForPreauthServiceId() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);
        stubCreds(secure);

        String preSid = "sid-pre";
        String capSid = "sid-cap";
        DmgPayment rec = new DmgPayment();
        rec.setServiceId(preSid);
        rec.setCaptureServiceId(capSid);
        when(dmgRepo.getByCaptureServiceId(capSid)).thenReturn(rec);
        when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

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

            DmgPreauthManager mgr = newMgr(optService, repo, events, secure, dmgRepo);
            mgr.transactionStatusLoop(capSid);

            verify(secure, atLeastOnce()).deleteEncrypted(eq("dmg.token." + preSid));
        }
    }

    @Test
    public void void_success_deletesTokenForPreauthServiceId() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);
        stubCreds(secure);

        String preSid = "sid-pre2";
        String voidSid = "sid-void";
        DmgPayment rec = new DmgPayment();
        rec.setServiceId(preSid);
        rec.setReversalServiceId(voidSid);
        when(dmgRepo.getByReversalServiceId(voidSid)).thenReturn(rec);
        when(dmgRepo.upsert(Mockito.any(DmgPayment.class))).thenReturn(1L);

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

            DmgPreauthManager mgr = newMgr(optService, repo, events, secure, dmgRepo);
            mgr.transactionStatusLoop(voidSid);

            verify(secure, atLeastOnce()).deleteEncrypted(eq("dmg.token." + preSid));
        }
    }
}

