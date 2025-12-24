package com.smartfuel.service.logic.dmg;

import static org.mockito.Mockito.*;

import com.smartfuel.service.OPTService;
import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.sqlite.models.DmgPayment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgStartupRecoveryTest {

    // Subclass to expose the protected recovery method for testing
    public static class TestOptService extends OPTService {
        public void callRecovery() {
            runDmgStartupRecovery();
        }
    }

    @Test
    public void startupRecovery_invokesStatusLoop_forAllPendingOps() throws Exception {
        // Arrange repository with three pending operations: preauth, capture, reversal
        IDmgPaymentRepository repo = Mockito.mock(IDmgPaymentRepository.class);

        DmgPayment pre = new DmgPayment();
        pre.setOp("PREAUTH");
        pre.setState("IN_PROGRESS");
        pre.setServiceId("sid-pre");

        DmgPayment cap = new DmgPayment();
        cap.setOp("CAPTURE");
        cap.setState("IN_PROGRESS");
        cap.setCaptureServiceId("sid-cap");

        DmgPayment rev = new DmgPayment();
        rev.setOp("REVERSAL");
        rev.setState("IN_PROGRESS");
        rev.setReversalServiceId("sid-rev");

        when(repo.findByState("IN_PROGRESS")).thenReturn(Arrays.asList(pre, cap, rev));

        // Mock DMG manager and wire into service via reflection
        DmgPreauthManager mgr = Mockito.mock(DmgPreauthManager.class);
        TestOptService svc = new TestOptService();
        svc.dmgPaymentRepository = repo; // public field

        Field f = OPTService.class.getDeclaredField("dmgPreauthManager");
        f.setAccessible(true);
        f.set(svc, mgr);

        // Act
        svc.callRecovery();

        // Assert (threads are spawned; allow a brief timeout)
        verify(mgr, timeout(500)).startupAbortAndStatus("sid-pre", 18);
        verify(mgr, timeout(500)).startupAbortAndStatus("sid-cap", 18);
        verify(mgr, timeout(500)).startupAbortAndStatus("sid-rev", 18);
    }
}

