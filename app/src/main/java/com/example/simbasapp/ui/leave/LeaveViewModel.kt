package com.example.simbasapp.ui.leave

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.HolidayItem
import com.example.simbasapp.data.remote.response.LeaveBalanceItem
import com.example.simbasapp.data.remote.response.LeaveItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class LeaveViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _leavesState = MutableStateFlow<Result<List<LeaveItem>>>(Result.Loading)
    val leavesState: StateFlow<Result<List<LeaveItem>>> = _leavesState

    private val _leaveBalanceState = MutableStateFlow<Result<LeaveBalanceItem>>(Result.Loading)
    val leaveBalanceState: StateFlow<Result<LeaveBalanceItem>> = _leaveBalanceState

    private val _holidaysState = MutableStateFlow<Result<List<HolidayItem>>>(Result.Loading)
    val holidaysState: StateFlow<Result<List<HolidayItem>>> = _holidaysState

    private val _submitState = MutableStateFlow<Result<String>?>(null)
    val submitState: StateFlow<Result<String>?> = _submitState

    private val _cancelState = MutableStateFlow<Result<String>?>(null)
    val cancelState: StateFlow<Result<String>?> = _cancelState

    private var activeBalanceYear: Int? = null

    init {
        loadMyLeaves()
        loadMyLeaveBalance()
        loadHolidays()
    }

    fun loadHolidays() {
        viewModelScope.launch {
            repository.getHolidays(year = null).collect { result ->
                if (result !is Result.Loading || _holidaysState.value !is Result.Success) {
                    _holidaysState.value = result
                }
            }
        }
    }

    fun loadMyLeaves() {
        viewModelScope.launch {
            repository.getMyLeaves().collect { result ->
                if (result !is Result.Loading || _leavesState.value !is Result.Success) {
                    _leavesState.value = result
                }
            }
        }
    }

    fun loadMyLeaveBalance(year: Int? = activeBalanceYear) {
        activeBalanceYear = year
        viewModelScope.launch {
            repository.getMyLeaveBalance(year).collect { result ->
                if (result !is Result.Loading || _leaveBalanceState.value !is Result.Success) {
                    _leaveBalanceState.value = result
                }
            }
        }
    }

    fun submitLeave(
        leaveType: String,
        startDate: String,
        endDate: String,
        reason: String,
        attachmentFile: File?
    ) {
        viewModelScope.launch {
            repository.submitLeave(leaveType, startDate, endDate, reason, attachmentFile).collect { result ->
                _submitState.value = result
                if (result is Result.Success) {
                    loadMyLeaves()
                    loadMyLeaveBalance()
                }
            }
        }
    }

    fun resetSubmitState() {
        _submitState.value = null
    }

    fun cancelLeave(leaveId: String) {
        viewModelScope.launch {
            repository.cancelLeave(leaveId).collect { result ->
                _cancelState.value = result
                if (result is Result.Success) {
                    loadMyLeaves()
                    loadMyLeaveBalance()
                }
            }
        }
    }

    fun resetCancelState() {
        _cancelState.value = null
    }
}