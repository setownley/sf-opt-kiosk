package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;

import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.security.SecureConfigStore;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Method;

import au.com.dmg.fusion.request.paymentrequest.PaymentRequest;
import au.com.dmg.fusion.request.paymentrequest.PaymentTransaction;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgProductLabelTest {

    private Object tryCall(Object target, String name) {
        try {
            Method m = target.getClass().getMethod(name);
            return m.invoke(target);
        } catch (Throwable ignored) { return null; }
    }

    @Test
    public void buildFirstReservationRequest_usesPOSMasterLabel() {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        // POSMaster product description for FG_05 (used for both ProductCode and ProductLabel)
        Mockito.when(repo.getConfigurationByName("FG_05")).thenReturn(
                new com.smartfuel.service.sqlite.models.Configuration("FG_05", "Premium 98")
        );
        // DMG fuel code for CustomFields
        Mockito.when(secure.decryptString("dmg.fuelcode.FG_05")).thenReturn("7");

        DmgPreauthManager mgr = new DmgPreauthManager(null, repo, events, secure, dmgRepo);
        PaymentRequest req = mgr.buildFirstReservationRequest(100L, "05");
        assertNotNull(req);
        PaymentTransaction pt = req.getPaymentTransaction();
        assertNotNull(pt);

        java.util.List<?> items = null;
        for (Method mth : pt.getClass().getMethods()) {
            if (mth.getParameterTypes().length == 0 && java.util.List.class.isAssignableFrom(mth.getReturnType())) {
                try { items = (java.util.List<?>) mth.invoke(pt); break; } catch (Throwable ignored) {}
            }
        }
        assertNotNull("SaleItems list was not found", items);
        assertTrue("No SaleItems present", items.size() > 0);
        Object item = items.get(0);

        Object productCode = tryCall(item, "getProductCode");
        Object productLabel = tryCall(item, "getProductLabel");

        // Both ProductCode and ProductLabel should be "Premium 98" from FG_05 config
        assertEquals("Premium 98", productCode);
        assertEquals("Premium 98", productLabel);
    }
}

