package com.example.simbasapp.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LeaveItem(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("employee_name") val employeeName: String = "",
    @SerialName("department") val department: String = "",
    @SerialName("leave_type") val leaveType: String, // "SAKIT", "CUTI_TAHUNAN", "IZIN_PRIBADI"
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("reason") val reason: String,
    @SerialName("attachment_url") val attachmentUrl: String? = null,
    @SerialName("status") val status: String = "PENDING", // "PENDING", "APPROVED", "REJECTED", "CANCELLED"
    @SerialName("rejection_note") val rejectionNote: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class LeaveBalanceItem(
    @SerialName("user_id") val userId: String = "",
    @SerialName("year") val year: Int,
    @SerialName("annual_quota") val annualQuota: Int = 12,
    @SerialName("used_days") val usedDays: Int = 0,
    @SerialName("pending_days") val pendingDays: Int = 0,
    @SerialName("remaining_days") val remainingDays: Int = 12,
    @SerialName("available_days") val availableDays: Int = 12
)

@Serializable
data class HolidayItem(
    @SerialName("id") val id: String,
    @SerialName("holiday_date") val holidayDate: String,
    @SerialName("name") val name: String,
    @SerialName("is_collective_leave") val isCollectiveLeave: Boolean = false
)

data class ApprovalDetail(
    val leave: LeaveItem,
    val applicantEmployeeCode: String? = null,
    val applicantEmail: String? = null,
    val applicantRole: String? = null,
    val applicantAvatarUrl: String? = null,
    val applicantLeaveBalance: LeaveBalanceItem? = null
)
