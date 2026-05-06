package com.example.rewardledger.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RewardRecordDao {
    @Query(
        """
        SELECT * FROM reward_records
        WHERE status = :status
          AND (:query = '' OR nickname LIKE '%' || :query || '%' OR prizeContent LIKE '%' || :query || '%' OR note LIKE '%' || :query || '%')
        ORDER BY expireDate ASC, winDate DESC
        """
    )
    fun observeByStatus(status: String, query: String): Flow<List<RewardRecord>>

    @Query(
        """
        SELECT * FROM reward_records
        WHERE (:query = '' OR nickname LIKE '%' || :query || '%' OR prizeContent LIKE '%' || :query || '%' OR note LIKE '%' || :query || '%')
          AND (:status = '' OR status = :status)
          AND (:awardType = '' OR awardType = :awardType)
        ORDER BY winDate DESC, createdAt DESC
        """
    )
    fun observeAll(query: String, status: String, awardType: String): Flow<List<RewardRecord>>

    @Query("SELECT * FROM reward_records WHERE id = :id")
    fun observeById(id: Long): Flow<RewardRecord?>

    @Query("SELECT * FROM reward_records ORDER BY winDate DESC, createdAt DESC")
    suspend fun getAll(): List<RewardRecord>

    @Query("SELECT id FROM reward_records")
    suspend fun getAllIds(): List<Long>

    @Query("SELECT * FROM reward_records WHERE id = :id")
    suspend fun getById(id: Long): RewardRecord?

    @Insert
    suspend fun insert(record: RewardRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImported(records: List<RewardRecord>)

    @Update
    suspend fun update(record: RewardRecord)

    @Delete
    suspend fun delete(record: RewardRecord)

    @Query(
        """
        UPDATE reward_records
        SET status = :expiredStatus, updatedAt = :now
        WHERE status = :unusedStatus AND expireDate < :now
        """
    )
    suspend fun expireUnused(now: Long, unusedStatus: String = RecordStatuses.UNUSED, expiredStatus: String = RecordStatuses.EXPIRED): Int

    @Query("DELETE FROM reward_records")
    suspend fun deleteAll()
}
