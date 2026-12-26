package com.example.simbasapp

import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.TeamAttendanceItem
import com.example.simbasapp.data.remote.response.announcementCategoryLabel
import com.example.simbasapp.data.remote.response.summarizeTeamAttendance
import com.example.simbasapp.utils.LocationUtils
import com.example.simbasapp.utils.calculateEffectiveLeaveDays
import com.example.simbasapp.utils.calculateLeaveDays
import com.example.simbasapp.utils.calculateOvertimeEstimatedPay
import com.example.simbasapp.utils.calculateOvertimeMinutes
import com.example.simbasapp.utils.formatDurationMinutes
import com.example.simbasapp.utils.formatTimeHHmm
import com.example.simbasapp.utils.getIndonesianGreeting
import com.example.simbasapp.utils.getRecentMonthOptions
import com.example.simbasapp.utils.isValidTimeHHmm
import com.example.simbasapp.utils.monthDateRange
import com.example.simbasapp.utils.parseLateToleranceMinutes
import com.example.simbasapp.utils.parseRadiusMeters
import com.example.simbasapp.utils.parseTimeHourMinute
import com.example.simbasapp.utils.toFormattedDateTime
import com.example.simbasapp.utils.toInitials
import com.example.simbasapp.utils.toIsoDateUtc
import com.example.simbasapp.utils.toUtcDateMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ExtensionsTest {
    @Test
    fun getIndonesianGreeting_returnsCorrectTimeOfDay() {
        assertEquals("Selamat Pagi", getIndonesianGreeting(8))
        assertEquals("Selamat Siang", getIndonesianGreeting(12))
        assertEquals("Selamat Sore", getIndonesianGreeting(15))
        assertEquals("Selamat Malam", getIndonesianGreeting(20))
        assertEquals("Selamat Malam", getIndonesianGreeting(2))
    }

    @Test
    fun toInitials_formatsNamesCorrectly() {
        assertEquals("BS", "Budi Santoso".toInitials())
        assertEquals("SA", "Siti Aminah".toInitials())
        assertEquals("AP", "Andi Pratama".toInitials())
        assertEquals("HR", "HR".toInitials())
        assertEquals("?", "   ".toInitials())
    }

    @Test
    fun utcDateConversion_roundTripsIsoDateWithoutTimezoneShift() {
        val millis = "2026-12-17".toUtcDateMillis()
        assertNotNull(millis)
        assertEquals("2026-12-17", millis!!.toIsoDateUtc())
        assertNull("".toUtcDateMillis())
        assertNull("17-12-2026".toUtcDateMillis())
    }

    @Test
    fun allowedApplicantRolesForApprover_enforcesHrAndManagerSeparation() {
        assertEquals(setOf("EMPLOYEE", "MANAGER"), SimbasRepository.allowedApplicantRolesForApprover("HR"))
        assertEquals(setOf("HR"), SimbasRepository.allowedApplicantRolesForApprover("MANAGER"))
        assertEquals(emptySet<String>(), SimbasRepository.allowedApplicantRolesForApprover("EMPLOYEE"))
    }

    @Test
    fun calculateLeaveDays_countsInclusiveDays() {
        assertEquals(1L, calculateLeaveDays("2026-12-17", "2026-12-17"))
        assertEquals(3L, calculateLeaveDays("2026-12-24", "2026-12-26"))
        assertNull(calculateLeaveDays("2026-12-26", "2026-12-24"))
    }

    @Test
    fun toFormattedDateTime_convertsUtcIsoToWib() {
        assertEquals("17 Des 2026, 11:15 WIB", "2026-12-17T04:15:30.123456+00:00".toFormattedDateTime())
        assertEquals("-", "".toFormattedDateTime())
    }

    @Test
    fun isWithinRadius_validatesOfficeGeofenceThreshold() {
        assertEquals(true, LocationUtils.isWithinRadius(0f, 150f))
        assertEquals(true, LocationUtils.isWithinRadius(150f, 150f))
        assertEquals(false, LocationUtils.isWithinRadius(150.1f, 150f))
    }

    @Test
    fun monthDateRange_computesInclusiveStartAndExclusiveEnd() {
        assertEquals("2026-12-01" to "2027-01-01", monthDateRange("2026-12"))
        assertEquals("2026-02-01" to "2026-03-01", monthDateRange("2026-02"))
        assertNull(monthDateRange("2026-13"))
        assertNull(monthDateRange("invalid"))
    }

    @Test
    fun getRecentMonthOptions_generatesDescendingMonths() {
        val base = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta")).apply {
            set(2026, Calendar.JANUARY, 15, 10, 0, 0)
        }
        val options = getRecentMonthOptions(count = 3, baseCalendar = base)
        assertEquals(listOf("2026-01", "2025-12", "2025-11"), options.map { it.key })
    }

    @Test
    fun officeSettingsValidators_validateTimeRadiusAndTolerance() {
        assertEquals(true, isValidTimeHHmm("09:00"))
        assertEquals(true, isValidTimeHHmm("23:59"))
        assertEquals(false, isValidTimeHHmm("24:00"))
        assertEquals(false, isValidTimeHHmm("9:00"))
        assertEquals(9 to 30, parseTimeHourMinute("09:30"))
        assertEquals("08:05", formatTimeHHmm(8, 5))

        assertEquals(150f, parseRadiusMeters("150"))
        assertEquals(250.5f, parseRadiusMeters("250,5"))
        assertNull(parseRadiusMeters("5"))
        assertNull(parseRadiusMeters("abc"))

        assertEquals(0, parseLateToleranceMinutes("0"))
        assertEquals(15, parseLateToleranceMinutes("15"))
        assertNull(parseLateToleranceMinutes("-1"))
        assertNull(parseLateToleranceMinutes("200"))
    }

    @Test
    fun summarizeTeamAttendance_countsEachStatusCorrectly() {
        val sample = listOf(
            TeamAttendanceItem("1", null, "A", "IT", "EMPLOYEE", teamStatus = "ON_TIME"),
            TeamAttendanceItem("2", null, "B", "IT", "EMPLOYEE", teamStatus = "LATE"),
            TeamAttendanceItem("3", null, "C", "HR", "HR", teamStatus = "ON_LEAVE"),
            TeamAttendanceItem("4", null, "D", "Ops", "EMPLOYEE", teamStatus = "NOT_CLOCKED_IN"),
            TeamAttendanceItem("5", null, "E", "Ops", "EMPLOYEE", teamStatus = "ABSENT")
        )
        val summary = sample.summarizeTeamAttendance()
        assertEquals(5, summary.total)
        assertEquals(1, summary.onTime)
        assertEquals(1, summary.late)
        assertEquals(1, summary.onLeave)
        assertEquals(2, summary.notClockedIn)
    }

    @Test
    fun calculateEffectiveLeaveDays_excludesCompanyAndNationalHolidays() {
        val holidays = setOf("2026-12-25", "2026-12-26")
        assertEquals(1L, calculateEffectiveLeaveDays("2026-12-24", "2026-12-26", holidays))
        assertEquals(0L, calculateEffectiveLeaveDays("2026-12-25", "2026-12-25", holidays))
        assertEquals(3L, calculateLeaveDays("2026-12-24", "2026-12-26").let {
            calculateEffectiveLeaveDays("2026-12-24", "2026-12-26", emptySet())
        })
        assertNull(calculateEffectiveLeaveDays("2026-12-26", "2026-12-24", holidays))
    }

    @Test
    fun overtimeCalculations_computeMinutesAndEstimatedPay() {
        assertEquals(150, calculateOvertimeMinutes("17:30", "20:00"))
        assertNull(calculateOvertimeMinutes("20:00", "17:30"))
        assertNull(calculateOvertimeMinutes("18:00", "18:00"))
        assertEquals(125000L, calculateOvertimeEstimatedPay(150, 50000L))
        assertEquals("2 jam 30 mnt", formatDurationMinutes(150))
        assertEquals("2 jam", formatDurationMinutes(120))
    }

    @Test
    fun announcementCategoryLabel_formatsCategoriesInIndonesian() {
        assertEquals("Penting", announcementCategoryLabel("PENTING"))
        assertEquals("Kebijakan HR", announcementCategoryLabel("HR_KEBIJAKAN"))
        assertEquals("Acara", announcementCategoryLabel("ACARA"))
        assertEquals("Umum", announcementCategoryLabel("UMUM"))
        assertEquals("Umum", announcementCategoryLabel("other"))
    }
}
