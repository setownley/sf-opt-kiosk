package com.smartfuel.service.repository;

import androidx.room.Database;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.smartfuel.service.sqlite.dao.IRewardCardDiscount;
import com.smartfuel.service.sqlite.models.Configuration;
import com.smartfuel.service.sqlite.models.ForecourtControllerTransaction;
import com.smartfuel.service.sqlite.models.FuelTransaction;
import com.smartfuel.service.sqlite.dao.IConfiguration;
import com.smartfuel.service.sqlite.dao.IFuelTransaction;
import com.smartfuel.service.sqlite.dao.IForecourtControllerTransaction;
import com.smartfuel.service.sqlite.dao.ITransaction;
import com.smartfuel.service.sqlite.models.RewardCardDiscount;
import com.smartfuel.service.sqlite.models.Transaction;
import com.smartfuel.service.sqlite.models.DmgPayment;
import com.smartfuel.service.sqlite.dao.IDmgPayment;

@Database(entities = {Configuration.class, Transaction.class, FuelTransaction.class, ForecourtControllerTransaction.class, RewardCardDiscount.class, DmgPayment.class}
        , version = 9)

public abstract class OptDatabase extends RoomDatabase {
    static final int VERSION = 9;

    public abstract IConfiguration getConfigurationDao();

    public abstract IFuelTransaction getFuelTransactionDao();

    public abstract IForecourtControllerTransaction getForeceourtControllerTransactionDao();

    public abstract ITransaction getTransactionDao();

    public abstract IRewardCardDiscount getRewardCardDiscountDao();

    public abstract IDmgPayment getDmgPaymentDao();

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `RewardCardDiscount` (`internalId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `id` TEXT, `fuelGrade` TEXT, `discount` INTEGER NOT NULL, `cap` INTEGER, `totalDiscountApplied` INTEGER NOT NULL, `transactionId` INTEGER NOT NULL)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_RewardCardDiscount_internalId` ON `RewardCardDiscount` (`internalId`)");
        }
    };

    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `DmgPayment` (" +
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
                    "`createdAt` INTEGER"
                    + ")");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_DmgPayment_serviceId` ON `DmgPayment` (`serviceId`)");
        }
    };
    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `finalAmount` INTEGER");
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `captureServiceId` TEXT");
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `reversalServiceId` TEXT");
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `completedAt` INTEGER");
        }
    };
    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `customerReceiptXhtml` TEXT");
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `merchantReceiptXhtml` TEXT");
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `requiresSignature` INTEGER");
        }
    };

    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `saleReferenceId` TEXT");
        }
    };

    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `rrn` TEXT");
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `stan` TEXT");
        }
    };

    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `Transaction` ADD COLUMN `receiptDeliveryChoice` TEXT");
            database.execSQL("ALTER TABLE `Transaction` ADD COLUMN `receiptEmailAddress` TEXT");
        }
    };

    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // Add pre-auth receipt fields to store both pre-auth and completion receipts separately
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `customerReceiptXhtmlPreAuth` TEXT");
            database.execSQL("ALTER TABLE `DmgPayment` ADD COLUMN `merchantReceiptXhtmlPreAuth` TEXT");
        }
    };

}
