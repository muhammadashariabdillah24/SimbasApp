package com.example.simbasapp.ui.approval

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.ApprovalDetail
import com.example.simbasapp.data.remote.response.AttendanceCorrectionApprovalDetail
import com.example.simbasapp.data.remote.response.AttendanceCorrectionItem
import com.example.simbasapp.data.remote.response.LeaveItem
import com.example.simbasapp.data.remote.response.OvertimeApprovalDetail
import com.example.simbasapp.data.remote.response.OvertimeItem
import com.example.simbasapp.data.remote.response.ReimbursementApprovalDetail
import com.example.simbasapp.data.remote.response.ReimbursementItem
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class ApprovalCategory(val label: String) {
    LEAVES("Izin & Cuti"),
    CORRECTIONS("Koreksi Absen"),
    OVERTIMES("Lembur"),
    REIMBURSEMENTS("Reimbursement")
}

class ApprovalViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _selectedCategory = MutableStateFlow(ApprovalCategory.LEAVES)
    val selectedCategory: StateFlow<ApprovalCategory> = _selectedCategory

    private val _selectedStatusFilter = MutableStateFlow("PENDING")
    val selectedStatusFilter: StateFlow<String> = _selectedStatusFilter

    private val _approvalsState = MutableStateFlow<Result<List<LeaveItem>>>(Result.Loading)
    val approvalsState: StateFlow<Result<List<LeaveItem>>> = _approvalsState

    private val _correctionApprovalsState = MutableStateFlow<Result<List<AttendanceCorrectionItem>>>(Result.Loading)
    val correctionApprovalsState: StateFlow<Result<List<AttendanceCorrectionItem>>> = _correctionApprovalsState

    private val _overtimeApprovalsState = MutableStateFlow<Result<List<OvertimeItem>>>(Result.Loading)
    val overtimeApprovalsState: StateFlow<Result<List<OvertimeItem>>> = _overtimeApprovalsState

    private val _reimbursementApprovalsState = MutableStateFlow<Result<List<ReimbursementItem>>>(Result.Loading)
    val reimbursementApprovalsState: StateFlow<Result<List<ReimbursementItem>>> = _reimbursementApprovalsState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _detailState = MutableStateFlow<Result<ApprovalDetail>>(Result.Loading)
    val detailState: StateFlow<Result<ApprovalDetail>> = _detailState

    private val _correctionDetailState = MutableStateFlow<Result<AttendanceCorrectionApprovalDetail>>(Result.Loading)
    val correctionDetailState: StateFlow<Result<AttendanceCorrectionApprovalDetail>> = _correctionDetailState

    private val _overtimeDetailState = MutableStateFlow<Result<OvertimeApprovalDetail>>(Result.Loading)
    val overtimeDetailState: StateFlow<Result<OvertimeApprovalDetail>> = _overtimeDetailState

    private val _reimbursementDetailState = MutableStateFlow<Result<ReimbursementApprovalDetail>>(Result.Loading)
    val reimbursementDetailState: StateFlow<Result<ReimbursementApprovalDetail>> = _reimbursementDetailState

    private val _decisionState = MutableStateFlow<Result<String>?>(null)
    val decisionState: StateFlow<Result<String>?> = _decisionState

    init {
        loadAllApprovals(manual = false)
    }

    fun selectCategory(category: ApprovalCategory) {
        if (_selectedCategory.value == category) return
        _selectedCategory.value = category
        loadActiveCategory(manual = false)
    }

    fun loadAllApprovals(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                val status = _selectedStatusFilter.value
                coroutineScope {
                    launch { fetchLeaveApprovals(status) }
                    launch { fetchCorrectionApprovals(status) }
                    launch { fetchOvertimeApprovals(status) }
                    launch { fetchReimbursementApprovals(status) }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    fun loadApprovals(manual: Boolean = false) {
        loadActiveCategory(manual)
    }

    private fun loadActiveCategory(manual: Boolean) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                val status = _selectedStatusFilter.value
                when (_selectedCategory.value) {
                    ApprovalCategory.LEAVES -> fetchLeaveApprovals(status)
                    ApprovalCategory.CORRECTIONS -> fetchCorrectionApprovals(status)
                    ApprovalCategory.OVERTIMES -> fetchOvertimeApprovals(status)
                    ApprovalCategory.REIMBURSEMENTS -> fetchReimbursementApprovals(status)
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    private suspend fun fetchLeaveApprovals(status: String) {
        repository.getApprovals(status).collect { result ->
            if (result !is Result.Loading || _approvalsState.value !is Result.Success) {
                _approvalsState.value = result
            }
        }
    }

    private suspend fun fetchCorrectionApprovals(status: String) {
        repository.getCorrectionApprovals(status).collect { result ->
            if (result !is Result.Loading || _correctionApprovalsState.value !is Result.Success) {
                _correctionApprovalsState.value = result
            }
        }
    }

    private suspend fun fetchOvertimeApprovals(status: String) {
        repository.getOvertimeApprovals(status).collect { result ->
            if (result !is Result.Loading || _overtimeApprovalsState.value !is Result.Success) {
                _overtimeApprovalsState.value = result
            }
        }
    }

    private suspend fun fetchReimbursementApprovals(status: String) {
        repository.getReimbursementApprovals(status).collect { result ->
            if (result !is Result.Loading || _reimbursementApprovalsState.value !is Result.Success) {
                _reimbursementApprovalsState.value = result
            }
        }
    }

    fun selectStatusFilter(status: String) {
        if (_selectedStatusFilter.value == status) return
        _selectedStatusFilter.value = status
        _approvalsState.value = Result.Loading
        _correctionApprovalsState.value = Result.Loading
        _overtimeApprovalsState.value = Result.Loading
        _reimbursementApprovalsState.value = Result.Loading
        loadAllApprovals(manual = false)
    }

    fun loadApprovalDetail(leaveId: String) {
        viewModelScope.launch {
            repository.getApprovalDetail(leaveId).collect { result ->
                _detailState.value = result
            }
        }
    }

    fun loadCorrectionApprovalDetail(correctionId: String) {
        viewModelScope.launch {
            repository.getCorrectionApprovalDetail(correctionId).collect { result ->
                _correctionDetailState.value = result
            }
        }
    }

    fun loadOvertimeApprovalDetail(overtimeId: String) {
        viewModelScope.launch {
            repository.getOvertimeApprovalDetail(overtimeId).collect { result ->
                _overtimeDetailState.value = result
            }
        }
    }

    fun loadReimbursementApprovalDetail(reimbursementId: String) {
        viewModelScope.launch {
            repository.getReimbursementApprovalDetail(reimbursementId).collect { result ->
                _reimbursementDetailState.value = result
            }
        }
    }

    fun decideLeave(leaveId: String, status: String, note: String? = null) {
        viewModelScope.launch {
            repository.decideLeave(leaveId, status, note).collect { result ->
                _decisionState.value = result
                if (result is Result.Success) {
                    loadAllApprovals(manual = false)
                }
            }
        }
    }

    fun decideCorrection(correctionId: String, status: String, note: String? = null) {
        viewModelScope.launch {
            repository.decideAttendanceCorrection(correctionId, status, note).collect { result ->
                _decisionState.value = result
                if (result is Result.Success) {
                    loadAllApprovals(manual = false)
                }
            }
        }
    }

    fun decideOvertime(overtimeId: String, status: String, note: String? = null) {
        viewModelScope.launch {
            repository.decideOvertime(overtimeId, status, note).collect { result ->
                _decisionState.value = result
                if (result is Result.Success) {
                    loadAllApprovals(manual = false)
                }
            }
        }
    }

    fun decideReimbursement(reimbursementId: String, status: String, note: String? = null) {
        viewModelScope.launch {
            repository.decideReimbursement(reimbursementId, status, note).collect { result ->
                _decisionState.value = result
                if (result is Result.Success) {
                    loadAllApprovals(manual = false)
                }
            }
        }
    }

    fun resetDecisionState() {
        _decisionState.value = null
    }
}
