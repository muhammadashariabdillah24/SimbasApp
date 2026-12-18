package com.example.simbasapp.ui.payslip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.PayslipSummary
import com.example.simbasapp.data.remote.response.PayslipWithExtras
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PayslipViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _payslipsState = MutableStateFlow<Result<List<PayslipSummary>>>(Result.Loading)
    val payslipsState: StateFlow<Result<List<PayslipSummary>>> = _payslipsState

    private val _detailState = MutableStateFlow<Result<PayslipWithExtras>>(Result.Loading)
    val detailState: StateFlow<Result<PayslipWithExtras>> = _detailState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    init {
        loadPayslips(manual = false)
    }

    fun loadPayslips(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                repository.getPayslips().collect { result ->
                    if (result !is Result.Loading || _payslipsState.value !is Result.Success) {
                        _payslipsState.value = result
                    }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    fun loadPayslipDetail(payslipId: String) {
        viewModelScope.launch {
            repository.getPayslipDetail(payslipId).collect { result ->
                _detailState.value = result
            }
        }
    }
}