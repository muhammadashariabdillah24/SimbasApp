package com.example.simbasapp.data.remote.response

import com.example.simbasapp.utils.LocationUtils
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OfficeSettingsDto(
    @SerialName("id") val id: Int = 1,
    @SerialName("office_name") val officeName: String = LocationUtils.DEFAULT_OFFICE_NAME,
    @SerialName("latitude") val latitude: Double = LocationUtils.DEFAULT_OFFICE_LATITUDE,
    @SerialName("longitude") val longitude: Double = LocationUtils.DEFAULT_OFFICE_LONGITUDE,
    @SerialName("radius_meters") val radiusMeters: Float = LocationUtils.DEFAULT_OFFICE_RADIUS_METERS,
    @SerialName("geofence_enabled") val geofenceEnabled: Boolean = true,
    @SerialName("work_start_time") val workStartTime: String = "09:00",
    @SerialName("work_end_time") val workEndTime: String = "17:00",
    @SerialName("late_tolerance_minutes") val lateToleranceMinutes: Int = 0,
    @SerialName("overtime_hourly_rate") val overtimeHourlyRate: Long = 50000L,
    @SerialName("updated_by") val updatedBy: String? = null
)

@Serializable
data class UserSettingsDto(
    @SerialName("user_id") val userId: String,
    @SerialName("reminder_enabled") val reminderEnabled: Boolean = true
)
