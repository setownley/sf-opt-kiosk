package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import android.app.Service;

import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.OPTService;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.repository.ITransactionRepository;
import com.smartfuel.service.security.SecureConfigStore;
import com.smartfuel.service.sqlite.models.FuelTransaction;
import com.smartfuel.service.sqlite.models.Transaction;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;

import au.com.dmg.fusion.data.UnitOfMeasure;
import au.com.dmg.fusion.request.paymentrequest.PaymentRequest;
import au.com.dmg.fusion.request.paymentrequest.PaymentTransaction;
import au.com.dmg.fusion.request.paymentrequest.SaleItem;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgCompletionBuildTest {

    private Object tryCallAny(Object target, String... names) {
        if (target == null) return null;
        for (String n : names) {
            try {
                Method m = target.getClass().getMethod(n);
                return m.invoke(target);
            } catch (Throwable ignored) {}
        }
        return null;
    }

	    @Test
	    public void completion_does_not_include_paymentInstrumentData() {
        IConfigurationRepository repo = mock(IConfigurationRepository.class);
        IServiceEvents events = mock(IServiceEvents.class);
        SecureConfigStore secure = mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = mock(IDmgPaymentRepository.class);

        DmgPreauthManager mgr = new DmgPreauthManager(null, repo, events, secure, dmgRepo);
	        PaymentRequest req = mgr.buildCompletionRequest(1L, 5000L, "POI1", "2025-01-01T00:00:00Z", "tok-123");
	        assertNotNull(req);
	        Object pd = req.getPaymentData();
	        assertNotNull(pd);
	        Object pid = tryCallAny(pd, "getPaymentInstrumentData", "paymentInstrumentData");
	        // Either the SDK does not expose PaymentInstrumentData at all, or it should be null for Completion.
	        assertNull("Completion should not include PaymentInstrumentData on PaymentData", pid);
    }

    @Test
    public void completion_adds_saleitem_from_fuel_transaction() {
        // Context must be OPTService so manager can reach txRepo
        OPTService ctx = Robolectric.setupService(OPTService.class);
        IConfigurationRepository cfg = mock(IConfigurationRepository.class);
        IServiceEvents events = mock(IServiceEvents.class);
        SecureConfigStore secure = mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = mock(IDmgPaymentRepository.class);
        ITransactionRepository txRepo = mock(ITransactionRepository.class);

        // Map FG_05: ProductCode comes from FG_05 config (POSMaster product description)
        when(cfg.getConfigurationByName("FG_05")).thenReturn(new com.smartfuel.service.sqlite.models.Configuration("FG_05", "Premium 98"));
        // DMG fuel code for CustomFields
        when(secure.decryptString("dmg.fuelcode.FG_05")).thenReturn("7");

        // Transaction linkage
        Transaction trx = new Transaction();
        trx.setId(99L);
        trx.setFuelTransactionId(100L);
        when(txRepo.getTransactionById(99L)).thenReturn(trx);
        FuelTransaction ftx = new FuelTransaction();
        ftx.setId(100L);
        ftx.setGradeId("05");
        ftx.setVolume(12345L); // 12.345 L
        ftx.setMoney(5000L);   // $50.00
        ftx.setPrice(0L);
        when(txRepo.getFuelTransactionById(100L)).thenReturn(ftx);

        // Inject repo into service context
        ctx.transactionRepository = txRepo;

        DmgPreauthManager mgr = new DmgPreauthManager(ctx, cfg, events, secure, dmgRepo, r -> r.run());
        PaymentRequest req = mgr.buildCompletionRequest(99L, 5000L, "POI1", "2025-01-01T00:00:00Z", "tok-abc");
        assertNotNull(req);
        PaymentTransaction pt = req.getPaymentTransaction();
        assertNotNull(pt);

        // Extract items list best-effort
        Object items = null;
        for (Method mth : pt.getClass().getMethods()) {
            if (mth.getParameterTypes().length == 0 && java.util.List.class.isAssignableFrom(mth.getReturnType())) {
                try { items = mth.invoke(pt); break; } catch (Throwable ignored) {}
            }
        }
        assertNotNull(items);
        assertTrue(items instanceof java.util.List);
        java.util.List<?> list = (java.util.List<?>) items;
        assertTrue("No SaleItems present", list.size() > 0);
        Object item = list.get(0);
        Object label = tryCallAny(item, "getProductLabel");
        Object code = tryCallAny(item, "getProductCode");
        // Both ProductCode and ProductLabel should be "Premium 98" from FG_05 config
        assertEquals("Premium 98", label);
        assertEquals("Premium 98", code);
    }

	    @Test
	    public void completion_uses_amount_and_volume_for_fuel_math() {
	        // Context must be OPTService so manager can reach txRepo
	        OPTService ctx = Robolectric.setupService(OPTService.class);
	        IConfigurationRepository cfg = mock(IConfigurationRepository.class);
	        IServiceEvents events = mock(IServiceEvents.class);
	        SecureConfigStore secure = mock(SecureConfigStore.class);
	        IDmgPaymentRepository dmgRepo = mock(IDmgPaymentRepository.class);
	        ITransactionRepository txRepo = mock(ITransactionRepository.class);

	        // Grade mapping for FG_01
	        when(cfg.getConfigurationByName("FG_01")).thenReturn(new com.smartfuel.service.sqlite.models.Configuration("FG_01", "ULP"));
	        when(secure.decryptString("dmg.fuelcode.FG_01")).thenReturn("9");

	        // Transaction linkage
	        Transaction trx = new Transaction();
	        trx.setId(101L);
	        trx.setFuelTransactionId(202L);
	        when(txRepo.getTransactionById(101L)).thenReturn(trx);
	        FuelTransaction ftx = new FuelTransaction();
	        ftx.setId(202L);
	        ftx.setGradeId("01");
	        ftx.setVolume(800L); // 8.00 L
	        ftx.setMoney(1570L); // $15.70
	        ftx.setPrice(0L);    // should not be used for DMG fuel math
	        when(txRepo.getFuelTransactionById(202L)).thenReturn(ftx);

	        // Inject repo into service context
	        ctx.transactionRepository = txRepo;

	        DmgPreauthManager mgr = new DmgPreauthManager(ctx, cfg, events, secure, dmgRepo, r -> r.run());
	        long finalAmountCents = 1570L; // $15.70
	        PaymentRequest req = mgr.buildCompletionRequest(101L, finalAmountCents, "POI1", "2025-01-01T00:00:00Z", "tok-xyz");
	        assertNotNull(req);

	        PaymentTransaction pt = req.getPaymentTransaction();
	        assertNotNull(pt);
	        assertNotNull(pt.getAmountsReq());
	        assertEquals("15.70", pt.getAmountsReq().getRequestedAmount().setScale(2, RoundingMode.HALF_UP).toPlainString());

	        java.util.List<SaleItem> items = pt.getSaleItems();
	        assertNotNull(items);
	        assertFalse(items.isEmpty());
	        SaleItem item = items.get(0);

	        // Fuel extension rules: UnitOfMeasure=Litre, ItemAmount=RequestAmount, and
	        // Quantity * UnitPrice (2dp) == ItemAmount
	        assertEquals(UnitOfMeasure.Litre, item.getUnitOfMeasure());
	        assertEquals(0, pt.getAmountsReq().getRequestedAmount().compareTo(item.getItemAmount()));

	        // Quantity comes from volume (centilitres -> litres)
	        assertEquals("8.000", item.getQuantity().setScale(3, RoundingMode.HALF_UP).toPlainString());
	        // Unit price should be derived from amount / quantity: 15.70 / 8.000 = 1.9625 -> 1.963 $/L
	        assertEquals("1.963", item.getUnitPrice().setScale(3, RoundingMode.HALF_UP).toPlainString());

	        BigDecimal calc = item.getQuantity().multiply(item.getUnitPrice()).setScale(2, RoundingMode.HALF_UP);
	        assertEquals(0, calc.compareTo(item.getItemAmount().setScale(2, RoundingMode.HALF_UP)));
	    }
}

