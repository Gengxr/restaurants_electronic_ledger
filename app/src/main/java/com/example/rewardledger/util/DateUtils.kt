package com.example.rewardledger.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {
    private val dateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
    }
    private val dateTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
    }

    fun startOfToday(): Long = startOfDay(System.currentTimeMillis())

    fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun endOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    fun formatDate(millis: Long): String = dateFormat.get()!!.format(Date(millis))

    fun formatDateTime(millis: Long): String = dateTimeFormat.get()!!.format(Date(millis))

    fun parseDate(value: String): Long? = runCatching {
        dateFormat.get()!!.parse(value.trim())?.time?.let(::startOfDay)
    }.getOrNull()

    fun parseEndDate(value: String): Long? = parseDate(value)?.let(::endOfDay)

    fun parseDateTime(value: String): Long? {
        val text = value.trim()
        if (text.isEmpty()) return null
        return runCatching { dateTimeFormat.get()!!.parse(text)?.time }.getOrNull()
            ?: parseDate(text)
    }

    fun backupTimestamp(millis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.CHINA).format(Date(millis))
}
