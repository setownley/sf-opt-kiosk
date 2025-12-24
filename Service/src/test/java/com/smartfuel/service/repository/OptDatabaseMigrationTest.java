package com.smartfuel.service.repository;

import android.content.Context;
import android.database.Cursor;

import androidx.room.Room;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class OptDatabaseMigrationTest {

    @Test
    public void migration3To4_addsNewColumns() {
        Context context = ApplicationProvider.getApplicationContext();
        String dbName = "test_mig_3_4.db";

        // Ensure clean start
        context.deleteDatabase(dbName);

        // 1) Create a v3 database with the pre-migration DmgPayment schema
        SupportSQLiteOpenHelper helperV3 = new FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                        .name(dbName)
                        .callback(new SupportSQLiteOpenHelper.Callback(3) {
                            @Override
                            public void onCreate(SupportSQLiteDatabase db) {
                                db.execSQL("CREATE TABLE IF NOT EXISTS `DmgPayment` (" +
                                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                        "`transactionId` INTEGER, " +
                                        "`serviceId` TEXT, " +
                                        "`poiTxnId` TEXT, " +
                                        "`poiTxnTs` TEXT, " +
                                        "`saleTxnId` TEXT, " +
                                        "`saleTxnTs` TEXT, " +
                                        "`authorisedAmount` INTEGER, " +
                                        "`pumpNumber` INTEGER, " +
                                        "`op` TEXT, " +
                                        "`state` TEXT, " +
                                        "`createdAt` INTEGER" +
                                        ")");
                                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_DmgPayment_serviceId` ON `DmgPayment` (`serviceId`)");
                            }

                            @Override
                            public void onUpgrade(SupportSQLiteDatabase db, int oldVersion, int newVersion) {
                                // no-op for test
                            }
                        })
                        .build());
        SupportSQLiteDatabase v3db = helperV3.getWritableDatabase();
        // 2) Run the migration directly on the v3 database (avoid global Room schema validation)
        OptDatabase.MIGRATION_3_4.migrate(v3db);

        // 3) Verify new columns exist after migration on the same connection
        Set<String> cols = new HashSet<>();
        Cursor c = v3db.query("PRAGMA table_info(`DmgPayment`)");
        int nameIdx = c.getColumnIndex("name");
        while (c.moveToNext()) {
            cols.add(c.getString(nameIdx));
        }
        c.close();

        try { v3db.close(); } catch (Exception ignored) {}
        helperV3.close();

        assertTrue("finalAmount column missing", cols.contains("finalAmount"));
        assertTrue("captureServiceId column missing", cols.contains("captureServiceId"));
        assertTrue("reversalServiceId column missing", cols.contains("reversalServiceId"));
        assertTrue("completedAt column missing", cols.contains("completedAt"));
    }
}

