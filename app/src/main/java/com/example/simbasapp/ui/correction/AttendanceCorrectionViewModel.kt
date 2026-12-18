package com.example.simbasapp.ui.correction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.AttendanceCorrectionItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class AttendanceCorrectionViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _correctionsState = MutableStateFlow<Result<List<AttendanceCorrectionItem>>>(Result.Loading)
    val correctionsState: StateFlow<Result<List<AttendanceCorrectionItem>>> = _correctionsState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _submitState = MutableStateFlow<Result<String>?>(null)
    val submitState: StateFlow<Result<String>?> = _submitState

    private val _cancelState = MutableStateFlow<Result<String>?>(null)
    val cancelState: StateFlow<Result<String>?> = _cancelState

    init {
        loadMyCorrections(manual = false)
    }

    fun loadMyCorrections(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                repository.getMyAttendanceCorrections().collect { result ->
                    if (result !is Result.Loading || _correctionsState.value !is Result.Success) {
                        _correctionsState.value = result
                    }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    fun submitCorrection(
        targetDate: String,
        correctionType: String,
        requestedClockIn: String?,
        requestedClockOut: String?,
        reason: String,
        attachmentFile: File?
    ) {
        viewModelScope.launch {
            repository.submitAttendanceCorrection(
                targetDate = targetDate,
                correctionType = correctionType,
                requestedClockIn = requestedClockIn,
                requestedClockOut = requestedClockOut,
                reason = reason,
                attachmentFile = attachmentFile
            ).collect { result ->
                _submitState.value = result
                if (result is Result.Success) {
                    loadMyCorrections(manual = false)
                }
            }
        }
    }

    fun resetSubmitState() {
        _submitState.value = null
    }

    fun cancelCorrection(correctionId: String) {
        viewModelScope.launch {
            repository.cancelAttendanceCorrection(correctionId).collect { result ->
                _cancelState.value = result
                if (result is Result.Success) {
                    loadMyCorrections(manual = false)
                }
            }
        }
    }

    fun resetCancelState() {
        _cancelState.value = null
    }
}
