/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Dates as 2027-01-01T10:00:00.123456Z: the classes of Java for them are not in Android 7. */
internal object Dates {
    private val PATTERN = Regex("(\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d)(?:\\.(\\d+))?(Z|[+-]\\d\\d:?\\d\\d)?")

    private fun format() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    /** 0 if it is not one. */
    fun parse(text: String): Long {
        val (seconds, fraction, zone) = PATTERN.matchEntire(text)?.destructured ?: return 0
        val offset = if (zone.length < 5) 0 else {
            val minutes = zone.substring(1, 3).toInt() * 60 + zone.takeLast(2).toInt()
            if (zone[0] == '-') -minutes else minutes
        }
        return try {
            format().parse(seconds)!!.time + fraction.padEnd(3, '0').take(3).toLong() - offset * 60_000L
        } catch (e: ParseException) {
            0
        }
    }

    fun format(time: Long): String = format().format(Date(time)) + "Z"
}
