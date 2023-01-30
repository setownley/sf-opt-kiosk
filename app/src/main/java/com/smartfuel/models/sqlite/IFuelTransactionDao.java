package com.smartfuel.models.sqlite;

public interface IFuelTransactionDao {
    FuelTransaction getFuelTransactionById(long paramLong);

    long upsertFuelTransaction(FuelTransaction paramFuelTransaction);
}
