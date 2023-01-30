package com.smartfuel.repository;

import androidx.room.RoomDatabase;
import com.smartfuel.models.sqlite.IConfigurationDao;
import com.smartfuel.models.sqlite.IFuelTransactionDao;
import com.smartfuel.models.sqlite.IPSS5000TransactionDao;
import com.smartfuel.models.sqlite.ITransactionDao;

public abstract class OptDatabase extends RoomDatabase {
    static final int VERSION = 1;

    public abstract IConfigurationDao getConfigurationDao();

    public abstract IFuelTransactionDao getFuelTransactionDao();

    public abstract IPSS5000TransactionDao getPSS5000TransactionDao();

    public abstract ITransactionDao getTransactionDao();
}
