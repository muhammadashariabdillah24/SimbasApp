package com.example.simbasapp.data.remote.response

import com.example.simbasapp.utils.LocationUtils
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class OfficeSettingsDto(
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("id") val id: Int = 1,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("office_name") val officeName: String = LocationUtils.DEFAULT_OFFICE_NAME,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("latitude") val latitude: Double = LocationUtils.DEFAULT_OFFICE_LATITUDE,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("longitude") val longitude: Double = LocationUtils.DEFAULT_OFFICE_LONGITUDE,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("radius_meters") val radiusMeters: Float = LocationUtils.DEFAULT_OFFICE_RADIUS_METERS,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("geofence_enabled") val geofenceEnabled: Boolean = true,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("work_start_time") val workStartTime: String = "09:00",
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("work_end_time") val workEndTime: String = "17:00",
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("late_tolerance_minutes") val lateToleranceMinutes: Int = 0,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("overtime_hourly_rate") val overtimeHourlyRate: Long = 50000L,
    @SerialName("updated_by") val updatedBy: String? = null
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UserSettingsDto(
    @SerialName("user_id") val userId: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("reminder_enabled") val reminderEnabled: Boolean = true
)
