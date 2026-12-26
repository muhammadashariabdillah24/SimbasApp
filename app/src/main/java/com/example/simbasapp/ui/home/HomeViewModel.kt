package com.example.simbasapp.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.model.AppSettings
import com.example.simbasapp.data.remote.response.AnnouncementItem
import com.example.simbasapp.data.remote.response.AttendanceItem
import com.example.simbasapp.data.remote.response.HolidayItem
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class HomeViewModel(private val repository: SimbasRepository) : ViewModel() {

    val appSettings: StateFlow<AppSettings> = repository.getAppSettings()

    private val _todayAttendance = MutableStateFlow<Result<AttendanceItem?>>(Result.Loading)
    val todayAttendance: StateFlow<Result<AttendanceItem?>> = _todayAttendance

    private val _historyState = MutableStateFlow<Result<List<AttendanceItem>>>(Result.Loading)
    val historyState: StateFlow<Result<List<AttendanceItem>>> = _historyState

    private val _selectedMonthKey = MutableStateFlow<String?>(null)
    val selectedMonthKey: StateFlow<String?> = _selectedMonthKey

    private val _attendanceDetailState = MutableStateFlow<Result<AttendanceItem>>(Result.Loading)
    val attendanceDetailState: StateFlow<Result<AttendanceItem>> = _attendanceDetailState

    private val _submitState = MutableStateFlow<Result<String>?>(null)
    val submitState: StateFlow<Result<String>?> = _submitState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _todayHoliday = MutableStateFlow<HolidayItem?>(null)
    val todayHoliday: StateFlow<HolidayItem?> = _todayHoliday

    private val _announcementsState = MutableStateFlow<Result<List<AnnouncementItem>>>(Result.Loading)
    val announcementsState: StateFlow<Result<List<AnnouncementItem>>> = _announcementsState

    init {
        refresh(manual = false)
    }

    fun refresh(manual: Boolean = true) {
        viewModelScope.launch {
            if (manual) _isRefreshing.value = true
            try {
                coroutineScope {
                    launch { repository.refreshAppSettings() }
                    launch { fetchTodayAttendance() }
                    launch { fetchTodayHoliday() }
                    launch { fetchAnnouncements() }
                    launch { fetchHistory(_selectedMonthKey.value) }
                }
            } finally {
                if (manual) _isRefreshing.value = false
            }
        }
    }

    private suspend fun fetchAnnouncements() {
        repository.getActiveAnnouncements(limitCount = 5).collect { result ->
            if (result !is Result.Loading || _announcementsState.value !is Result.Success) {
                _announcementsState.value = result
            }
        }
    }

    private suspend fun fetchTodayHoliday() {
        val jakartaFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }
        val todayIso = jakartaFormat.format(Date())
        val currentYear = todayIso.take(4).toIntOrNull()
        repository.getHolidays(currentYear).collect { result ->
            if (result is Result.Success) {
                _todayHoliday.value = result.data.firstOrNull { it.holidayDate == todayIso }
            }
        }
    }

    fun loadTodayAttendance() {
        viewModelScope.launch {
            repository.refreshAppSettings()
            fetchTodayAttendance()
        }
    }

    fun loadHistory() {
        viewModelScope.launch {
            fetchHistory(_selectedMonthKey.value)
        }
    }

    fun selectMonthFilter(monthKey: String?) {
        if (_selectedMonthKey.value == monthKey) return
        _selectedMonthKey.value = monthKey
        _historyState.value = Result.Loading
        loadHistory()
    }

    fun loadAttendanceDetail(attendanceId: String) {
        viewModelScope.launch {
            repository.getAttendanceDetail(attendanceId).collect { result ->
                _attendanceDetailState.value = result
            }
        }
    }

    private suspend fun fetchTodayAttendance() {
        repository.getTodayAttendance().collect { result ->
            if (result !is Result.Loading || _todayAttendance.value !is Result.Success) {
                _todayAttendance.value = result
            }
        }
    }

    private suspend fun fetchHistory(monthKey: String?) {
        repository.getAttendanceHistory(monthKey).collect { result ->
            if (result !is Result.Loading || _historyState.value !is Result.Success) {
                _historyState.value = result
            }
        }
    }

    fun submitAttendance(
        type: String,
        latitude: Double,
        longitude: Double,
        locationName: String?,
        photoFile: File
    ) {
        viewModelScope.launch {
            repository.submitAttendance(type, latitude, longitude, locationName, photoFile).collect { result ->
                _submitState.value = result
                if (result is Result.Success) {
                    refresh(manual = false)
                }
            }
        }
    }

    fun resetSubmitState() {
        _submitState.value = null
    }
}

internal data class AttendanceActionState(
    val canClockIn: Boolean,
    val canClockOut: Boolean,
    val statusMessage: String,
    val isReady: Boolean
)

internal fun resolveAttendanceActionState(
    isSubmitting: Boolean,
    isFetchingLocation: Boolean,
    hasSelfie: Boolean,
    hasLocation: Boolean,
    geofenceEnabled: Boolean,
    isWithinOfficeRadius: Boolean,
    officeRadiusMeters: Int,
    isTodayLoaded: Boolean,
    hasClockedIn: Boolean,
    hasClockedOut: Boolean
): AttendanceActionState {
    if (isTodayLoaded && hasClockedIn && hasClockedOut) {
        return AttendanceActionState(
            canClockIn = false,
            canClockOut = false,
            statusMessage = "Absensi masuk dan pulang hari ini sudah selesai.",
            isReady = true
        )
    }
    if (isSubmitting) {
        return AttendanceActionState(
            canClockIn = false,
            canClockOut = false,
            statusMessage = "Mengirim data absensi...",
            isReady = false
        )
    }
    if (!hasSelfie) {
        val message = if (isTodayLoaded && hasClockedIn) {
            "Ambil foto selfie terlebih dahulu untuk mengaktifkan tombol Absen Pulang."
        } else {
            "Ambil foto selfie terlebih dahulu untuk mengaktifkan tombol Absen Masuk."
        }
        return AttendanceActionState(
            canClockIn = false,
            canClockOut = false,
            statusMessage = message,
            isReady = false
        )
    }
    if (!hasLocation) {
        return AttendanceActionState(
            canClockIn = false,
            canClockOut = false,
            statusMessage = if (isFetchingLocation) {
                "Sedang mendeteksi koordinat GPS..."
            } else {
                "Koordinat GPS belum tersedia. Ketuk 'Ambil Ulang GPS' untuk mengaktifkan tombol absen."
            },
            isReady = false
        )
    }
    if (geofenceEnabled && !isWithinOfficeRadius) {
        return AttendanceActionState(
            canClockIn = false,
            canClockOut = false,
            statusMessage = "Anda berada di luar radius kantor (maks $officeRadiusMeters m). Dekati kantor atau aktifkan Mode WFA.",
            isReady = false
        )
    }

    val canClockIn = !isTodayLoaded || !hasClockedIn
    val canClockOut = !isTodayLoaded || (hasClockedIn && !hasClockedOut)
    val message = when {
        !isTodayLoaded -> "Selfie & lokasi siap. Silakan ketuk Absen Masuk atau Absen Pulang."
        !hasClockedIn -> "Selfie & lokasi siap. Ketuk Absen Masuk untuk mencatat kehadiran."
        else -> "Selfie & lokasi siap. Ketuk Absen Pulang untuk mencatat kepulangan."
    }
    return AttendanceActionState(
        canClockIn = canClockIn,
        canClockOut = canClockOut,
        statusMessage = message,
        isReady = true
    )
}
