package com.example.simbasapp.ui.hr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.HrPayrollPreview
import com.example.simbasapp.data.remote.response.PayslipDetail
import com.example.simbasapp.data.remote.response.ProfileDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class HrManagementViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _employeesState = MutableStateFlow<Result<List<ProfileDto>>>(Result.Loading)
    val employeesState: StateFlow<Result<List<ProfileDto>>> = _employeesState

    private val _payrollPreviewState = MutableStateFlow<Result<HrPayrollPreview>?>(null)
    val payrollPreviewState: StateFlow<Result<HrPayrollPreview>?> = _payrollPreviewState

    private val _issuedPayslipsState = MutableStateFlow<Result<List<PayslipDetail>>>(Result.Loading)
    val issuedPayslipsState: StateFlow<Result<List<PayslipDetail>>> = _issuedPayslipsState

    private val _actionState = MutableStateFlow<Result<String>?>(null)
    val actionState: StateFlow<Result<String>?> = _actionState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    fun loadEmployees(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                repository.getAllEmployees().collect { result ->
                    if (result !is Result.Loading || _employeesState.value !is Result.Success) {
                        _employeesState.value = result
                    }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    fun updateEmployeeProfile(
        targetUserId: String,
        employeeCode: String?,
        name: String,
        department: String,
        role: String,
        baseSalary: Long,
        defaultAllowances: Long
    ) {
        viewModelScope.launch {
            repository.updateEmployeeProfileByHr(
                targetUserId = targetUserId,
                employeeCode = employeeCode,
                name = name,
                department = department,
                role = role,
                baseSalary = baseSalary,
                defaultAllowances = defaultAllowances
            ).collect { result ->
                _actionState.value = result
                if (result is Result.Success) {
                    loadEmployees(manual = false)
                }
            }
        }
    }

    fun loadPayrollPreview(targetUserId: String, yearMonth: String) {
        viewModelScope.launch {
            repository.getHrPayrollPreview(targetUserId, yearMonth).collect { result ->
                _payrollPreviewState.value = result
            }
        }
    }

    fun loadIssuedPayslips() {
        viewModelScope.launch {
            repository.getAllIssuedPayslipsForHr().collect { result ->
                _issuedPayslipsState.value = result
            }
        }
    }

    fun issuePayslip(
        targetUserId: String,
        periodLabel: String,
        paymentDate: String,
        baseSalary: Long,
        allowances: Long,
        overtimePay: Long,
        deductions: Long,
        taxPph21: Long
    ) {
        viewModelScope.launch {
            repository.issuePayslipByHr(
                targetUserId = targetUserId,
                periodLabel = periodLabel,
                paymentDate = paymentDate,
                baseSalary = baseSalary,
                allowances = allowances,
                overtimePay = overtimePay,
                deductions = deductions,
                taxPph21 = taxPph21
            ).collect { result ->
                _actionState.value = result
                if (result is Result.Success) {
                    loadIssuedPayslips()
                }
            }
        }
    }

    fun resetActionState() {
        _actionState.value = null
    }
}