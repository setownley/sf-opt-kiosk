package com.smartfuel.repository;

import com.smartfuel.models.sqlite.FuelTransaction;

public interface IFuelTransactionRepository {
    FuelTransaction getFuelTransactionById(long paramLong);
}
