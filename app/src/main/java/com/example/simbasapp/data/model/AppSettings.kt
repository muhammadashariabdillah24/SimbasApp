package com.example.simbasapp.data.model

import com.example.simbasapp.utils.LocationUtils

data class AppSettings(
    val reminderEnabled: Boolean = true,
    val geofenceEnabled: Boolean = true,
    val officeName: String = LocationUtils.DEFAULT_OFFICE_NAME,
    val officeLatitude: Double = LocationUtils.DEFAULT_OFFICE_LATITUDE,
    val officeLongitude: Double = LocationUtils.DEFAULT_OFFICE_LONGITUDE,
    val officeRadiusMeters: Float = LocationUtils.DEFAULT_OFFICE_RADIUS_METERS,
    val workStartTime: String = "09:00",
    val workEndTime: String = "17:00",
    val lateToleranceMinutes: Int = 0,
    val overtimeHourlyRate: Long = 50000L
)
