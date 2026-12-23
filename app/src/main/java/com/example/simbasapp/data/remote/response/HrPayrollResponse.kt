package com.example.simbasapp.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HrPayrollPreview(
    @SerialName("user_id") val userId: String,
    @SerialName("employee_name") val employeeName: String,
    @SerialName("employee_code") val employeeCode: String = "",
    @SerialName("department") val department: String,
    @SerialName("base_salary") val baseSalary: Long = 0L,
    @SerialName("default_allowances") val defaultAllowances: Long = 0L,
    @SerialName("approved_overtime_pay") val approvedOvertimePay: Long = 0L,
    @SerialName("approved_overtime_count") val approvedOvertimeCount: Int = 0,
    @SerialName("approved_reimbursement_total") val approvedReimbursementTotal: Long = 0L,
    @SerialName("approved_reimbursement_count") val approvedReimbursementCount: Int = 0
)