package com.example.simbasapp.ui.holiday

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.HolidayItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class HolidayViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _selectedYear = MutableStateFlow<Int?>(null)
    val selectedYear: StateFlow<Int?> = _selectedYear

    private val _holidaysState = MutableStateFlow<Result<List<HolidayItem>>>(Result.Loading)
    val holidaysState: StateFlow<Result<List<HolidayItem>>> = _holidaysState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _actionState = MutableStateFlow<Result<String>?>(null)
    val actionState: StateFlow<Result<String>?> = _actionState

    init {
        loadHolidays(manual = false)
    }

    fun loadHolidays(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                repository.getHolidays(_selectedYear.value).collect { result ->
                    if (result !is Result.Loading || _holidaysState.value !is Result.Success) {
                        _holidaysState.value = result
                    }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    fun selectYear(year: Int?) {
        if (_selectedYear.value == year) return
        _selectedYear.value = year
        _holidaysState.value = Result.Loading
        loadHolidays(manual = false)
    }

    fun addHoliday(holidayDate: String, name: String, isCollectiveLeave: Boolean) {
        viewModelScope.launch {
            repository.addHoliday(holidayDate, name, isCollectiveLeave).collect { result ->
                _actionState.value = result
                if (result is Result.Success) {
                    loadHolidays(manual = false)
                }
            }
        }
    }

    fun deleteHoliday(holidayId: String) {
        viewModelScope.launch {
            repository.deleteHoliday(holidayId).collect { result ->
                _actionState.value = result
                if (result is Result.Success) {
                    loadHolidays(manual = false)
                }
            }
        }
    }

    fun resetActionState() {
        _actionState.value = null
    }
}
