package com.example.rewardledger.repository

import androidx.room.withTransaction
import com.example.rewardledger.data.AppDatabase
import com.example.rewardledger.data.RecordStatuses
import com.example.rewardledger.data.RewardRecord
import com.example.rewardledger.util.RecordRules
import kotlinx.coroutines.flow.Flow

data class ImportResult(val inserted: Int, val skipped: Int)

class RewardRepository(private val database: AppDatabase) {
    private val dao = database.rewardRecordDao()

    fun observePending(query: String): Flow<List<RewardRecord>> =
        dao.observeByStatus(RecordStatuses.UNUSED, query.trim())

    fun observeAll(query: String, status: String, awardType: String): Flow<List<RewardRecord>> =
        dao.observeAll(query.trim(), status, awardType)

    fun observeById(id: Long): Flow<RewardRecord?> = dao.observeById(id)

    suspend fun getAll(): List<RewardRecord> = dao.getAll()

    suspend fun add(record: RewardRecord): Long = dao.insert(record)

    suspend fun update(record: RewardRecord) = dao.update(record)

    suspend fun delete(record: RewardRecord) = dao.delete(record)

    suspend fun expireUnused(now: Long = System.currentTimeMillis()): Int = dao.expireUnused(now)

    suspend fun redeem(id: Long, now: Long = System.currentTimeMillis()): Boolean =
        database.withTransaction {
            val record = dao.getById(id) ?: return@withTransaction false
            if (!RecordRules.canRedeem(record, now)) {
                if (RecordRules.shouldExpire(record, now)) {
                    dao.update(record.copy(status = RecordStatuses.EXPIRED, updatedAt = now))
                }
                return@withTransaction false
            }
            dao.update(record.copy(status = RecordStatuses.USED, usedAt = now, updatedAt = now))
            true
        }

    suspend fun cancel(id: Long, now: Long = System.currentTimeMillis()): Boolean =
        database.withTransaction {
            val record = dao.getById(id) ?: return@withTransaction false
            if (record.status == RecordStatuses.USED) return@withTransaction false
            dao.update(record.copy(status = RecordStatuses.CANCELED, updatedAt = now))
            true
        }

    suspend fun replaceAllImported(records: List<RewardRecord>) {
        database.withTransaction {
            dao.deleteAll()
            dao.insertImported(records)
        }
    }

    suspend fun mergeImported(records: List<RewardRecord>): ImportResult =
        database.withTransaction {
            val existingIds = dao.getAllIds().toHashSet()
            val newRecords = records.filter { it.id !in existingIds }
            dao.insertImported(newRecords)
            ImportResult(inserted = newRecords.size, skipped = records.size - newRecords.size)
        }
}
