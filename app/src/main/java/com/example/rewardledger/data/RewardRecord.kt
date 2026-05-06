package com.example.rewardledger.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reward_records")
data class RewardRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val nickname: String,
    val awardType: String,
    val prizeContent: String,
    val winDate: Long,
    val expireDate: Long,
    val status: String = RecordStatuses.UNUSED,
    val usedAt: Long? = null,
    val note: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
