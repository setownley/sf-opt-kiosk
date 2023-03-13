package com.smartfuel.repository;

import androidx.room.Database;
import androidx.room.RoomDatabase;

import com.smartfuel.models.sqlite.Configuration;
import com.smartfuel.models.sqlite.ForecourtControllerTransaction;
import com.smartfuel.models.sqlite.FuelTransaction;
import com.smartfuel.models.sqlite.IConfigurationDao;
import com.smartfuel.models.sqlite.IFuelTransactionDao;
import com.smartfuel.models.sqlite.IPSS5000TransactionDao;
import com.smartfuel.models.sqlite.ITransactionDao;
import com.smartfuel.models.sqlite.Transaction;

@Database(entities = {Configuration.class, Transaction.class, FuelTransaction.class, ForecourtControllerTransaction.class}
        , version = 1)

public abstract class OptDatabase extends RoomDatabase {
    static final int VERSION = 1;

    public abstract IConfigurationDao getConfigurationDao();

    public abstract IFuelTransactionDao getFuelTransactionDao();

    public abstract IPSS5000TransactionDao getPSS5000TransactionDao();

    public abstract ITransactionDao getTransactionDao();
}
