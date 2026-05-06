package com.example.rewardledger.util

import com.example.rewardledger.data.RecordStatuses
import com.example.rewardledger.data.RewardRecord

object RecordRules {
    fun canRedeem(record: RewardRecord, now: Long): Boolean =
        record.status == RecordStatuses.UNUSED && record.expireDate >= now

    fun shouldExpire(record: RewardRecord, now: Long): Boolean =
        record.status == RecordStatuses.UNUSED && record.expireDate < now

    fun isValidPeriod(winDate: Long, expireDate: Long): Boolean =
        DateUtils.endOfDay(expireDate) >= DateUtils.startOfDay(winDate)
}
