package com.example.simbasapp.ui.announcement

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.response.AnnouncementItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AnnouncementViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _announcementsState = MutableStateFlow<Result<List<AnnouncementItem>>>(Result.Loading)
    val announcementsState: StateFlow<Result<List<AnnouncementItem>>> = _announcementsState

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _actionState = MutableStateFlow<Result<String>?>(null)
    val actionState: StateFlow<Result<String>?> = _actionState

    init {
        loadAnnouncements(manual = false)
    }

    fun loadAnnouncements(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                repository.getAllAnnouncements(_selectedCategory.value).collect { result ->
                    if (result !is Result.Loading || _announcementsState.value !is Result.Success) {
                        _announcementsState.value = result
                    }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    fun selectCategory(category: String?) {
        if (_selectedCategory.value == category) return
        _selectedCategory.value = category
        _announcementsState.value = Result.Loading
        loadAnnouncements(manual = false)
    }

    fun createAnnouncement(
        title: String,
        content: String,
        category: String,
        isPinned: Boolean
    ) {
        viewModelScope.launch {
            repository.createAnnouncement(title, content, category, isPinned).collect { result ->
                _actionState.value = result
                if (result is Result.Success) {
                    loadAnnouncements(manual = false)
                }
            }
        }
    }

    fun updateAnnouncementStatus(
        announcementId: String,
        isPinned: Boolean,
        isActive: Boolean
    ) {
        viewModelScope.launch {
            repository.updateAnnouncementStatus(announcementId, isPinned, isActive).collect { result ->
                _actionState.value = result
                if (result is Result.Success) {
                    loadAnnouncements(manual = false)
                }
            }
        }
    }

    fun deleteAnnouncement(announcementId: String) {
        viewModelScope.launch {
            repository.deleteAnnouncement(announcementId).collect { result ->
                _actionState.value = result
                if (result is Result.Success) {
                    loadAnnouncements(manual = false)
                }
            }
        }
    }

    fun resetActionState() {
        _actionState.value = null
    }
}
