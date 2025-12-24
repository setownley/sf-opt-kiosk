package com.smartfuel.service.repository;

import com.smartfuel.service.sqlite.models.FuelTransaction;

public interface IFuelTransactionRepository {
    FuelTransaction getFuelTransactionById(long paramLong);
}