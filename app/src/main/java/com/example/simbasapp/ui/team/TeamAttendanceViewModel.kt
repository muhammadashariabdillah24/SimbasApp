package com.example.simbasapp.ui.team

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.TeamAttendanceItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class TeamAttendanceViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _selectedDate = MutableStateFlow<String?>(null)
    val selectedDate: StateFlow<String?> = _selectedDate

    private val _teamState = MutableStateFlow<Result<List<TeamAttendanceItem>>>(Result.Loading)
    val teamState: StateFlow<Result<List<TeamAttendanceItem>>> = _teamState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    init {
        loadTeamAttendance(manual = false)
    }

    fun loadTeamAttendance(manual: Boolean = true) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                repository.getTeamAttendance(_selectedDate.value).collect { result ->
                    if (result !is Result.Loading || _teamState.value !is Result.Success) {
                        _teamState.value = result
                    }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    fun selectDate(date: String?) {
        if (_selectedDate.value == date) return
        _selectedDate.value = date
        _teamState.value = Result.Loading
        loadTeamAttendance(manual = false)
    }
}
