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
import au.com.dmg.fusion.data.ErrorCondition;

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
public class DmgStatusHistoryFallbackTest {

    private DmgPreauthManager newMgr(OPTService ctx, IConfigurationRepository repo, com.smartfuel.service.IServiceEvents events, SecureConfigStore secure, IDmgPaymentRepository dmgRepo) {
        return new DmgPreauthManager(ctx, repo, events, secure, dmgRepo, r -> r.run());
    }

    @Test
    public void timeoutThenHistory_success_marksAuthorized() throws Exception {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        com.smartfuel.service.IServiceEvents events = Mockito.mock(com.smartfuel.service.IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);
        OPTService optService = Mockito.mock(OPTService.class);

        when(secure.decryptString("dmg.sale_id")).thenReturn("SALE01");
        when(secure.decryptString("dmg.poi_id")).thenReturn("POI01");
        when(secure.decryptString("dmg.kek")).thenReturn("kek");

        String sid = "sid-timeout";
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

            // 1) In-loop status: explicit InProgress to consume attempts then hit timeout path
            TransactionStatusResponse ts1 = Mockito.mock(TransactionStatusResponse.class, Mockito.RETURNS_DEEP_STUBS);
            Response r1 = Mockito.mock(Response.class);
            when(ts1.getResponse()).thenReturn(r1);
            // Use enum via fully qualified or static import; here we reuse ResponseResult and ErrorCondition via deep stubs
            when(ts1.getResponse().getErrorCondition()).thenReturn(ErrorCondition.InProgress);
            SaleToPOIResponse s2prFirst = Mockito.mock(SaleToPOIResponse.class);
            when(s2prFirst.getTransactionStatusResponse()).thenReturn(ts1);

            // 2) Fallback history status: repeated PaymentResponse(success) and header ServiceID=sid
            TransactionStatusResponse ts2 = Mockito.mock(TransactionStatusResponse.class, Mockito.RETURNS_DEEP_STUBS);
            PaymentResponse pr2 = Mockito.mock(PaymentResponse.class);
            Response r2 = Mockito.mock(Response.class);
            when(r2.getResult()).thenReturn(ResponseResult.Success);
            when(pr2.getResponse()).thenReturn(r2);
            when(ts2.getRepeatedMessageResponse().getRepeatedResponseMessageBody().getPaymentResponse()).thenReturn(pr2);
            // ServiceID of the repeated message corresponds to our sid
            when(ts2.getRepeatedMessageResponse().getMessageHeader().getServiceID()).thenReturn(sid);

            SaleToPOIResponse s2prSecond = Mockito.mock(SaleToPOIResponse.class);
            when(s2prSecond.getTransactionStatusResponse()).thenReturn(ts2);

            when(client.readMessage()).thenReturn((SaleToPOI) s2prFirst, (SaleToPOI) s2prSecond);

            DmgPreauthManager mgr = newMgr(optService, repo, events, secure, dmgRepo);
            // One attempt -> timeout path triggers, then history check resolves
            mgr.transactionStatusLoop(sid, 1);

            // Repo state updated to AUTHORIZED by history check
            ArgumentCaptor<DmgPayment> cap = ArgumentCaptor.forClass(DmgPayment.class);
            verify(dmgRepo, atLeast(1)).upsert(cap.capture());
            DmgPayment last = cap.getValue();
            assertEquals("AUTHORIZED", last.getState());

            // Callback to OPTService on approval via history
            verify(optService, atLeastOnce()).onDmgPreauthApproved(eq(sid), eq("3"), anyLong(), nullable(String.class), nullable(com.smartfuel.service.models.transaction.DmgCardAcquirerData.class));
        }
    }
}

