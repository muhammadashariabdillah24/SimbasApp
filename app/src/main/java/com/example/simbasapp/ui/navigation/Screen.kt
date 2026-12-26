package com.example.simbasapp.ui.navigation

sealed class Screen(val route: String) {
    data object Login : Screen("login")
    data object Home : Screen("home")
    data object AttendanceDetail : Screen("attendance_detail/{attendanceId}") {
        fun createRoute(attendanceId: String) = "attendance_detail/$attendanceId"
    }
    data object TeamAttendance : Screen("team_attendance")
    data object CorrectionList : Screen("correction_list")
    data object AddCorrection : Screen("add_correction?date={date}") {
        fun createRoute(date: String = "") = if (date.isBlank()) "add_correction" else "add_correction?date=$date"
    }
    data object HolidayCalendar : Screen("holiday_calendar")
    data object ClaimList : Screen("claim_list")
    data object AddOvertime : Screen("add_overtime")
    data object AddReimbursement : Screen("add_reimbursement")
    data object LeaveList : Screen("leave_list")
    data object AddLeave : Screen("add_leave")
    data object ApprovalList : Screen("approval_list")
    data object ApprovalDetail : Screen("approval_detail/{leaveId}") {
        fun createRoute(leaveId: String) = "approval_detail/$leaveId"
    }
    data object CorrectionApprovalDetail : Screen("correction_approval_detail/{correctionId}") {
        fun createRoute(correctionId: String) = "correction_approval_detail/$correctionId"
    }
    data object OvertimeApprovalDetail : Screen("overtime_approval_detail/{overtimeId}") {
        fun createRoute(overtimeId: String) = "overtime_approval_detail/$overtimeId"
    }
    data object ReimbursementApprovalDetail : Screen("reimbursement_approval_detail/{reimbursementId}") {
        fun createRoute(reimbursementId: String) = "reimbursement_approval_detail/$reimbursementId"
    }
    data object PayslipList : Screen("payslip_list")
    data object PayslipDetail : Screen("payslip_detail/{payslipId}") {
        fun createRoute(payslipId: String) = "payslip_detail/$payslipId"
    }
    data object Settings : Screen("settings")
    data object PayslipPdfViewer : Screen("payslip_pdf_viewer/{payslipId}") {
        fun createRoute(payslipId: String) = "payslip_pdf_viewer/$payslipId"
    }
    data object EmployeeDirectory : Screen("employee_directory")
    data object HrPayrollIssue : Screen("hr_payroll_issue?employeeId={employeeId}") {
        fun createRoute(employeeId: String = "") =
            if (employeeId.isBlank()) "hr_payroll_issue" else "hr_payroll_issue?employeeId=$employeeId"
    }
    data object Announcements : Screen("announcements")
}