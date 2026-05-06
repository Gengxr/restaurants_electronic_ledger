package com.example.rewardledger.util

import com.example.rewardledger.data.AwardTypes
import com.example.rewardledger.data.RecordStatuses
import com.example.rewardledger.data.RewardRecord
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordRulesTest {
    private val now = DateUtils.parseDateTime("2026-04-30 12:00:00")!!

    @Test
    fun onlyUnusedAndNotExpiredCanRedeem() {
        assertTrue(RecordRules.canRedeem(record(expireDate = DateUtils.endOfDay(now)), now))
        assertFalse(RecordRules.canRedeem(record(status = RecordStatuses.USED), now))
        assertFalse(RecordRules.canRedeem(record(status = RecordStatuses.CANCELED), now))
        assertFalse(RecordRules.canRedeem(record(status = RecordStatuses.EXPIRED), now))
        assertFalse(RecordRules.canRedeem(record(expireDate = now - 1), now))
    }

    @Test
    fun unusedPastDateShouldExpire() {
        assertTrue(RecordRules.shouldExpire(record(expireDate = now - 1), now))
        assertFalse(RecordRules.shouldExpire(record(expireDate = DateUtils.endOfDay(now)), now))
        assertFalse(RecordRules.shouldExpire(record(status = RecordStatuses.USED, expireDate = now - 1), now))
    }

    @Test
    fun expireDateCannotBeBeforeWinDate() {
        val win = DateUtils.parseDate("2026-04-30")!!
        val before = DateUtils.parseDate("2026-04-29")!!
        assertFalse(RecordRules.isValidPeriod(win, before))
        assertTrue(RecordRules.isValidPeriod(win, win))
    }

    private fun record(
        status: String = RecordStatuses.UNUSED,
        expireDate: Long = DateUtils.endOfDay(now),
    ) = RewardRecord(
        id = 1,
        nickname = "测试",
        awardType = AwardTypes.DAILY,
        prizeContent = "饮品一瓶",
        winDate = DateUtils.startOfDay(now),
        expireDate = expireDate,
        status = status,
        createdAt = now,
        updatedAt = now,
    )
}
