package com.example.simbasapp.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PayslipSummary(
    @SerialName("id") val id: String,
    @SerialName("period_label") val periodLabel: String, // Contoh: "Desember 2026"
    @SerialName("payment_date") val paymentDate: String,
    @SerialName("net_salary") val netSalary: Long
)

@Serializable
data class PayslipDetail(
    @SerialName("id") val id: String,
    @SerialName("period_label") val periodLabel: String,
    @SerialName("payment_date") val paymentDate: String = "",
    @SerialName("employee_name") val employeeName: String,
    @SerialName("employee_id") val employeeId: String,
    @SerialName("department") val department: String,
    @SerialName("base_salary") val baseSalary: Long,
    @SerialName("allowances") val allowances: Long,
    @SerialName("overtime_pay") val overtimePay: Long,
    @SerialName("deductions") val deductions: Long,
    @SerialName("tax_pph21") val taxPph21: Long,
    @SerialName("net_salary") val netSalary: Long,
    @SerialName("pdf_url") val pdfUrl: String = ""
)
