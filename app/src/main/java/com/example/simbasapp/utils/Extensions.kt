package com.example.simbasapp.utils

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

fun Long.toRupiahFormat(): String {
    val localeID = Locale.Builder().setLanguage("id").setRegion("ID").build()
    val formatter = NumberFormat.getCurrencyInstance(localeID)
    formatter.maximumFractionDigits = 0
    return formatter.format(this)
}

fun String.toFormattedDate(): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val formatter = SimpleDateFormat("dd MMM yyyy", Locale.Builder().setLanguage("id").setRegion("ID").build())
        val parsed = parser.parse(this)
        if (parsed != null) formatter.format(parsed) else this
    } catch (_: Exception) {
        this
    }
}

fun Long.toIsoDateUtc(): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return formatter.format(Date(this))
}

fun String.toUtcDateMillis(): Long? {
    if (isBlank()) return null
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        parser.parse(this)?.time
    } catch (_: Exception) {
        null
    }
}

fun getIndonesianGreeting(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
    return when (hourOfDay) {
        in 4..10 -> "Selamat Pagi"
        in 11..14 -> "Selamat Siang"
        in 15..17 -> "Selamat Sore"
        else -> "Selamat Malam"
    }
}

fun getTodayHeaderDate(): String {
    val localeID = Locale.Builder().setLanguage("id").setRegion("ID").build()
    return SimpleDateFormat("EEEE, dd MMM yyyy", localeID).format(Date())
}

fun String.toInitials(): String {
    val parts = trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts.first().first()}${parts.last().first()}".uppercase()
    }
}

fun String.toFormattedDateTime(): String {
    if (isBlank()) return "-"
    return try {
        val match = Regex("^(\\d{4}-\\d{2}-\\d{2})T(\\d{2}:\\d{2}:\\d{2})(?:\\.\\d+)?(Z|[+-]\\d{2}:\\d{2})?$")
            .find(trim()) ?: return this
        val datePart = match.groupValues[1]
        val timePart = match.groupValues[2]
        val rawOffset = match.groupValues[3]
        val normalizedOffset = when {
            rawOffset.isEmpty() || rawOffset == "Z" -> "+0000"
            else -> rawOffset.replace(":", "")
        }
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
        val parsed = parser.parse("${datePart}T${timePart}${normalizedOffset}") ?: return this
        val localeID = Locale.Builder().setLanguage("id").setRegion("ID").build()
        val formatter = SimpleDateFormat("dd MMM yyyy, HH:mm", localeID).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }
        "${formatter.format(parsed)} WIB"
    } catch (_: Exception) {
        this
    }
}

fun calculateLeaveDays(startDate: String, endDate: String): Long? {
    val startMillis = startDate.toUtcDateMillis() ?: return null
    val endMillis = endDate.toUtcDateMillis() ?: return null
    if (endMillis < startMillis) return null
    return TimeUnit.MILLISECONDS.toDays(endMillis - startMillis) + 1
}

fun calculateEffectiveLeaveDays(
    startDate: String,
    endDate: String,
    holidayDates: Set<String>
): Long? {
    val startMillis = startDate.toUtcDateMillis() ?: return null
    val endMillis = endDate.toUtcDateMillis() ?: return null
    if (endMillis < startMillis) return null
    val dayMillis = TimeUnit.DAYS.toMillis(1)
    var count = 0L
    var cursor = startMillis
    while (cursor <= endMillis) {
        val iso = cursor.toIsoDateUtc()
        if (iso !in holidayDates) {
            count++
        }
        cursor += dayMillis
    }
    return count
}

data class MonthFilterOption(
    val key: String, // Format: "yyyy-MM"
    val label: String // Contoh: "Des 2026"
)

fun monthDateRange(yearMonth: String): Pair<String, String>? {
    val match = Regex("^(\\d{4})-(\\d{2})$").matchEntire(yearMonth.trim()) ?: return null
    val year = match.groupValues[1].toIntOrNull() ?: return null
    val month = match.groupValues[2].toIntOrNull() ?: return null
    if (month !in 1..12) return null

    val start = String.format(Locale.US, "%04d-%02d-01", year, month)
    val nextYear = if (month == 12) year + 1 else year
    val nextMonth = if (month == 12) 1 else month + 1
    val exclusiveEnd = String.format(Locale.US, "%04d-%02d-01", nextYear, nextMonth)
    return start to exclusiveEnd
}

fun getRecentMonthOptions(
    count: Int = 6,
    baseCalendar: Calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"))
): List<MonthFilterOption> {
    if (count <= 0) return emptyList()
    val localeID = Locale.Builder().setLanguage("id").setRegion("ID").build()
    val keyFormatter = SimpleDateFormat("yyyy-MM", Locale.US).apply {
        timeZone = baseCalendar.timeZone
    }
    val labelFormatter = SimpleDateFormat("MMM yyyy", localeID).apply {
        timeZone = baseCalendar.timeZone
    }
    val cursor = (baseCalendar.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
    }
    return buildList {
        repeat(count) {
            val date = cursor.time
            add(
                MonthFilterOption(
                    key = keyFormatter.format(date),
                    label = labelFormatter.format(date)
                )
            )
            cursor.add(Calendar.MONTH, -1)
        }
    }
}

private val TIME_HHMM_REGEX = Regex("^([01][0-9]|2[0-3]):([0-5][0-9])$")

fun isValidTimeHHmm(value: String): Boolean = TIME_HHMM_REGEX.matches(value.trim())

fun parseTimeHourMinute(value: String): Pair<Int, Int>? {
    val match = TIME_HHMM_REGEX.matchEntire(value.trim()) ?: return null
    val hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].toIntOrNull() ?: return null
    return hour to minute
}

fun formatTimeHHmm(hour: Int, minute: Int): String {
    val safeHour = hour.coerceIn(0, 23)
    val safeMinute = minute.coerceIn(0, 59)
    return String.format(Locale.US, "%02d:%02d", safeHour, safeMinute)
}

fun parseRadiusMeters(input: String): Float? {
    val parsed = input.trim().replace(',', '.').toFloatOrNull() ?: return null
    return if (parsed in 10f..50000f) parsed else null
}

fun parseLateToleranceMinutes(input: String): Int? {
    val parsed = input.trim().toIntOrNull() ?: return null
    return if (parsed in 0..180) parsed else null
}

fun calculateOvertimeMinutes(startTime: String, endTime: String): Int? {
    val start = parseTimeHourMinute(startTime) ?: return null
    val end = parseTimeHourMinute(endTime) ?: return null
    val startMinutes = start.first * 60 + start.second
    val endMinutes = end.first * 60 + end.second
    val diff = endMinutes - startMinutes
    return if (diff in 1..720) diff else null
}

fun calculateOvertimeEstimatedPay(durationMinutes: Int, hourlyRate: Long): Long {
    if (durationMinutes <= 0 || hourlyRate <= 0L) return 0L
    return kotlin.math.round((durationMinutes / 60.0) * hourlyRate).toLong()
}

fun formatDurationMinutes(minutes: Int): String {
    if (minutes <= 0) return "0 mnt"
    val hours = minutes / 60
    val rem = minutes % 60
    return when {
        hours > 0 && rem > 0 -> "$hours jam $rem mnt"
        hours > 0 -> "$hours jam"
        else -> "$rem mnt"
    }
}
