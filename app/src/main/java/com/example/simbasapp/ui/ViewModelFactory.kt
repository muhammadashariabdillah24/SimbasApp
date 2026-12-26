package com.example.simbasapp.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.di.Injection
import com.example.simbasapp.ui.announcement.AnnouncementViewModel
import com.example.simbasapp.ui.approval.ApprovalViewModel
import com.example.simbasapp.ui.claim.ClaimViewModel
import com.example.simbasapp.ui.correction.AttendanceCorrectionViewModel
import com.example.simbasapp.ui.holiday.HolidayViewModel
import com.example.simbasapp.ui.home.HomeViewModel
import com.example.simbasapp.ui.hr.HrManagementViewModel
import com.example.simbasapp.ui.leave.LeaveViewModel
import com.example.simbasapp.ui.login.LoginViewModel
import com.example.simbasapp.ui.payslip.PayslipViewModel
import com.example.simbasapp.ui.settings.SettingsViewModel
import com.example.simbasapp.ui.team.TeamAttendanceViewModel

class ViewModelFactory private constructor(
    private val repository: SimbasRepository
) : ViewModelProvider.NewInstanceFactory() {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(MainViewModel::class.java) -> MainViewModel(repository) as T
            modelClass.isAssignableFrom(LoginViewModel::class.java) -> LoginViewModel(repository) as T
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(repository) as T
            modelClass.isAssignableFrom(LeaveViewModel::class.java) -> LeaveViewModel(repository) as T
            modelClass.isAssignableFrom(ApprovalViewModel::class.java) -> ApprovalViewModel(repository) as T
            modelClass.isAssignableFrom(PayslipViewModel::class.java) -> PayslipViewModel(repository) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(repository) as T
            modelClass.isAssignableFrom(TeamAttendanceViewModel::class.java) -> TeamAttendanceViewModel(repository) as T
            modelClass.isAssignableFrom(AttendanceCorrectionViewModel::class.java) -> AttendanceCorrectionViewModel(repository) as T
            modelClass.isAssignableFrom(HolidayViewModel::class.java) -> HolidayViewModel(repository) as T
            modelClass.isAssignableFrom(ClaimViewModel::class.java) -> ClaimViewModel(repository) as T
            modelClass.isAssignableFrom(HrManagementViewModel::class.java) -> HrManagementViewModel(repository) as T
            modelClass.isAssignableFrom(AnnouncementViewModel::class.java) -> AnnouncementViewModel(repository) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: ViewModelFactory? = null

        fun getInstance(context: Context): ViewModelFactory {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ViewModelFactory(Injection.provideRepository(context))
            }.also { INSTANCE = it }
        }
    }
}