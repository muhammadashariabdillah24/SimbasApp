package com.example.simbasapp.data

import com.example.simbasapp.data.model.AppSettings
import com.example.simbasapp.data.model.UserModel
import com.example.simbasapp.data.remote.response.AnnouncementItem
import com.example.simbasapp.data.remote.response.ApprovalDetail
import com.example.simbasapp.data.remote.response.AttendanceCorrectionApprovalDetail
import com.example.simbasapp.data.remote.response.AttendanceCorrectionItem
import com.example.simbasapp.data.remote.response.AttendanceItem
import com.example.simbasapp.data.remote.response.HolidayItem
import com.example.simbasapp.data.remote.response.HrPayrollPreview
import com.example.simbasapp.data.remote.response.LeaveBalanceItem
import com.example.simbasapp.data.remote.response.LeaveItem
import com.example.simbasapp.data.remote.response.OfficeSettingsDto
import com.example.simbasapp.data.remote.response.OvertimeApprovalDetail
import com.example.simbasapp.data.remote.response.OvertimeItem
import com.example.simbasapp.data.remote.response.PayslipDetail
import com.example.simbasapp.data.remote.response.PayslipSummary
import com.example.simbasapp.data.remote.response.PayslipWithExtras
import com.example.simbasapp.data.remote.response.ProfileDto
import com.example.simbasapp.data.remote.response.ReimbursementApprovalDetail
import com.example.simbasapp.data.remote.response.ReimbursementItem
import com.example.simbasapp.data.remote.response.TeamAttendanceItem
import com.example.simbasapp.data.remote.response.UserSettingsDto
import com.example.simbasapp.utils.isValidTimeHHmm
import com.example.simbasapp.utils.monthDateRange
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.util.Locale
import java.util.UUID

class SimbasRepository private constructor(
    private val supabase: SupabaseClient
) {
    private val _userSession = MutableStateFlow<UserModel?>(null)
    private val _appSettings = MutableStateFlow(AppSettings())
    private val settingsMutex = Mutex()

    // --- Pengaturan Aplikasi (PostgreSQL: office_settings & user_settings) ---
    fun getAppSettings(): StateFlow<AppSettings> = _appSettings.asStateFlow()

    suspend fun refreshAppSettings() {
        val userId = supabase.auth.currentUserOrNull()?.id
            ?: supabase.auth.currentSessionOrNull()?.user?.id
            ?: return

        settingsMutex.withLock {
            val current = _appSettings.value
            val office = runCatching {
                withContext(Dispatchers.IO) {
                    supabase.postgrest.from(TABLE_OFFICE_SETTINGS)
                        .select {
                            filter { eq("id", 1) }
                            limit(1)
                        }
                        .decodeSingleOrNull<OfficeSettingsDto>()
                }
            }.getOrNull()

            val userPref = runCatching {
                withContext(Dispatchers.IO) {
                    supabase.postgrest.from(TABLE_USER_SETTINGS)
                        .select {
                            filter { eq("user_id", userId) }
                            limit(1)
                        }
                        .decodeSingleOrNull<UserSettingsDto>()
                }
            }.getOrNull()

            _appSettings.value = AppSettings(
                reminderEnabled = userPref?.reminderEnabled ?: current.reminderEnabled,
                geofenceEnabled = office?.geofenceEnabled ?: current.geofenceEnabled,
                officeName = office?.officeName ?: current.officeName,
                officeLatitude = office?.latitude ?: current.officeLatitude,
                officeLongitude = office?.longitude ?: current.officeLongitude,
                officeRadiusMeters = office?.radiusMeters ?: current.officeRadiusMeters,
                workStartTime = office?.workStartTime ?: current.workStartTime,
                workEndTime = office?.workEndTime ?: current.workEndTime,
                lateToleranceMinutes = office?.lateToleranceMinutes ?: current.lateToleranceMinutes,
                overtimeHourlyRate = office?.overtimeHourlyRate ?: current.overtimeHourlyRate
            )
        }
    }

    fun setReminderEnabled(enabled: Boolean): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            withContext(NonCancellable + Dispatchers.IO) {
                settingsMutex.withLock {
                    val previous = _appSettings.value
                    _appSettings.value = previous.copy(reminderEnabled = enabled)
                    try {
                        supabase.postgrest.from(TABLE_USER_SETTINGS).upsert(
                            UserSettingsDto(
                                userId = userId,
                                reminderEnabled = enabled
                            )
                        )
                    } catch (e: Exception) {
                        _appSettings.value = previous
                        throw e
                    }
                }
            }
            emit(
                Result.Success(
                    if (enabled) "Pengingat absensi diaktifkan" else "Pengingat absensi dinonaktifkan"
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun setGeofenceEnabled(enabled: Boolean): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            upsertOfficeSettings(userId) { current ->
                current.copy(geofenceEnabled = enabled)
            }
            emit(
                Result.Success(
                    if (enabled) "Validasi radius kantor diaktifkan" else "Mode WFA (bebas lokasi) diaktifkan"
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun updateOfficeLocation(
        name: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            upsertOfficeSettings(userId) { current ->
                current.copy(
                    officeName = name,
                    officeLatitude = latitude,
                    officeLongitude = longitude,
                    officeRadiusMeters = radiusMeters
                )
            }
            emit(Result.Success("Titik kantor berhasil disimpan ke server"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun updateOfficeConfiguration(
        officeName: String,
        radiusMeters: Float,
        workStartTime: String,
        workEndTime: String,
        lateToleranceMinutes: Int
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val trimmedName = officeName.trim()
            require(trimmedName.isNotEmpty()) { "Nama kantor tidak boleh kosong." }
            require(radiusMeters in 10f..50000f) { "Radius geofence harus antara 10 hingga 50.000 meter." }
            require(isValidTimeHHmm(workStartTime)) { "Format jam masuk tidak valid." }
            require(isValidTimeHHmm(workEndTime)) { "Format jam pulang tidak valid." }
            require(lateToleranceMinutes in 0..180) { "Toleransi keterlambatan harus antara 0 hingga 180 menit." }

            val userId = requireAuthenticatedUserId()
            upsertOfficeSettings(userId) { current ->
                current.copy(
                    officeName = trimmedName,
                    officeRadiusMeters = radiusMeters,
                    workStartTime = workStartTime.trim(),
                    workEndTime = workEndTime.trim(),
                    lateToleranceMinutes = lateToleranceMinutes
                )
            }
            emit(Result.Success("Pengaturan geofence & jam kerja disimpan ke server"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun upsertOfficeSettings(
        userId: String,
        transform: (AppSettings) -> AppSettings
    ) {
        withContext(NonCancellable + Dispatchers.IO) {
            settingsMutex.withLock {
                val previous = _appSettings.value
                val updated = transform(previous)
                _appSettings.value = updated
                try {
                    supabase.postgrest.from(TABLE_OFFICE_SETTINGS).upsert(
                        OfficeSettingsDto(
                            id = 1,
                            officeName = updated.officeName,
                            latitude = updated.officeLatitude,
                            longitude = updated.officeLongitude,
                            radiusMeters = updated.officeRadiusMeters,
                            geofenceEnabled = updated.geofenceEnabled,
                            workStartTime = updated.workStartTime,
                            workEndTime = updated.workEndTime,
                            lateToleranceMinutes = updated.lateToleranceMinutes,
                            overtimeHourlyRate = updated.overtimeHourlyRate,
                            updatedBy = userId
                        )
                    )
                } catch (e: Exception) {
                    _appSettings.value = previous
                    throw e
                }
            }
        }
    }

    // --- Sesi Pengguna & Profil (Supabase Auth + PostgreSQL profiles) ---
    fun getSession(): Flow<UserModel?> = _userSession.asStateFlow()

    /**
     * Synchronizes in-memory user session and remote settings directly with Supabase Auth + PostgreSQL.
     */
    suspend fun observeAndSyncAuthSession() {
        supabase.auth.sessionStatus.collect { status ->
            when (status) {
                is SessionStatus.Initializing -> {
                    _userSession.value = null
                }
                is SessionStatus.Authenticated -> {
                    val session = status.session
                    val userId = session.user?.id ?: return@collect
                    try {
                        val profile = withContext(Dispatchers.IO) {
                            fetchProfile(userId)
                        }
                        if (profile != null) {
                            _userSession.value = profile.toUserModel(token = session.accessToken)
                            refreshAppSettings()
                        } else if (_userSession.value == null) {
                            _userSession.value = UserModel.loggedOut()
                        }
                    } catch (_: Exception) {
                        if (_userSession.value == null) {
                            val email = session.user?.email.orEmpty()
                            _userSession.value = UserModel(
                                userId = userId,
                                name = email.substringBefore("@").ifBlank { "Pengguna" },
                                email = email,
                                department = "-",
                                role = "EMPLOYEE",
                                token = session.accessToken,
                                isLogin = true
                            )
                        }
                    }
                }
                is SessionStatus.NotAuthenticated -> {
                    _userSession.value = UserModel.loggedOut()
                    _appSettings.value = AppSettings()
                }
                is SessionStatus.RefreshFailure -> Unit
            }
        }
    }

    suspend fun shouldShowReminderNotification(): Boolean {
        supabase.auth.awaitInitialization()
        val userId = supabase.auth.currentUserOrNull()?.id
            ?: supabase.auth.currentSessionOrNull()?.user?.id
            ?: return false

        val rpcDecision = runCatching {
            withContext(Dispatchers.IO) {
                supabase.postgrest.rpc(function = "should_show_attendance_reminder")
                    .data
                    .trim()
                    .toBooleanStrictOrNull()
            }
        }.getOrNull()
        if (rpcDecision != null) {
            return rpcDecision
        }

        return try {
            val row = withContext(Dispatchers.IO) {
                supabase.postgrest.from(TABLE_USER_SETTINGS)
                    .select {
                        filter { eq("user_id", userId) }
                        limit(1)
                    }
                    .decodeSingleOrNull<UserSettingsDto>()
            }
            row?.reminderEnabled ?: true
        } catch (_: Exception) {
            true
        }
    }

    suspend fun logout() {
        try {
            withContext(Dispatchers.IO) {
                supabase.auth.signOut()
            }
        } catch (_: Exception) {
            // Reset in-memory state even if network signOut fails offline.
        } finally {
            _userSession.value = UserModel.loggedOut()
            _appSettings.value = AppSettings()
        }
    }

    fun login(email: String, password: String): Flow<Result<UserModel>> = flow {
        emit(Result.Loading)
        try {
            supabase.auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
            val session = supabase.auth.currentSessionOrNull()
            val userId = session?.user?.id ?: supabase.auth.currentUserOrNull()?.id
                ?: throw IllegalStateException("Sesi pengguna tidak ditemukan setelah login.")

            val profile = fetchProfile(userId)
                ?: run {
                    supabase.auth.signOut()
                    throw IllegalStateException("Profil karyawan belum terdaftar. Hubungi HR/Admin.")
                }

            val user = profile.toUserModel(token = session?.accessToken.orEmpty())
            _userSession.value = user
            refreshAppSettings()
            emit(Result.Success(user))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Absensi ---
    fun getTodayAttendance(): Flow<Result<AttendanceItem?>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val item = supabase.postgrest.rpc(function = "get_today_attendance")
                .decodeSingleOrNull<AttendanceItem>()
            emit(Result.Success(item))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun submitAttendance(
        type: String,
        latitude: Double,
        longitude: Double,
        locationName: String?,
        photoFile: File
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val storagePath = "$userId/${type.lowercase(Locale.US)}_${System.currentTimeMillis()}_${UUID.randomUUID()}.jpg"
            val bucket = supabase.storage.from(BUCKET_ATTENDANCE_PHOTOS)
            bucket.upload(path = storagePath, data = photoFile.readBytes()) {
                upsert = false
            }
            val photoUrl = bucket.publicUrl(storagePath)
            val resolvedLocationName = locationName?.takeIf { it.isNotBlank() }
                ?: String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

            supabase.postgrest.rpc(
                function = "submit_attendance",
                parameters = buildJsonObject {
                    put("p_type", type)
                    put("p_latitude", latitude)
                    put("p_longitude", longitude)
                    put("p_location_name", resolvedLocationName)
                    put("p_photo_url", photoUrl)
                }
            )

            val successMessage = if (type == "CLOCK_IN") {
                "Absensi masuk berhasil dicatat"
            } else {
                "Absensi pulang berhasil dicatat"
            }
            emit(Result.Success(successMessage))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        } finally {
            runCatching { photoFile.delete() }
        }
    }.flowOn(Dispatchers.IO)

    fun getAttendanceHistory(yearMonth: String? = null): Flow<Result<List<AttendanceItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val monthRange = yearMonth?.let {
                monthDateRange(it) ?: throw IllegalArgumentException("Format bulan filter tidak valid.")
            }
            val items = supabase.postgrest.from(TABLE_ATTENDANCES)
                .select {
                    filter {
                        eq("user_id", userId)
                        if (monthRange != null) {
                            gte("date", monthRange.first)
                            lt("date", monthRange.second)
                        }
                    }
                    order(column = "date", order = Order.DESCENDING)
                    limit(if (monthRange != null) 50 else 30)
                }
                .decodeList<AttendanceItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getAttendanceDetail(attendanceId: String): Flow<Result<AttendanceItem>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val item = supabase.postgrest.from(TABLE_ATTENDANCES)
                .select {
                    filter {
                        eq("id", attendanceId)
                    }
                    limit(1)
                }
                .decodeSingleOrNull<AttendanceItem>()
            if (item != null) {
                emit(Result.Success(item))
            } else {
                emit(Result.Error("Data riwayat absensi tidak ditemukan"))
            }
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getTeamAttendance(date: String? = null): Flow<Result<List<TeamAttendanceItem>>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val items = supabase.postgrest.rpc(
                function = "get_team_attendance",
                parameters = buildJsonObject {
                    date?.trim()?.takeIf { it.isNotEmpty() }?.let { put("p_date", it) }
                }
            ).decodeList<TeamAttendanceItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Koreksi Absen ---
    fun getMyAttendanceCorrections(): Flow<Result<List<AttendanceCorrectionItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val items = supabase.postgrest.from(TABLE_ATTENDANCE_CORRECTIONS)
                .select {
                    filter {
                        eq("user_id", userId)
                    }
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<AttendanceCorrectionItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun submitAttendanceCorrection(
        targetDate: String,
        correctionType: String,
        requestedClockIn: String?,
        requestedClockOut: String?,
        reason: String,
        attachmentFile: File?
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        var uploadedPath: String? = null
        try {
            val userId = requireAuthenticatedUserId()
            val attachmentUrl = attachmentFile?.let { file ->
                val uploaded = uploadAttachment(BUCKET_LEAVE_ATTACHMENTS, userId, file)
                uploadedPath = uploaded.first
                uploaded.second
            }
            supabase.postgrest.from(TABLE_ATTENDANCE_CORRECTIONS).insert(
                CreateAttendanceCorrectionPayload(
                    userId = userId,
                    targetDate = targetDate,
                    correctionType = correctionType,
                    requestedClockIn = requestedClockIn,
                    requestedClockOut = requestedClockOut,
                    reason = reason,
                    attachmentUrl = attachmentUrl
                )
            )
            emit(Result.Success("Pengajuan koreksi absen berhasil dikirim"))
        } catch (e: Exception) {
            uploadedPath?.let { path ->
                runCatching { supabase.storage.from(BUCKET_LEAVE_ATTACHMENTS).delete(path) }
            }
            emit(Result.Error(parseErrorMessage(e)))
        } finally {
            attachmentFile?.let { file -> runCatching { file.delete() } }
        }
    }.flowOn(Dispatchers.IO)

    fun cancelAttendanceCorrection(correctionId: String): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.rpc(
                function = "cancel_attendance_correction",
                parameters = buildJsonObject {
                    put("p_correction_id", correctionId)
                }
            )
            emit(Result.Success("Pengajuan koreksi absen dibatalkan"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getCorrectionApprovals(statusFilter: String? = "PENDING"): Flow<Result<List<AttendanceCorrectionItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val allowedUserIds = resolveAllowedApplicantIds(userId)
            if (allowedUserIds.isEmpty()) {
                emit(Result.Success(emptyList()))
                return@flow
            }
            val normalizedStatus = normalizeApprovalStatusFilter(statusFilter)
            val items = supabase.postgrest.from(TABLE_ATTENDANCE_CORRECTIONS)
                .select {
                    filter {
                        if (normalizedStatus != null) {
                            eq("status", normalizedStatus)
                        } else {
                            isIn("status", listOf("PENDING", "APPROVED", "REJECTED"))
                        }
                    }
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<AttendanceCorrectionItem>()
                .filter { it.userId in allowedUserIds }
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getCorrectionApprovalDetail(correctionId: String): Flow<Result<AttendanceCorrectionApprovalDetail>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val approverRole = currentApproverRole(userId)
            val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)

            val correction = supabase.postgrest.from(TABLE_ATTENDANCE_CORRECTIONS)
                .select {
                    filter {
                        eq("id", correctionId)
                    }
                    limit(1)
                }
                .decodeSingleOrNull<AttendanceCorrectionItem>()
                ?: throw IllegalStateException("Pengajuan koreksi absen tidak ditemukan.")

            val applicantProfile = fetchProfile(correction.userId)
            val applicantRole = applicantProfile?.role?.uppercase(Locale.US)
            if (correction.userId == userId || applicantRole !in allowedApplicantRoles) {
                throw IllegalStateException("Anda tidak memiliki hak akses untuk melihat koreksi absen ini.")
            }

            val existingAttendance = runCatching {
                supabase.postgrest.from(TABLE_ATTENDANCES)
                    .select {
                        filter {
                            eq("user_id", correction.userId)
                            eq("date", correction.targetDate)
                        }
                        limit(1)
                    }
                    .decodeSingleOrNull<AttendanceItem>()
            }.getOrNull()

            emit(
                Result.Success(
                    AttendanceCorrectionApprovalDetail(
                        correction = correction,
                        existingAttendance = existingAttendance,
                        applicantEmployeeCode = applicantProfile?.employeeCode,
                        applicantEmail = applicantProfile?.email,
                        applicantRole = applicantProfile?.role,
                        applicantAvatarUrl = applicantProfile?.avatarUrl
                    )
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun decideAttendanceCorrection(
        correctionId: String,
        status: String,
        note: String?
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val approverRole = currentApproverRole(userId)
            val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)

            val target = supabase.postgrest.from(TABLE_ATTENDANCE_CORRECTIONS)
                .select(Columns.list("id", "user_id")) {
                    filter {
                        eq("id", correctionId)
                    }
                    limit(1)
                }
                .decodeSingleOrNull<LeaveOwnerDto>()
                ?: throw IllegalStateException("Pengajuan koreksi absen tidak ditemukan.")

            val applicantRole = fetchProfile(target.userId)?.role?.uppercase(Locale.US)
            if (target.userId == userId || applicantRole !in allowedApplicantRoles) {
                throw IllegalStateException("Anda tidak memiliki hak akses untuk memproses koreksi absen ini.")
            }

            supabase.postgrest.rpc(
                function = "decide_attendance_correction",
                parameters = buildJsonObject {
                    put("p_correction_id", correctionId)
                    put("p_status", status)
                    note?.trim()?.takeIf { it.isNotEmpty() }?.let { put("p_note", it) }
                }
            )
            val message = if (status == "APPROVED") {
                "Koreksi absen disetujui & data absensi diperbarui"
            } else {
                "Koreksi absen ditolak"
            }
            emit(Result.Success(message))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Pengajuan Izin ---
    fun getMyLeaves(): Flow<Result<List<LeaveItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val items = supabase.postgrest.from(TABLE_LEAVES)
                .select {
                    filter {
                        eq("user_id", userId)
                    }
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<LeaveItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getMyLeaveBalance(year: Int? = null): Flow<Result<LeaveBalanceItem>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val balance = fetchLeaveBalance(userId = null, year = year)
                ?: throw IllegalStateException("Data kuota cuti tidak ditemukan.")
            emit(Result.Success(balance))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Kalender Hari Libur & Cuti Bersama ---
    fun getHolidays(year: Int? = null): Flow<Result<List<HolidayItem>>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val items = supabase.postgrest.from(TABLE_HOLIDAYS)
                .select {
                    filter {
                        if (year != null) {
                            gte("holiday_date", "$year-01-01")
                            lte("holiday_date", "$year-12-31")
                        }
                    }
                    order(column = "holiday_date", order = Order.ASCENDING)
                }
                .decodeList<HolidayItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun addHoliday(
        holidayDate: String,
        name: String,
        isCollectiveLeave: Boolean
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty()) { "Nama hari libur tidak boleh kosong." }
            val userId = requireAuthenticatedUserId()
            supabase.postgrest.from(TABLE_HOLIDAYS).insert(
                CreateHolidayPayload(
                    holidayDate = holidayDate.trim(),
                    name = trimmedName,
                    isCollectiveLeave = isCollectiveLeave,
                    createdBy = userId
                )
            )
            emit(Result.Success("Hari libur berhasil ditambahkan"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun deleteHoliday(holidayId: String): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.from(TABLE_HOLIDAYS).delete {
                filter {
                    eq("id", holidayId)
                }
            }
            emit(Result.Success("Hari libur berhasil dihapus"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun submitLeave(
        leaveType: String,
        startDate: String,
        endDate: String,
        reason: String,
        attachmentFile: File?
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        var uploadedPath: String? = null
        try {
            val userId = requireAuthenticatedUserId()
            val attachmentUrl = attachmentFile?.let { file ->
                val uploaded = uploadAttachment(BUCKET_LEAVE_ATTACHMENTS, userId, file)
                uploadedPath = uploaded.first
                uploaded.second
            }

            supabase.postgrest.from(TABLE_LEAVES).insert(
                CreateLeavePayload(
                    userId = userId,
                    leaveType = leaveType,
                    startDate = startDate,
                    endDate = endDate,
                    reason = reason,
                    attachmentUrl = attachmentUrl
                )
            )
            emit(Result.Success("Pengajuan izin berhasil dikirim"))
        } catch (e: Exception) {
            uploadedPath?.let { path ->
                runCatching { supabase.storage.from(BUCKET_LEAVE_ATTACHMENTS).delete(path) }
            }
            emit(Result.Error(parseErrorMessage(e)))
        } finally {
            attachmentFile?.let { file -> runCatching { file.delete() } }
        }
    }.flowOn(Dispatchers.IO)

    fun cancelLeave(leaveId: String): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.rpc(
                function = "cancel_leave",
                parameters = buildJsonObject {
                    put("p_leave_id", leaveId)
                }
            )
            emit(Result.Success("Pengajuan izin berhasil dibatalkan"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Approval Izin (Manager / HR) ---
    fun getApprovals(statusFilter: String? = "PENDING"): Flow<Result<List<LeaveItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val allowedUserIds = resolveAllowedApplicantIds(userId)
            if (allowedUserIds.isEmpty()) {
                emit(Result.Success(emptyList()))
                return@flow
            }

            val normalizedStatus = normalizeApprovalStatusFilter(statusFilter)

            val items = supabase.postgrest.from(TABLE_LEAVES)
                .select {
                    filter {
                        if (normalizedStatus != null) {
                            eq("status", normalizedStatus)
                        } else {
                            isIn("status", listOf("PENDING", "APPROVED", "REJECTED"))
                        }
                    }
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<LeaveItem>()
                .filter { it.userId in allowedUserIds }

            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getApprovalDetail(leaveId: String): Flow<Result<ApprovalDetail>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val approverRole = currentApproverRole(userId)
            val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)

            val leave = supabase.postgrest.from(TABLE_LEAVES)
                .select {
                    filter {
                        eq("id", leaveId)
                    }
                    limit(1)
                }
                .decodeSingleOrNull<LeaveItem>()
                ?: throw IllegalStateException("Pengajuan izin tidak ditemukan.")

            val applicantProfile = fetchProfile(leave.userId)
            val applicantRole = applicantProfile?.role?.uppercase(Locale.US)
            if (leave.userId == userId || applicantRole !in allowedApplicantRoles) {
                throw IllegalStateException("Anda tidak memiliki hak akses untuk melihat pengajuan izin ini.")
            }

            val leaveYear = leave.startDate.take(4).toIntOrNull()
            val applicantBalance = if (leave.leaveType.equals("CUTI_TAHUNAN", ignoreCase = true)) {
                runCatching { fetchLeaveBalance(userId = leave.userId, year = leaveYear) }.getOrNull()
            } else {
                null
            }

            emit(
                Result.Success(
                    ApprovalDetail(
                        leave = leave,
                        applicantEmployeeCode = applicantProfile?.employeeCode,
                        applicantEmail = applicantProfile?.email,
                        applicantRole = applicantProfile?.role,
                        applicantAvatarUrl = applicantProfile?.avatarUrl,
                        applicantLeaveBalance = applicantBalance
                    )
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun decideLeave(leaveId: String, status: String, note: String?): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val approverRole = currentApproverRole(userId)
            val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)

            val targetLeave = supabase.postgrest.from(TABLE_LEAVES)
                .select(Columns.list("id", "user_id")) {
                    filter {
                        eq("id", leaveId)
                    }
                    limit(1)
                }
                .decodeSingleOrNull<LeaveOwnerDto>()
                ?: throw IllegalStateException("Pengajuan izin tidak ditemukan.")

            val applicantRole = fetchProfile(targetLeave.userId)?.role?.uppercase(Locale.US)
            if (targetLeave.userId == userId || applicantRole !in allowedApplicantRoles) {
                throw IllegalStateException("Anda tidak memiliki hak akses untuk memproses pengajuan izin ini.")
            }

            supabase.postgrest.rpc(
                function = "decide_leave",
                parameters = buildJsonObject {
                    put("p_leave_id", leaveId)
                    put("p_status", status)
                    note?.trim()?.takeIf { it.isNotEmpty() }?.let { put("p_note", it) }
                }
            )
            val message = if (status == "APPROVED") {
                "Pengajuan izin disetujui"
            } else {
                "Pengajuan izin ditolak"
            }
            emit(Result.Success(message))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Slip Gaji ---
    fun getPayslips(): Flow<Result<List<PayslipSummary>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val items = supabase.postgrest.from(TABLE_PAYSLIPS)
                .select(Columns.list("id", "period_label", "payment_date", "net_salary")) {
                    filter {
                        eq("user_id", userId)
                    }
                    order(column = "payment_date", order = Order.DESCENDING)
                }
                .decodeList<PayslipSummary>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getPayslipDetail(payslipId: String): Flow<Result<PayslipWithExtras>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val detail = supabase.postgrest.from(TABLE_PAYSLIPS)
                .select {
                    filter {
                        eq("id", payslipId)
                        eq("user_id", userId)
                    }
                    limit(1)
                }
                .decodeSingleOrNull<PayslipDetail>()

            if (detail != null) {
                val monthRange = detail.paymentDate.take(7).takeIf { it.length == 7 }?.let { monthDateRange(it) }
                val approvedOvertimes = if (monthRange != null) {
                    runCatching {
                        supabase.postgrest.from(TABLE_OVERTIMES)
                            .select {
                                filter {
                                    eq("user_id", userId)
                                    eq("status", "APPROVED")
                                    gte("overtime_date", monthRange.first)
                                    lt("overtime_date", monthRange.second)
                                }
                                order(column = "overtime_date", order = Order.DESCENDING)
                            }
                            .decodeList<OvertimeItem>()
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val approvedReimbursements = if (monthRange != null) {
                    runCatching {
                        supabase.postgrest.from(TABLE_REIMBURSEMENTS)
                            .select {
                                filter {
                                    eq("user_id", userId)
                                    eq("status", "APPROVED")
                                    gte("expense_date", monthRange.first)
                                    lt("expense_date", monthRange.second)
                                }
                                order(column = "expense_date", order = Order.DESCENDING)
                            }
                            .decodeList<ReimbursementItem>()
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }

                emit(
                    Result.Success(
                        PayslipWithExtras(
                            detail = detail,
                            approvedOvertimes = approvedOvertimes,
                            approvedReimbursements = approvedReimbursements
                        )
                    )
                )
            } else {
                emit(Result.Error("Data slip gaji tidak ditemukan"))
            }
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Direktori Karyawan & Penerbitan Slip Gaji (HR) ---
    fun getAllEmployees(): Flow<Result<List<ProfileDto>>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val profiles = supabase.postgrest.from(TABLE_PROFILES)
                .select {
                    order(column = "name", order = Order.ASCENDING)
                }
                .decodeList<ProfileDto>()
            emit(Result.Success(profiles))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun updateEmployeeProfileByHr(
        targetUserId: String,
        employeeCode: String?,
        name: String,
        department: String,
        role: String,
        baseSalary: Long,
        defaultAllowances: Long
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.rpc(
                function = "hr_update_employee_profile",
                parameters = buildJsonObject {
                    put("p_target_user_id", targetUserId)
                    put("p_employee_code", employeeCode.orEmpty())
                    put("p_name", name.trim())
                    put("p_department", department.trim())
                    put("p_role", role.trim().uppercase(Locale.US))
                    put("p_base_salary", baseSalary)
                    put("p_default_allowances", defaultAllowances)
                }
            )
            emit(Result.Success("Data karyawan berhasil diperbarui"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getHrPayrollPreview(
        targetUserId: String,
        yearMonth: String
    ): Flow<Result<HrPayrollPreview>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val preview = supabase.postgrest.rpc(
                function = "get_hr_payroll_preview",
                parameters = buildJsonObject {
                    put("p_user_id", targetUserId)
                    put("p_year_month", yearMonth)
                }
            ).decodeSingle<HrPayrollPreview>()
            emit(Result.Success(preview))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun issuePayslipByHr(
        targetUserId: String,
        periodLabel: String,
        paymentDate: String,
        baseSalary: Long,
        allowances: Long,
        overtimePay: Long,
        deductions: Long,
        taxPph21: Long
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.rpc(
                function = "issue_payslip",
                parameters = buildJsonObject {
                    put("p_user_id", targetUserId)
                    put("p_period_label", periodLabel.trim())
                    put("p_payment_date", paymentDate.trim())
                    put("p_base_salary", baseSalary)
                    put("p_allowances", allowances)
                    put("p_overtime_pay", overtimePay)
                    put("p_deductions", deductions)
                    put("p_tax_pph21", taxPph21)
                }
            )
            emit(Result.Success("Slip gaji berhasil diterbitkan ke karyawan"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getAllIssuedPayslipsForHr(): Flow<Result<List<PayslipDetail>>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val items = supabase.postgrest.from(TABLE_PAYSLIPS)
                .select {
                    order(column = "payment_date", order = Order.DESCENDING)
                    limit(50)
                }
                .decodeList<PayslipDetail>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Pengajuan Lembur (Overtime) ---
    fun getMyOvertimes(): Flow<Result<List<OvertimeItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val items = supabase.postgrest.from(TABLE_OVERTIMES)
                .select {
                    filter { eq("user_id", userId) }
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<OvertimeItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun submitOvertime(
        overtimeDate: String,
        startTime: String,
        endTime: String,
        reason: String,
        attachmentFile: File?
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        var uploadedPath: String? = null
        try {
            val userId = requireAuthenticatedUserId()
            val attachmentUrl = attachmentFile?.let { file ->
                val uploaded = uploadAttachment(BUCKET_CLAIM_ATTACHMENTS, userId, file)
                uploadedPath = uploaded.first
                uploaded.second
            }
            supabase.postgrest.from(TABLE_OVERTIMES).insert(
                CreateOvertimePayload(
                    userId = userId,
                    overtimeDate = overtimeDate,
                    startTime = startTime,
                    endTime = endTime,
                    reason = reason,
                    attachmentUrl = attachmentUrl
                )
            )
            emit(Result.Success("Pengajuan lembur berhasil dikirim"))
        } catch (e: Exception) {
            uploadedPath?.let { path ->
                runCatching { supabase.storage.from(BUCKET_CLAIM_ATTACHMENTS).delete(path) }
            }
            emit(Result.Error(parseErrorMessage(e)))
        } finally {
            attachmentFile?.let { file -> runCatching { file.delete() } }
        }
    }.flowOn(Dispatchers.IO)

    fun cancelOvertime(overtimeId: String): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.rpc(
                function = "cancel_overtime",
                parameters = buildJsonObject {
                    put("p_overtime_id", overtimeId)
                }
            )
            emit(Result.Success("Pengajuan lembur berhasil dibatalkan"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getOvertimeApprovals(statusFilter: String? = "PENDING"): Flow<Result<List<OvertimeItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val allowedUserIds = resolveAllowedApplicantIds(userId)
            if (allowedUserIds.isEmpty()) {
                emit(Result.Success(emptyList()))
                return@flow
            }
            val normalizedStatus = normalizeApprovalStatusFilter(statusFilter)
            val items = supabase.postgrest.from(TABLE_OVERTIMES)
                .select {
                    filter {
                        if (normalizedStatus != null) {
                            eq("status", normalizedStatus)
                        } else {
                            isIn("status", listOf("PENDING", "APPROVED", "REJECTED"))
                        }
                    }
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<OvertimeItem>()
                .filter { it.userId in allowedUserIds }
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getOvertimeApprovalDetail(overtimeId: String): Flow<Result<OvertimeApprovalDetail>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val approverRole = currentApproverRole(userId)
            val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)

            val overtime = supabase.postgrest.from(TABLE_OVERTIMES)
                .select {
                    filter { eq("id", overtimeId) }
                    limit(1)
                }
                .decodeSingleOrNull<OvertimeItem>()
                ?: throw IllegalStateException("Pengajuan lembur tidak ditemukan.")

            val applicantProfile = fetchProfile(overtime.userId)
            val applicantRole = applicantProfile?.role?.uppercase(Locale.US)
            if (overtime.userId == userId || applicantRole !in allowedApplicantRoles) {
                throw IllegalStateException("Anda tidak memiliki hak akses untuk melihat pengajuan lembur ini.")
            }

            emit(
                Result.Success(
                    OvertimeApprovalDetail(
                        overtime = overtime,
                        applicantEmployeeCode = applicantProfile?.employeeCode,
                        applicantEmail = applicantProfile?.email,
                        applicantRole = applicantProfile?.role,
                        applicantAvatarUrl = applicantProfile?.avatarUrl
                    )
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun decideOvertime(overtimeId: String, status: String, note: String?): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val approverRole = currentApproverRole(userId)
            val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)

            val target = supabase.postgrest.from(TABLE_OVERTIMES)
                .select(Columns.list("id", "user_id")) {
                    filter { eq("id", overtimeId) }
                    limit(1)
                }
                .decodeSingleOrNull<LeaveOwnerDto>()
                ?: throw IllegalStateException("Pengajuan lembur tidak ditemukan.")

            val applicantRole = fetchProfile(target.userId)?.role?.uppercase(Locale.US)
            if (target.userId == userId || applicantRole !in allowedApplicantRoles) {
                throw IllegalStateException("Anda tidak memiliki hak akses untuk memproses pengajuan lembur ini.")
            }

            supabase.postgrest.rpc(
                function = "decide_overtime",
                parameters = buildJsonObject {
                    put("p_overtime_id", overtimeId)
                    put("p_status", status)
                    note?.trim()?.takeIf { it.isNotEmpty() }?.let { put("p_note", it) }
                }
            )
            emit(
                Result.Success(
                    if (status == "APPROVED") "Pengajuan lembur disetujui & masuk perhitungan slip gaji"
                    else "Pengajuan lembur ditolak"
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Pengajuan Reimbursement ---
    fun getMyReimbursements(): Flow<Result<List<ReimbursementItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val items = supabase.postgrest.from(TABLE_REIMBURSEMENTS)
                .select {
                    filter { eq("user_id", userId) }
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<ReimbursementItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun submitReimbursement(
        expenseDate: String,
        category: String,
        title: String,
        amount: Long,
        description: String,
        receiptFile: File?
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        var uploadedPath: String? = null
        try {
            val userId = requireAuthenticatedUserId()
            val receiptUrl = receiptFile?.let { file ->
                val uploaded = uploadAttachment(BUCKET_CLAIM_ATTACHMENTS, userId, file)
                uploadedPath = uploaded.first
                uploaded.second
            }
            supabase.postgrest.from(TABLE_REIMBURSEMENTS).insert(
                CreateReimbursementPayload(
                    userId = userId,
                    expenseDate = expenseDate,
                    category = category,
                    title = title,
                    amount = amount,
                    description = description,
                    receiptUrl = receiptUrl
                )
            )
            emit(Result.Success("Pengajuan reimbursement berhasil dikirim"))
        } catch (e: Exception) {
            uploadedPath?.let { path ->
                runCatching { supabase.storage.from(BUCKET_CLAIM_ATTACHMENTS).delete(path) }
            }
            emit(Result.Error(parseErrorMessage(e)))
        } finally {
            receiptFile?.let { file -> runCatching { file.delete() } }
        }
    }.flowOn(Dispatchers.IO)

    fun cancelReimbursement(reimbursementId: String): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.rpc(
                function = "cancel_reimbursement",
                parameters = buildJsonObject {
                    put("p_reimbursement_id", reimbursementId)
                }
            )
            emit(Result.Success("Pengajuan reimbursement berhasil dibatalkan"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getReimbursementApprovals(statusFilter: String? = "PENDING"): Flow<Result<List<ReimbursementItem>>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val allowedUserIds = resolveAllowedApplicantIds(userId)
            if (allowedUserIds.isEmpty()) {
                emit(Result.Success(emptyList()))
                return@flow
            }
            val normalizedStatus = normalizeApprovalStatusFilter(statusFilter)
            val items = supabase.postgrest.from(TABLE_REIMBURSEMENTS)
                .select {
                    filter {
                        if (normalizedStatus != null) {
                            eq("status", normalizedStatus)
                        } else {
                            isIn("status", listOf("PENDING", "APPROVED", "REJECTED"))
                        }
                    }
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<ReimbursementItem>()
                .filter { it.userId in allowedUserIds }
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getReimbursementApprovalDetail(reimbursementId: String): Flow<Result<ReimbursementApprovalDetail>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val approverRole = currentApproverRole(userId)
            val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)

            val reimbursement = supabase.postgrest.from(TABLE_REIMBURSEMENTS)
                .select {
                    filter { eq("id", reimbursementId) }
                    limit(1)
                }
                .decodeSingleOrNull<ReimbursementItem>()
                ?: throw IllegalStateException("Pengajuan reimbursement tidak ditemukan.")

            val applicantProfile = fetchProfile(reimbursement.userId)
            val applicantRole = applicantProfile?.role?.uppercase(Locale.US)
            if (reimbursement.userId == userId || applicantRole !in allowedApplicantRoles) {
                throw IllegalStateException("Anda tidak memiliki hak akses untuk melihat reimbursement ini.")
            }

            emit(
                Result.Success(
                    ReimbursementApprovalDetail(
                        reimbursement = reimbursement,
                        applicantEmployeeCode = applicantProfile?.employeeCode,
                        applicantEmail = applicantProfile?.email,
                        applicantRole = applicantProfile?.role,
                        applicantAvatarUrl = applicantProfile?.avatarUrl
                    )
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun decideReimbursement(reimbursementId: String, status: String, note: String?): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val approverRole = currentApproverRole(userId)
            val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)

            val target = supabase.postgrest.from(TABLE_REIMBURSEMENTS)
                .select(Columns.list("id", "user_id")) {
                    filter { eq("id", reimbursementId) }
                    limit(1)
                }
                .decodeSingleOrNull<LeaveOwnerDto>()
                ?: throw IllegalStateException("Pengajuan reimbursement tidak ditemukan.")

            val applicantRole = fetchProfile(target.userId)?.role?.uppercase(Locale.US)
            if (target.userId == userId || applicantRole !in allowedApplicantRoles) {
                throw IllegalStateException("Anda tidak memiliki hak akses untuk memproses reimbursement ini.")
            }

            supabase.postgrest.rpc(
                function = "decide_reimbursement",
                parameters = buildJsonObject {
                    put("p_reimbursement_id", reimbursementId)
                    put("p_status", status)
                    note?.trim()?.takeIf { it.isNotEmpty() }?.let { put("p_note", it) }
                }
            )
            emit(
                Result.Success(
                    if (status == "APPROVED") "Pengajuan reimbursement disetujui & masuk tunjangan slip gaji"
                    else "Pengajuan reimbursement ditolak"
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Profil & Akun (Foto Profil & Kata Sandi) ---
    fun updateProfileAvatar(photoFile: File): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val userId = requireAuthenticatedUserId()
            val storagePath = "$userId/avatar_${System.currentTimeMillis()}.jpg"
            val bucket = supabase.storage.from(BUCKET_AVATARS)
            bucket.upload(path = storagePath, data = photoFile.readBytes()) {
                upsert = true
            }
            val publicUrl = bucket.publicUrl(storagePath)

            supabase.postgrest.from(TABLE_PROFILES).update({
                set("avatar_url", publicUrl)
            }) {
                filter {
                    eq("id", userId)
                }
            }

            val updatedProfile = fetchProfile(userId)
            if (updatedProfile?.avatarUrl != publicUrl) {
                throw IllegalStateException(
                    "Foto terunggah, tetapi pembaruan kolom avatar_url ditolak database. Jalankan migrasi SQL terbaru di Supabase."
                )
            }

            val accessToken = supabase.auth.currentSessionOrNull()?.accessToken
                ?: _userSession.value?.token.orEmpty()
            _userSession.value = updatedProfile.toUserModel(token = accessToken)
            emit(Result.Success("Foto profil berhasil diperbarui"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        } finally {
            runCatching { photoFile.delete() }
        }
    }.flowOn(Dispatchers.IO)

    fun changePassword(newPassword: String): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            if (newPassword.length < 6) {
                throw IllegalArgumentException("Kata sandi baru minimal 6 karakter.")
            }
            requireAuthenticatedUserId()
            supabase.auth.updateUser {
                password = newPassword
            }
            emit(Result.Success("Kata sandi berhasil diperbarui"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    // --- Pengumuman Perusahaan ---
    fun getActiveAnnouncements(limitCount: Int = 5): Flow<Result<List<AnnouncementItem>>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val items = supabase.postgrest.from(TABLE_ANNOUNCEMENTS)
                .select {
                    filter {
                        eq("is_active", true)
                    }
                    order(column = "is_pinned", order = Order.DESCENDING)
                    order(column = "created_at", order = Order.DESCENDING)
                    limit(limitCount.toLong())
                }
                .decodeList<AnnouncementItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun getAllAnnouncements(category: String? = null): Flow<Result<List<AnnouncementItem>>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            val normalizedCategory = category?.trim()?.uppercase(Locale.US)?.takeIf {
                it.isNotEmpty() && it != "ALL"
            }
            val items = supabase.postgrest.from(TABLE_ANNOUNCEMENTS)
                .select {
                    if (normalizedCategory != null) {
                        filter {
                            eq("category", normalizedCategory)
                        }
                    }
                    order(column = "is_active", order = Order.DESCENDING)
                    order(column = "is_pinned", order = Order.DESCENDING)
                    order(column = "created_at", order = Order.DESCENDING)
                    limit(50)
                }
                .decodeList<AnnouncementItem>()
            emit(Result.Success(items))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun createAnnouncement(
        title: String,
        content: String,
        category: String,
        isPinned: Boolean
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            val trimmedTitle = title.trim()
            val trimmedContent = content.trim()
            require(trimmedTitle.length in 3..140) { "Judul pengumuman harus antara 3 hingga 140 karakter." }
            require(trimmedContent.length >= 5) { "Isi pengumuman minimal 5 karakter." }

            val userId = requireAuthenticatedUserId()
            supabase.postgrest.from(TABLE_ANNOUNCEMENTS).insert(
                CreateAnnouncementPayload(
                    title = trimmedTitle,
                    content = trimmedContent,
                    category = category.trim().uppercase(Locale.US),
                    isPinned = isPinned,
                    isActive = true,
                    createdBy = userId
                )
            )
            emit(Result.Success("Pengumuman berhasil dipublikasikan"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun updateAnnouncementStatus(
        announcementId: String,
        isPinned: Boolean,
        isActive: Boolean
    ): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.from(TABLE_ANNOUNCEMENTS).update(
                UpdateAnnouncementStatusPayload(
                    isPinned = isPinned,
                    isActive = isActive
                )
            ) {
                filter {
                    eq("id", announcementId)
                }
            }
            emit(Result.Success("Status pengumuman berhasil diperbarui"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    fun deleteAnnouncement(announcementId: String): Flow<Result<String>> = flow {
        emit(Result.Loading)
        try {
            requireAuthenticatedUserId()
            supabase.postgrest.from(TABLE_ANNOUNCEMENTS).delete {
                filter {
                    eq("id", announcementId)
                }
            }
            emit(Result.Success("Pengumuman berhasil dihapus"))
        } catch (e: Exception) {
            emit(Result.Error(parseErrorMessage(e)))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun uploadAttachment(
        bucketName: String,
        userId: String,
        file: File
    ): Pair<String, String> {
        val storagePath = "$userId/${System.currentTimeMillis()}_${UUID.randomUUID()}.jpg"
        val bucket = supabase.storage.from(bucketName)
        bucket.upload(path = storagePath, data = file.readBytes()) {
            upsert = false
        }
        return storagePath to bucket.publicUrl(storagePath)
    }

    private suspend fun resolveAllowedApplicantIds(userId: String): Set<String> {
        val approverRole = currentApproverRole(userId)
        val allowedApplicantRoles = allowedApplicantRolesForApprover(approverRole)
        if (allowedApplicantRoles.isEmpty()) return emptySet()

        return supabase.postgrest.from(TABLE_PROFILES)
            .select(Columns.list("id", "role"))
            .decodeList<ProfileRoleDto>()
            .filter { profile ->
                profile.id != userId &&
                    profile.role.uppercase(Locale.US) in allowedApplicantRoles
            }
            .map { it.id }
            .toSet()
    }

    private fun normalizeApprovalStatusFilter(statusFilter: String?): String? {
        return statusFilter?.trim()?.uppercase(Locale.US)?.takeIf {
            it.isNotEmpty() && it != "ALL"
        }
    }

    private suspend fun currentApproverRole(userId: String): String {
        return fetchProfile(userId)?.role?.uppercase(Locale.US)
            ?: _userSession.value?.role?.uppercase(Locale.US)
            ?: "EMPLOYEE"
    }

    private suspend fun fetchLeaveBalance(userId: String?, year: Int?): LeaveBalanceItem? {
        return supabase.postgrest.rpc(
            function = "get_leave_balance",
            parameters = buildJsonObject {
                userId?.let { put("p_user_id", it) }
                year?.let { put("p_year", it) }
            }
        ).decodeList<LeaveBalanceItem>().firstOrNull()
    }

    private suspend fun fetchProfile(userId: String): ProfileDto? {
        return supabase.postgrest.from(TABLE_PROFILES)
            .select {
                filter {
                    eq("id", userId)
                }
                limit(1)
            }
            .decodeSingleOrNull<ProfileDto>()
    }

    private suspend fun requireAuthenticatedUserId(): String {
        val currentId = supabase.auth.currentUserOrNull()?.id
            ?: supabase.auth.currentSessionOrNull()?.user?.id
        if (!currentId.isNullOrBlank()) return currentId

        // Wait briefly in case Auth is still loading stored session on cold start.
        supabase.auth.awaitInitialization()
        return supabase.auth.currentUserOrNull()?.id
            ?: supabase.auth.currentSessionOrNull()?.user?.id
            ?: throw IllegalStateException("Sesi login telah berakhir. Silakan masuk kembali.")
    }

    private fun ProfileDto.toUserModel(token: String): UserModel {
        return UserModel(
            userId = id,
            name = name,
            email = email,
            department = department,
            role = role,
            token = token,
            avatarUrl = avatarUrl,
            isLogin = true
        )
    }

    private fun parseErrorMessage(e: Exception): String {
        return when (e) {
            is RestException -> {
                val combined = listOfNotNull(e.description, e.error, e.message).joinToString(" ")
                when {
                    combined.contains("invalid_credentials", ignoreCase = true) ||
                        combined.contains("Invalid login credentials", ignoreCase = true) ->
                        "Email atau kata sandi salah"
                    combined.contains("email_not_confirmed", ignoreCase = true) ||
                        combined.contains("Email not confirmed", ignoreCase = true) ->
                        "Email belum dikonfirmasi"
                    combined.contains("PGRST205", ignoreCase = true) ||
                        combined.contains("Could not find the table", ignoreCase = true) ||
                        combined.contains("PGRST202", ignoreCase = true) ||
                        combined.contains("Could not find the function", ignoreCase = true) ->
                        "Skema atau fungsi terbaru belum tersedia di Supabase. Jalankan skrip SQL migrasi terbaru."
                    else -> (e.description ?: e.error).ifBlank { "Terjadi kesalahan pada server Supabase" }
                }
            }
            is HttpRequestException -> "Gagal terhubung ke server Supabase. Periksa koneksi internet Anda."
            else -> e.localizedMessage ?: "Terjadi kesalahan yang tidak diketahui"
        }
    }

    @Serializable
    private data class ProfileRoleDto(
        @SerialName("id") val id: String,
        @SerialName("role") val role: String
    )

    @Serializable
    private data class LeaveOwnerDto(
        @SerialName("id") val id: String,
        @SerialName("user_id") val userId: String
    )

    @Serializable
    private data class CreateLeavePayload(
        @SerialName("user_id") val userId: String,
        @SerialName("leave_type") val leaveType: String,
        @SerialName("start_date") val startDate: String,
        @SerialName("end_date") val endDate: String,
        @SerialName("reason") val reason: String,
        @SerialName("attachment_url") val attachmentUrl: String? = null
    )

    @Serializable
    private data class CreateAttendanceCorrectionPayload(
        @SerialName("user_id") val userId: String,
        @SerialName("target_date") val targetDate: String,
        @SerialName("correction_type") val correctionType: String,
        @SerialName("requested_clock_in") val requestedClockIn: String? = null,
        @SerialName("requested_clock_out") val requestedClockOut: String? = null,
        @SerialName("reason") val reason: String,
        @SerialName("attachment_url") val attachmentUrl: String? = null
    )

    @Serializable
    private data class CreateHolidayPayload(
        @SerialName("holiday_date") val holidayDate: String,
        @SerialName("name") val name: String,
        @SerialName("is_collective_leave") val isCollectiveLeave: Boolean,
        @SerialName("created_by") val createdBy: String
    )

    @Serializable
    private data class CreateOvertimePayload(
        @SerialName("user_id") val userId: String,
        @SerialName("overtime_date") val overtimeDate: String,
        @SerialName("start_time") val startTime: String,
        @SerialName("end_time") val endTime: String,
        @SerialName("reason") val reason: String,
        @SerialName("attachment_url") val attachmentUrl: String? = null
    )

    @Serializable
    private data class CreateReimbursementPayload(
        @SerialName("user_id") val userId: String,
        @SerialName("expense_date") val expenseDate: String,
        @SerialName("category") val category: String,
        @SerialName("title") val title: String,
        @SerialName("amount") val amount: Long,
        @SerialName("description") val description: String,
        @SerialName("receipt_url") val receiptUrl: String? = null
    )

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    private data class CreateAnnouncementPayload(
        @SerialName("title") val title: String,
        @SerialName("content") val content: String,
        @EncodeDefault(EncodeDefault.Mode.ALWAYS)
        @SerialName("category") val category: String,
        @EncodeDefault(EncodeDefault.Mode.ALWAYS)
        @SerialName("is_pinned") val isPinned: Boolean,
        @EncodeDefault(EncodeDefault.Mode.ALWAYS)
        @SerialName("is_active") val isActive: Boolean,
        @SerialName("created_by") val createdBy: String
    )

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    private data class UpdateAnnouncementStatusPayload(
        @EncodeDefault(EncodeDefault.Mode.ALWAYS)
        @SerialName("is_pinned") val isPinned: Boolean,
        @EncodeDefault(EncodeDefault.Mode.ALWAYS)
        @SerialName("is_active") val isActive: Boolean
    )

    companion object {
        private const val TABLE_PROFILES = "profiles"
        private const val TABLE_ATTENDANCES = "attendances"
        private const val TABLE_ATTENDANCE_CORRECTIONS = "attendance_corrections"
        private const val TABLE_LEAVES = "leaves"
        private const val TABLE_HOLIDAYS = "holidays"
        private const val TABLE_OVERTIMES = "overtimes"
        private const val TABLE_REIMBURSEMENTS = "reimbursements"
        private const val TABLE_PAYSLIPS = "payslips"
        private const val TABLE_ANNOUNCEMENTS = "announcements"
        private const val TABLE_OFFICE_SETTINGS = "office_settings"
        private const val TABLE_USER_SETTINGS = "user_settings"

        private const val BUCKET_ATTENDANCE_PHOTOS = "attendance-photos"
        private const val BUCKET_LEAVE_ATTACHMENTS = "leave-attachments"
        private const val BUCKET_CLAIM_ATTACHMENTS = "claim-attachments"
        private const val BUCKET_AVATARS = "avatars"

        internal fun allowedApplicantRolesForApprover(approverRole: String): Set<String> {
            return when (approverRole.uppercase(Locale.US)) {
                "HR" -> setOf("EMPLOYEE", "MANAGER")
                "MANAGER" -> setOf("HR")
                else -> emptySet()
            }
        }

        @Volatile
        private var instance: SimbasRepository? = null

        fun getInstance(
            supabase: SupabaseClient
        ): SimbasRepository =
            instance ?: synchronized(this) {
                instance ?: SimbasRepository(supabase)
            }.also { instance = it }
    }
}