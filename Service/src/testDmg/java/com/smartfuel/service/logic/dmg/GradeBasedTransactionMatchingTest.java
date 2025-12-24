package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;

import android.content.Context;

import androidx.room.Room;

import com.smartfuel.service.enums.transaction.TransactionStatus;
import com.smartfuel.service.repository.OptDatabase;
import com.smartfuel.service.sqlite.dao.ITransaction;
import com.smartfuel.service.sqlite.models.FuelTransaction;
import com.smartfuel.service.sqlite.models.Transaction;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import androidx.test.core.app.ApplicationProvider;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class GradeBasedTransactionMatchingTest {

    private OptDatabase db;
    private ITransaction transactionDao;

    @Before
    public void setUp() {
        Context ctx = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(ctx, OptDatabase.class)
                .allowMainThreadQueries()
                .build();
        transactionDao = db.getTransactionDao();
    }

    @After
    public void tearDown() {
        if (db != null) db.close();
    }

    @Test
    public void getCurrentTransactionByGrade_withMultipleConcurrentTransactionsOnSamePump_returnsCorrectGrade() {
        int terminalId = 1;
        int pumpNumber = 1;
        int status = TransactionStatus.PUMP_AUTHORIZED.getState();

        // Scenario: Customer 1 pre-authorizes pump 1, grade 95 first
        FuelTransaction ft1 = new FuelTransaction();
        ft1.setPumpNumber(pumpNumber);
        ft1.setGradeId("95");  // Grade set during transaction initialization
        ft1.setMoney(5000L);
        long ftId1 = db.getFuelTransactionDao().upsertFuelTransaction(ft1);

        Transaction t1 = new Transaction();
        t1.setTerminalId(terminalId);
        t1.setStatus(status);
        t1.setFuelTransactionId(ftId1);
        t1.setTime(System.currentTimeMillis());
        long tId1 = transactionDao.upsertTransaction(t1);

        // Scenario: Customer 2 pre-authorizes pump 1, grade 91 second (same pump, different grade)
        FuelTransaction ft2 = new FuelTransaction();
        ft2.setPumpNumber(pumpNumber);
        ft2.setGradeId("91");  // Grade set during transaction initialization
        ft2.setMoney(4000L);
        long ftId2 = db.getFuelTransactionDao().upsertFuelTransaction(ft2);

        Transaction t2 = new Transaction();
        t2.setTerminalId(terminalId);
        t2.setStatus(status);
        t2.setFuelTransactionId(ftId2);
        t2.setTime(System.currentTimeMillis() + 1000); // Slightly later
        long tId2 = transactionDao.upsertTransaction(t2);

        // Scenario: Customer 2 fuels first (pump sends grade 91 in fuel delivery event)
        // Query should return t2 (the transaction for grade 91), not t1
        Transaction result = transactionDao.getCurrentTransactionByGrade(terminalId, status, pumpNumber, "91");
        assertNotNull("Should find transaction for grade 91", result);
        assertEquals("Should return transaction 2 (Customer 2)", tId2, result.getId());

        // Scenario: Customer 1 fuels second (pump sends grade 95 in fuel delivery event)
        // Query should return t1 (the transaction for grade 95)
        result = transactionDao.getCurrentTransactionByGrade(terminalId, status, pumpNumber, "95");
        assertNotNull("Should find transaction for grade 95", result);
        assertEquals("Should return transaction 1 (Customer 1)", tId1, result.getId());
    }

    @Test
    public void getCurrentTransactionByGrade_withNoMatchingGrade_returnsNull() {
        int terminalId = 1;
        int pumpNumber = 1;
        int status = TransactionStatus.PUMP_AUTHORIZED.getState();

        // Create transaction for pump 1, grade 95
        FuelTransaction ft = new FuelTransaction();
        ft.setPumpNumber(pumpNumber);
        ft.setGradeId("95");
        ft.setMoney(5000L);
        long ftId = db.getFuelTransactionDao().upsertFuelTransaction(ft);

        Transaction t = new Transaction();
        t.setTerminalId(terminalId);
        t.setStatus(status);
        t.setFuelTransactionId(ftId);
        t.setTime(System.currentTimeMillis());
        transactionDao.upsertTransaction(t);

        // Query for non-existent grade 91 should return null
        Transaction result = transactionDao.getCurrentTransactionByGrade(terminalId, status, pumpNumber, "91");
        assertNull("Should not find transaction for grade 91", result);
    }
}

