package com.example.simbasapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.model.AppSettings
import com.example.simbasapp.data.model.UserModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val repository: SimbasRepository) : ViewModel() {
    init {
        viewModelScope.launch {
            repository.observeAndSyncAuthSession()
        }
    }

    val userSession: StateFlow<UserModel?> = repository.getSession()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val appSettings: StateFlow<AppSettings> = repository.getAppSettings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettings()
        )
}
