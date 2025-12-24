package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;

import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.OPTService;
import com.smartfuel.service.models.forecourt.GradePrice;
import com.smartfuel.service.models.forecourt.GradePrices;
import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.repository.IDmgPaymentRepository;
import com.smartfuel.service.security.SecureConfigStore;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.math.BigDecimal;
import java.math.RoundingMode;

import au.com.dmg.fusion.data.UnitOfMeasure;
import au.com.dmg.fusion.request.paymentrequest.PaymentRequest;
import au.com.dmg.fusion.request.paymentrequest.PaymentTransaction;
import au.com.dmg.fusion.request.paymentrequest.SaleItem;
import au.com.dmg.fusion.request.paymentrequest.SaleTransactionID;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgPreauthManagerTest {

    // Minimal OPTService subclass that allows tests to inject GradePrices directly
    public static class TestOPTService extends OPTService<Object> {
        private GradePrices gradePrices;

        public void setGradePrices(GradePrices prices) {
            this.gradePrices = prices;
        }

        @Override
        public GradePrices getConfiguredGradePrices() {
            return gradePrices;
        }
    }

    @Test
    public void buildFirstReservationRequest_basicMapping() {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        DmgPreauthManager mgr = new DmgPreauthManager(null, repo, events, secure, dmgRepo);
        long amount = 12345L;
        PaymentRequest req = mgr.buildFirstReservationRequest(amount, "01");
        assertNotNull(req);
        // Sanity: request must contain a PaymentTransaction with AmountsReq
        PaymentTransaction pt = req.getPaymentTransaction();
        assertNotNull(pt);
        assertNotNull(pt.getAmountsReq());
        assertEquals("AUD", pt.getAmountsReq().getCurrency());
        assertEquals("123.45", pt.getAmountsReq().getRequestedAmount().toPlainString());
        assertEquals(au.com.dmg.fusion.data.PaymentType.FirstReservation, req.getPaymentData().getPaymentType());
    }

    @Test
    public void buildFirstReservationRequest_hasSaleTransactionID() {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        DmgPreauthManager mgr = new DmgPreauthManager(null, repo, events, secure, dmgRepo);
        PaymentRequest req = mgr.buildFirstReservationRequest(100L, "01");

        assertNotNull(req.getSaleData());
        SaleTransactionID stid = req.getSaleData().getSaleTransactionID();
        assertNotNull(stid);
        // Basic presence checks; SDK getters vary slightly across versions, so rely on toString non-empty
        assertTrue(stid.toString() != null && !stid.toString().isEmpty());
    }

    @Test
    public void buildFirstReservationRequest_populatesFuelSaleItem_fromGradePrice() {
        IConfigurationRepository repo = Mockito.mock(IConfigurationRepository.class);
        IServiceEvents events = Mockito.mock(IServiceEvents.class);
        SecureConfigStore secure = Mockito.mock(SecureConfigStore.class);
        IDmgPaymentRepository dmgRepo = Mockito.mock(IDmgPaymentRepository.class);

        // Context with configured grade prices (150.0 -> 1.50 $/L)
        TestOPTService ctx = Robolectric.setupService(TestOPTService.class);
        GradePrices prices = new GradePrices();
        GradePrice gp = new GradePrice();
        gp.setId("01");
        gp.setPrice(150.0f);
        prices.getGradePrices().add(gp);
        ctx.setGradePrices(prices);

        DmgPreauthManager mgr = new DmgPreauthManager(ctx, repo, events, secure, dmgRepo);
        long amountCents = 3000L; // $30.00
        PaymentRequest req = mgr.buildFirstReservationRequest(amountCents, "01");
        assertNotNull(req);

        PaymentTransaction pt = req.getPaymentTransaction();
        assertNotNull(pt);
        assertNotNull(pt.getAmountsReq());
        assertEquals("30.00", pt.getAmountsReq().getRequestedAmount().setScale(2, RoundingMode.HALF_UP).toPlainString());

        java.util.List<SaleItem> items = pt.getSaleItems();
        assertNotNull(items);
        assertFalse(items.isEmpty());
        SaleItem item = items.get(0);

        // Fuel extension rules: UnitOfMeasure=Litre, ItemAmount=RequestAmount, and
        // Quantity * UnitPrice (2dp) == ItemAmount
        assertEquals(UnitOfMeasure.Litre, item.getUnitOfMeasure());
        assertEquals(0, pt.getAmountsReq().getRequestedAmount().compareTo(item.getItemAmount()));

        // UnitPrice should be derived from GradePrice (150.0 -> 1.50 $/L)
        assertEquals("1.50", item.getUnitPrice().setScale(2, RoundingMode.HALF_UP).toPlainString());

        // Quantity should be ItemAmount / UnitPrice -> 30.00 / 1.50 = 20.000 L
        assertEquals("20.000", item.getQuantity().setScale(3, RoundingMode.HALF_UP).toPlainString());

        BigDecimal calc = item.getQuantity().multiply(item.getUnitPrice()).setScale(2, RoundingMode.HALF_UP);
        assertEquals(0, calc.compareTo(item.getItemAmount().setScale(2, RoundingMode.HALF_UP)));
    }
}

