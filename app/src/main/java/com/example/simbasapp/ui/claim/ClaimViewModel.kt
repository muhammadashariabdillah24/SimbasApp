package com.example.simbasapp.ui.claim

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.model.AppSettings
import com.example.simbasapp.data.remote.response.OvertimeItem
import com.example.simbasapp.data.remote.response.ReimbursementItem
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class ClaimTab {
    OVERTIME,
    REIMBURSEMENT
}

class ClaimViewModel(private val repository: SimbasRepository) : ViewModel() {

    val appSettings: StateFlow<AppSettings> = repository.getAppSettings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettings()
        )

    private val _selectedTab = MutableStateFlow(ClaimTab.OVERTIME)
    val selectedTab: StateFlow<ClaimTab> = _selectedTab

    private val _overtimesState = MutableStateFlow<Result<List<OvertimeItem>>>(Result.Loading)
    val overtimesState: StateFlow<Result<List<OvertimeItem>>> = _overtimesState

    private val _reimbursementsState = MutableStateFlow<Result<List<ReimbursementItem>>>(Result.Loading)
    val reimbursementsState: StateFlow<Result<List<ReimbursementItem>>> = _reimbursementsState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _submitState = MutableStateFlow<Result<String>?>(null)
    val submitState: StateFlow<Result<String>?> = _submitState

    private val _cancelState = MutableStateFlow<Result<String>?>(null)
    val cancelState: StateFlow<Result<String>?> = _cancelState

    init {
        loadAll(manual = false)
    }

    fun selectTab(tab: ClaimTab) {
        _selectedTab.value = tab
    }

    fun loadAll(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                coroutineScope {
                    launch { repository.refreshAppSettings() }
                    launch { fetchOvertimes() }
                    launch { fetchReimbursements() }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    private suspend fun fetchOvertimes() {
        repository.getMyOvertimes().collect { result ->
            if (result !is Result.Loading || _overtimesState.value !is Result.Success) {
                _overtimesState.value = result
            }
        }
    }

    private suspend fun fetchReimbursements() {
        repository.getMyReimbursements().collect { result ->
            if (result !is Result.Loading || _reimbursementsState.value !is Result.Success) {
                _reimbursementsState.value = result
            }
        }
    }

    fun submitOvertime(
        overtimeDate: String,
        startTime: String,
        endTime: String,
        reason: String,
        attachmentFile: File?
    ) {
        viewModelScope.launch {
            repository.submitOvertime(overtimeDate, startTime, endTime, reason, attachmentFile)
                .collect { result ->
                    _submitState.value = result
                    if (result is Result.Success) {
                        loadAll(manual = false)
                    }
                }
        }
    }

    fun cancelOvertime(overtimeId: String) {
        viewModelScope.launch {
            repository.cancelOvertime(overtimeId).collect { result ->
                _cancelState.value = result
                if (result is Result.Success) {
                    loadAll(manual = false)
                }
            }
        }
    }

    fun submitReimbursement(
        expenseDate: String,
        category: String,
        title: String,
        amount: Long,
        description: String,
        receiptFile: File?
    ) {
        viewModelScope.launch {
            repository.submitReimbursement(
                expenseDate = expenseDate,
                category = category,
                title = title,
                amount = amount,
                description = description,
                receiptFile = receiptFile
            ).collect { result ->
                _submitState.value = result
                if (result is Result.Success) {
                    loadAll(manual = false)
                }
            }
        }
    }

    fun cancelReimbursement(reimbursementId: String) {
        viewModelScope.launch {
            repository.cancelReimbursement(reimbursementId).collect { result ->
                _cancelState.value = result
                if (result is Result.Success) {
                    loadAll(manual = false)
                }
            }
        }
    }

    fun resetSubmitState() {
        _submitState.value = null
    }

    fun resetCancelState() {
        _cancelState.value = null
    }
}
