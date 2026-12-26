package com.example.simbasapp

import com.example.simbasapp.data.remote.response.OfficeSettingsDto
import com.example.simbasapp.data.remote.response.UserSettingsDto
import com.example.simbasapp.data.remote.supabase.SupabaseClientProvider
import com.example.simbasapp.ui.home.resolveAttendanceActionState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndAttendanceTest {

    @Test
    fun userSettingsDto_serializesDefaultTrueReminderEnabled() {
        val jsonText = SupabaseClientProvider.supabaseJson.encodeToString(
            UserSettingsDto(userId = "user-123", reminderEnabled = true)
        )
        val jsonObj = SupabaseClientProvider.supabaseJson.parseToJsonElement(jsonText).jsonObject
        assertTrue(jsonObj.containsKey("reminder_enabled"))
        assertEquals("true", jsonObj["reminder_enabled"].toString())
        assertEquals("\"user-123\"", jsonObj["user_id"].toString())
    }

    @Test
    fun officeSettingsDto_serializesDefaultTrueGeofenceAndPrimaryKey() {
        val jsonText = SupabaseClientProvider.supabaseJson.encodeToString(
            OfficeSettingsDto(
                id = 1,
                geofenceEnabled = true,
                workStartTime = "09:00",
                workEndTime = "17:00",
                lateToleranceMinutes = 0
            )
        )
        val jsonObj = SupabaseClientProvider.supabaseJson.parseToJsonElement(jsonText).jsonObject
        assertEquals("1", jsonObj["id"].toString())
        assertEquals("true", jsonObj["geofence_enabled"].toString())
        assertEquals("\"09:00\"", jsonObj["work_start_time"].toString())
        assertEquals("\"17:00\"", jsonObj["work_end_time"].toString())
        assertEquals("0", jsonObj["late_tolerance_minutes"].toString())
    }

    @Test
    fun resolveAttendanceActionState_enablesClockInWhenReadyBeforeClockIn() {
        val state = resolveAttendanceActionState(
            isSubmitting = false,
            isFetchingLocation = false,
            hasSelfie = true,
            hasLocation = true,
            geofenceEnabled = false,
            isWithinOfficeRadius = false,
            officeRadiusMeters = 150,
            isTodayLoaded = true,
            hasClockedIn = false,
            hasClockedOut = false
        )
        assertTrue(state.canClockIn)
        assertFalse(state.canClockOut)
        assertTrue(state.isReady)
    }

    @Test
    fun resolveAttendanceActionState_enablesClockOutAfterClockIn() {
        val state = resolveAttendanceActionState(
            isSubmitting = false,
            isFetchingLocation = false,
            hasSelfie = true,
            hasLocation = true,
            geofenceEnabled = true,
            isWithinOfficeRadius = true,
            officeRadiusMeters = 150,
            isTodayLoaded = true,
            hasClockedIn = true,
            hasClockedOut = false
        )
        assertFalse(state.canClockIn)
        assertTrue(state.canClockOut)
        assertTrue(state.isReady)
    }

    @Test
    fun resolveAttendanceActionState_disablesBothWhenOutOfRadiusOrMissingGps() {
        val missingGps = resolveAttendanceActionState(
            isSubmitting = false,
            isFetchingLocation = false,
            hasSelfie = true,
            hasLocation = false,
            geofenceEnabled = false,
            isWithinOfficeRadius = false,
            officeRadiusMeters = 150,
            isTodayLoaded = true,
            hasClockedIn = false,
            hasClockedOut = false
        )
        assertFalse(missingGps.canClockIn)
        assertFalse(missingGps.canClockOut)
        assertFalse(missingGps.isReady)

        val outsideGeofence = resolveAttendanceActionState(
            isSubmitting = false,
            isFetchingLocation = false,
            hasSelfie = true,
            hasLocation = true,
            geofenceEnabled = true,
            isWithinOfficeRadius = false,
            officeRadiusMeters = 150,
            isTodayLoaded = true,
            hasClockedIn = false,
            hasClockedOut = false
        )
        assertFalse(outsideGeofence.canClockIn)
        assertFalse(outsideGeofence.canClockOut)
        assertFalse(outsideGeofence.isReady)
    }

    @Test
    fun resolveAttendanceActionState_doesNotBlockWhenRefreshingWithExistingCoordinates() {
        val refreshingWithLocation = resolveAttendanceActionState(
            isSubmitting = false,
            isFetchingLocation = true,
            hasSelfie = true,
            hasLocation = true,
            geofenceEnabled = true,
            isWithinOfficeRadius = true,
            officeRadiusMeters = 150,
            isTodayLoaded = true,
            hasClockedIn = false,
            hasClockedOut = false
        )
        assertTrue(refreshingWithLocation.canClockIn)
        assertFalse(refreshingWithLocation.canClockOut)
        assertTrue(refreshingWithLocation.isReady)

        val fetchingWithoutLocation = resolveAttendanceActionState(
            isSubmitting = false,
            isFetchingLocation = true,
            hasSelfie = true,
            hasLocation = false,
            geofenceEnabled = false,
            isWithinOfficeRadius = false,
            officeRadiusMeters = 150,
            isTodayLoaded = true,
            hasClockedIn = false,
            hasClockedOut = false
        )
        assertFalse(fetchingWithoutLocation.canClockIn)
        assertFalse(fetchingWithoutLocation.canClockOut)
        assertFalse(fetchingWithoutLocation.isReady)
    }
}
