package com.smartfuel.models.sqlite;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface IPSS5000TransactionDao {
    @Query("Delete from ForecourtControllerTransaction where FpLockId = :fpLockId and FpId = :fpId and FcGradeId = :FcGradeId")
    void deletePss5000Transaction(int fpLockId, int fpId, String FcGradeId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertPss5000Transaction(ForecourtControllerTransaction paramForecourtControllerTransaction);
}
