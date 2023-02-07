package com.smartfuel.models.sqlite;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
@Dao
public interface IFuelTransactionDao {
    @Query("Select * from FuelTransaction where id = :fuelTransactionId")
    FuelTransaction getFuelTransactionById(long fuelTransactionId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsertFuelTransaction(FuelTransaction paramFuelTransaction);
}
