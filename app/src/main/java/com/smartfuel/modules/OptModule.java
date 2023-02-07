package com.smartfuel.modules;

import android.app.Service;
import android.content.Context;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.smartfuel.models.sqlite.IConfigurationDao;
import com.smartfuel.models.sqlite.IFuelTransactionDao;
import com.smartfuel.models.sqlite.IPSS5000TransactionDao;
import com.smartfuel.models.sqlite.ITransactionDao;
import com.smartfuel.repository.ConfigurationDataSource;
import com.smartfuel.repository.IConfigurationRepository;
import com.smartfuel.repository.IPSS5000TransactionRespository;
import com.smartfuel.repository.ITransactionRepository;
import com.smartfuel.repository.OptDatabase;
import com.smartfuel.repository.PSS5000TransactionDataSource;
import com.smartfuel.repository.TransactionDataSource;
import dagger.Module;
import dagger.Provides;
import javax.inject.Singleton;

@Module
public class OptModule {
    private RoomDatabase.Callback CALLBACK = new RoomDatabase.Callback() {
        public void onCreate(SupportSQLiteDatabase param1SupportSQLiteDatabase) {
            super.onCreate(param1SupportSQLiteDatabase);
            param1SupportSQLiteDatabase.execSQL("CREATE TRIGGER SetTerminalTransactionId \n   AFTER INSERT\n   ON `transaction`\nBEGIN\n UPDATE `transaction`\nSET TerminalTransactionId = substr(TerminalId||'00'||ID,1)\nWHERE\n   id = new.ID;\nEND");
        }

        public void onOpen(SupportSQLiteDatabase param1SupportSQLiteDatabase) {
            super.onOpen(param1SupportSQLiteDatabase);
        }
    };

    private OptDatabase optDatabase;

    public OptModule(Service paramService) {
        this.optDatabase = (OptDatabase)Room.databaseBuilder((Context)paramService, OptDatabase.class, "opt-db").addCallback(this.CALLBACK).build();
    }

    @Provides
    @Singleton
    IConfigurationRepository configurationRepository(IConfigurationDao paramIConfigurationDao) {
        return (IConfigurationRepository)new ConfigurationDataSource(paramIConfigurationDao);
    }

    @Provides
    @Singleton
    IConfigurationDao providesConfigurationDao(OptDatabase paramOptDatabase) {
        return paramOptDatabase.getConfigurationDao();
    }

    @Provides
    @Singleton
    IFuelTransactionDao providesFuelTransactionDao(OptDatabase paramOptDatabase) {
        return paramOptDatabase.getFuelTransactionDao();
    }

    @Provides
    @Singleton
    OptDatabase providesOptDatabase() {
        return this.optDatabase;
    }

    @Provides
    @Singleton
    IPSS5000TransactionDao providesPSS5000Transaction(OptDatabase paramOptDatabase) {
        return paramOptDatabase.getPSS5000TransactionDao();
    }

    @Provides
    @Singleton
    ITransactionDao providesTransactionDao(OptDatabase paramOptDatabase) {
        return paramOptDatabase.getTransactionDao();
    }

    @Provides
    @Singleton
    IPSS5000TransactionRespository pss5000TransactionRespository(IPSS5000TransactionDao paramIPSS5000TransactionDao) {
        return (IPSS5000TransactionRespository)new PSS5000TransactionDataSource(paramIPSS5000TransactionDao);
    }

    @Provides
    @Singleton
    ITransactionRepository transactionRepository(ITransactionDao paramITransactionDao, IFuelTransactionDao paramIFuelTransactionDao) {
        return (ITransactionRepository)new TransactionDataSource(paramITransactionDao, paramIFuelTransactionDao);
    }
}
