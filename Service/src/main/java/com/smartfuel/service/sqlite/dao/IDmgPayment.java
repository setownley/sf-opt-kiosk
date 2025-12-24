package com.smartfuel.service.sqlite.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.smartfuel.service.sqlite.models.DmgPayment;

@Dao
public interface IDmgPayment {
    @Query("Select * from DmgPayment where serviceId = :serviceId limit 1")
    DmgPayment getByServiceId(String serviceId);

    @Query("Select * from DmgPayment where captureServiceId = :serviceId limit 1")
    DmgPayment getByCaptureServiceId(String serviceId);

    @Query("Select * from DmgPayment where reversalServiceId = :serviceId limit 1")
    DmgPayment getByReversalServiceId(String serviceId);

    @Query("Select * from DmgPayment where transactionId = :transactionId order by id desc limit 1")
    DmgPayment getByTransactionId(long transactionId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsert(DmgPayment dmgPayment);

    @Query("update DmgPayment set transactionId = :transactionId where serviceId = :serviceId")
    void linkTransaction(String serviceId, long transactionId);

    @androidx.room.Query("Select * from DmgPayment where state = :state")
    java.util.List<DmgPayment> findByState(String state);

    @androidx.room.Query("Select * from DmgPayment where state = :state order by id desc limit 1")
    DmgPayment latestByState(String state);

}

