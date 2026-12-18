package com.example.simbasapp.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.model.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class SettingsViewModel(private val repository: SimbasRepository) : ViewModel() {

    val appSettings: StateFlow<AppSettings> = repository.getAppSettings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettings()
        )

    private val _avatarUpdateState = MutableStateFlow<Result<String>?>(null)
    val avatarUpdateState: StateFlow<Result<String>?> = _avatarUpdateState

    private val _passwordUpdateState = MutableStateFlow<Result<String>?>(null)
    val passwordUpdateState: StateFlow<Result<String>?> = _passwordUpdateState

    private val _settingsActionState = MutableStateFlow<Result<String>?>(null)
    val settingsActionState: StateFlow<Result<String>?> = _settingsActionState

    init {
        refreshSettings()
    }

    fun refreshSettings() {
        viewModelScope.launch {
            repository.refreshAppSettings()
        }
    }

    fun updateProfileAvatar(photoFile: File) {
        viewModelScope.launch {
            repository.updateProfileAvatar(photoFile).collect { result ->
                _avatarUpdateState.value = result
            }
        }
    }

    fun resetAvatarUpdateState() {
        _avatarUpdateState.value = null
    }

    fun changePassword(newPassword: String) {
        viewModelScope.launch {
            repository.changePassword(newPassword).collect { result ->
                _passwordUpdateState.value = result
            }
        }
    }

    fun resetPasswordUpdateState() {
        _passwordUpdateState.value = null
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReminderEnabled(enabled).collect { result ->
                _settingsActionState.value = result
            }
        }
    }

    fun setGeofenceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setGeofenceEnabled(enabled).collect { result ->
                _settingsActionState.value = result
            }
        }
    }

    fun updateOfficeLocation(
        name: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float
    ) {
        viewModelScope.launch {
            repository.updateOfficeLocation(name, latitude, longitude, radiusMeters).collect { result ->
                _settingsActionState.value = result
            }
        }
    }

    fun updateOfficeConfiguration(
        officeName: String,
        radiusMeters: Float,
        workStartTime: String,
        workEndTime: String,
        lateToleranceMinutes: Int
    ) {
        viewModelScope.launch {
            repository.updateOfficeConfiguration(
                officeName = officeName,
                radiusMeters = radiusMeters,
                workStartTime = workStartTime,
                workEndTime = workEndTime,
                lateToleranceMinutes = lateToleranceMinutes
            ).collect { result ->
                _settingsActionState.value = result
            }
        }
    }

    fun resetSettingsActionState() {
        _settingsActionState.value = null
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
        }
    }
}
