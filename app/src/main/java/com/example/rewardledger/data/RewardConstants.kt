package com.example.rewardledger.data

object AwardTypes {
    const val DAILY = "每日最佳"
    const val WEEKLY = "每周最佳"
    const val MONTHLY = "每月最佳"
    const val OTHER = "其他活动"

    val all = listOf(DAILY, WEEKLY, MONTHLY, OTHER)
}

object RecordStatuses {
    const val UNUSED = "未使用"
    const val USED = "已使用"
    const val EXPIRED = "已过期"
    const val CANCELED = "已取消"

    val all = listOf(UNUSED, USED, EXPIRED, CANCELED)
}
