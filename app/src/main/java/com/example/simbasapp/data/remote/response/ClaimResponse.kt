package com.example.simbasapp.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OvertimeItem(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("employee_name") val employeeName: String = "",
    @SerialName("department") val department: String = "",
    @SerialName("overtime_date") val overtimeDate: String,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String,
    @SerialName("duration_minutes") val durationMinutes: Int = 0,
    @SerialName("hourly_rate") val hourlyRate: Long = 50000L,
    @SerialName("estimated_pay") val estimatedPay: Long = 0L,
    @SerialName("reason") val reason: String,
    @SerialName("attachment_url") val attachmentUrl: String? = null,
    @SerialName("status") val status: String = "PENDING", // "PENDING", "APPROVED", "REJECTED", "CANCELLED"
    @SerialName("rejection_note") val rejectionNote: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

data class OvertimeApprovalDetail(
    val overtime: OvertimeItem,
    val applicantEmployeeCode: String? = null,
    val applicantEmail: String? = null,
    val applicantRole: String? = null,
    val applicantAvatarUrl: String? = null
)

@Serializable
data class ReimbursementItem(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("employee_name") val employeeName: String = "",
    @SerialName("department") val department: String = "",
    @SerialName("expense_date") val expenseDate: String,
    @SerialName("category") val category: String, // "TRANSPORT", "KONSUMSI", "KESEHATAN", "PERALATAN_KERJA", "LAINNYA"
    @SerialName("title") val title: String,
    @SerialName("amount") val amount: Long,
    @SerialName("description") val description: String,
    @SerialName("receipt_url") val receiptUrl: String? = null,
    @SerialName("status") val status: String = "PENDING", // "PENDING", "APPROVED", "REJECTED", "CANCELLED"
    @SerialName("rejection_note") val rejectionNote: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

data class ReimbursementApprovalDetail(
    val reimbursement: ReimbursementItem,
    val applicantEmployeeCode: String? = null,
    val applicantEmail: String? = null,
    val applicantRole: String? = null,
    val applicantAvatarUrl: String? = null
)

data class PayslipWithExtras(
    val detail: PayslipDetail,
    val approvedOvertimes: List<OvertimeItem> = emptyList(),
    val approvedReimbursements: List<ReimbursementItem> = emptyList()
)
