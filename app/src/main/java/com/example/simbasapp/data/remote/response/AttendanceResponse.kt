package com.example.simbasapp.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AttendanceItem(
    @SerialName("id") val id: String,
    @SerialName("date") val date: String,
    @SerialName("clock_in") val clockIn: String? = null,
    @SerialName("clock_out") val clockOut: String? = null,
    @SerialName("status") val status: String, // "ON_TIME", "LATE", "ABSENT"
    @SerialName("location_name") val locationName: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("clock_out_latitude") val clockOutLatitude: Double? = null,
    @SerialName("clock_out_longitude") val clockOutLongitude: Double? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("clock_out_photo_url") val clockOutPhotoUrl: String? = null
)

@Serializable
data class TeamAttendanceItem(
    @SerialName("user_id") val userId: String,
    @SerialName("employee_code") val employeeCode: String? = null,
    @SerialName("employee_name") val employeeName: String,
    @SerialName("department") val department: String,
    @SerialName("role") val role: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("attendance_id") val attendanceId: String? = null,
    @SerialName("attendance_date") val attendanceDate: String = "",
    @SerialName("clock_in") val clockIn: String? = null,
    @SerialName("clock_out") val clockOut: String? = null,
    @SerialName("team_status") val teamStatus: String, // "ON_TIME", "LATE", "ABSENT", "ON_LEAVE", "NOT_CLOCKED_IN"
    @SerialName("location_name") val locationName: String? = null,
    @SerialName("leave_type") val leaveType: String? = null
)

data class TeamAttendanceSummary(
    val total: Int = 0,
    val onTime: Int = 0,
    val late: Int = 0,
    val onLeave: Int = 0,
    val notClockedIn: Int = 0
)

fun List<TeamAttendanceItem>.summarizeTeamAttendance(): TeamAttendanceSummary {
    var onTime = 0
    var late = 0
    var onLeave = 0
    var notClockedIn = 0
    forEach { item ->
        when (item.teamStatus.uppercase()) {
            "ON_TIME" -> onTime++
            "LATE" -> late++
            "ON_LEAVE" -> onLeave++
            else -> notClockedIn++
        }
    }
    return TeamAttendanceSummary(
        total = size,
        onTime = onTime,
        late = late,
        onLeave = onLeave,
        notClockedIn = notClockedIn
    )
}

@Serializable
data class AttendanceCorrectionItem(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("employee_name") val employeeName: String = "",
    @SerialName("department") val department: String = "",
    @SerialName("target_date") val targetDate: String,
    @SerialName("correction_type") val correctionType: String, // "CLOCK_IN", "CLOCK_OUT", "BOTH"
    @SerialName("requested_clock_in") val requestedClockIn: String? = null,
    @SerialName("requested_clock_out") val requestedClockOut: String? = null,
    @SerialName("reason") val reason: String,
    @SerialName("attachment_url") val attachmentUrl: String? = null,
    @SerialName("status") val status: String = "PENDING", // "PENDING", "APPROVED", "REJECTED", "CANCELLED"
    @SerialName("rejection_note") val rejectionNote: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

data class AttendanceCorrectionApprovalDetail(
    val correction: AttendanceCorrectionItem,
    val existingAttendance: AttendanceItem? = null,
    val applicantEmployeeCode: String? = null,
    val applicantEmail: String? = null,
    val applicantRole: String? = null,
    val applicantAvatarUrl: String? = null
)
