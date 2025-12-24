package com.smartfuel.service.logic.dmg;

import static org.junit.Assert.*;

import android.content.Context;

import androidx.room.Room;

import com.smartfuel.service.repository.OptDatabase;
import com.smartfuel.service.sqlite.dao.IDmgPayment;
import com.smartfuel.service.sqlite.models.DmgPayment;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import androidx.test.core.app.ApplicationProvider;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DmgRepoIdempotencyTest {

    private OptDatabase db;
    private IDmgPayment dao;

    @Before
    public void setUp() {
        Context ctx = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(ctx, OptDatabase.class)
                .allowMainThreadQueries()
                .build();
        dao = db.getDmgPaymentDao();
    }

    @After
    public void tearDown() {
        if (db != null) db.close();
    }

    @Test
    public void upsert_withSameServiceId_replacesRecord_andPreservesUniqueness() {
        String sid = "svc-1";

        DmgPayment a = new DmgPayment();
        a.setServiceId(sid);
        a.setState("IN_PROGRESS");
        long id1 = dao.upsert(a);
        assertTrue(id1 > 0);

        // Upsert a new instance with same serviceId but different state/fields
        DmgPayment b = new DmgPayment();
        b.setServiceId(sid);
        b.setState("AUTHORIZED");
        b.setAuthorisedAmount(1234L);
        long id2 = dao.upsert(b);
        assertTrue(id2 > 0);

        // Only one logical record exists for the serviceId; fields reflect the latest upsert
        DmgPayment fetched = dao.getByServiceId(sid);
        assertNotNull(fetched);
        assertEquals("AUTHORIZED", fetched.getState());
        assertEquals(Long.valueOf(1234L), fetched.getAuthorisedAmount());
    }
}

