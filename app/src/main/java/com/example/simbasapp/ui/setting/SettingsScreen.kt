package com.example.simbasapp.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.model.UserModel
import com.example.simbasapp.ui.components.ProfileAvatar
import com.example.simbasapp.utils.LocationUtils
import com.example.simbasapp.utils.formatTimeHHmm
import com.example.simbasapp.utils.parseLateToleranceMinutes
import com.example.simbasapp.utils.parseRadiusMeters
import com.example.simbasapp.utils.parseTimeHourMinute
import com.example.simbasapp.utils.prepareCompressedImageFile
import com.example.simbasapp.worker.AttendanceReminderWorker
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    user: UserModel,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appSettings by viewModel.appSettings.collectAsState()
    val avatarUpdateState by viewModel.avatarUpdateState.collectAsState()
    val passwordUpdateState by viewModel.passwordUpdateState.collectAsState()
    val settingsActionState by viewModel.settingsActionState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshSettings()
    }

    LaunchedEffect(settingsActionState) {
        when (val state = settingsActionState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetSettingsActionState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetSettingsActionState()
            }
            else -> Unit
        }
    }

    var showPasswordDialog by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isUpdatingOfficeLoc by remember { mutableStateOf(false) }
    var isPreparingAvatar by remember { mutableStateOf(false) }
    var pendingTestNotification by remember { mutableStateOf(false) }
    var showOfficeConfigDialog by remember { mutableStateOf(false) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isPreparingAvatar = true
                try {
                    val file = prepareCompressedImageFile(context, uri)
                    viewModel.updateProfileAvatar(file)
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        e.localizedMessage ?: "Gagal memproses foto profil",
                        Toast.LENGTH_SHORT
                    ).show()
                } finally {
                    isPreparingAvatar = false
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingTestNotification) {
                AttendanceReminderWorker.triggerNow(context)
                Toast.makeText(context, "Notifikasi pengingat tes dikirim", Toast.LENGTH_SHORT).show()
            } else {
                viewModel.setReminderEnabled(true)
                AttendanceReminderWorker.schedule(context)
            }
        } else {
            if (!pendingTestNotification) {
                viewModel.setReminderEnabled(false)
            }
            Toast.makeText(context, "Izin notifikasi diperlukan untuk pengingat absensi", Toast.LENGTH_SHORT).show()
        }
        pendingTestNotification = false
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!granted) {
            Toast.makeText(context, "Izin lokasi diperlukan untuk menetapkan titik kantor", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isUpdatingOfficeLoc = true
            val loc = LocationUtils.getCurrentLocation(context)
            if (loc != null) {
                val addr = LocationUtils.getAddressName(context, loc.latitude, loc.longitude)
                val officeName = addr ?: "Kantor (${String.format(Locale.US, "%.4f, %.4f", loc.latitude, loc.longitude)})"
                viewModel.updateOfficeLocation(
                    name = officeName,
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    radiusMeters = appSettings.officeRadiusMeters
                )
            } else {
                Toast.makeText(context, "Gagal mendapatkan koordinat GPS saat ini", Toast.LENGTH_SHORT).show()
            }
            isUpdatingOfficeLoc = false
        }
    }

    LaunchedEffect(avatarUpdateState) {
        when (val state = avatarUpdateState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetAvatarUpdateState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetAvatarUpdateState()
            }
            else -> Unit
        }
    }

    LaunchedEffect(passwordUpdateState) {
        when (val state = passwordUpdateState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                newPassword = ""
                confirmPassword = ""
                showPasswordDialog = false
                viewModel.resetPasswordUpdateState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetPasswordUpdateState()
            }
            else -> Unit
        }
    }

    if (showPasswordDialog) {
        val isSavingPassword = passwordUpdateState is Result.Loading
        val passwordsMatch = newPassword == confirmPassword
        val isValidPassword = newPassword.length >= 6 && passwordsMatch

        AlertDialog(
            onDismissRequest = { if (!isSavingPassword) showPasswordDialog = false },
            title = { Text("Ubah Kata Sandi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("Kata Sandi Baru (min. 6 karakter)") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Konfirmasi Kata Sandi Baru") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = confirmPassword.isNotEmpty() && !passwordsMatch,
                        supportingText = if (confirmPassword.isNotEmpty() && !passwordsMatch) {
                            { Text("Konfirmasi kata sandi tidak cocok") }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.changePassword(newPassword) },
                    enabled = !isSavingPassword && isValidPassword
                ) {
                    Text(if (isSavingPassword) "Menyimpan..." else "Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPasswordDialog = false },
                    enabled = !isSavingPassword
                ) {
                    Text("Batal")
                }
            }
        )
    }

    if (showOfficeConfigDialog) {
        OfficeConfigDialog(
            initialOfficeName = appSettings.officeName,
            initialRadiusMeters = appSettings.officeRadiusMeters,
            initialWorkStartTime = appSettings.workStartTime,
            initialWorkEndTime = appSettings.workEndTime,
            initialLateToleranceMinutes = appSettings.lateToleranceMinutes,
            isSaving = settingsActionState is Result.Loading,
            onDismiss = { showOfficeConfigDialog = false },
            onSave = { name, radius, startTime, endTime, tolerance ->
                viewModel.updateOfficeConfiguration(
                    officeName = name,
                    radiusMeters = radius,
                    workStartTime = startTime,
                    workEndTime = endTime,
                    lateToleranceMinutes = tolerance
                )
                showOfficeConfigDialog = false
            }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Profil & Akun") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Kartu Profil & Foto Profil
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ProfileAvatar(
                            name = user.name,
                            avatarUrl = user.avatarUrl,
                            size = 64.dp
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(user.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(user.email, style = MaterialTheme.typography.bodyMedium)
                            Text("Departemen: ${user.department}", style = MaterialTheme.typography.bodySmall)
                            Text("Hak Akses: ${user.role}", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    val isUploadingAvatar = avatarUpdateState is Result.Loading || isPreparingAvatar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { avatarPickerLauncher.launch("image/*") },
                            enabled = !isUploadingAvatar,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isUploadingAvatar) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Mengunggah...")
                            } else {
                                Icon(Icons.Default.CameraAlt, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ubah Foto")
                            }
                        }
                        OutlinedButton(
                            onClick = { showPasswordDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kata Sandi")
                        }
                    }
                }
            }

            // Kartu Pengingat Absensi (WorkManager)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Pengingat Absensi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notifikasi Pengingat Berkala", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Mengingatkan absen masuk/pulang setiap 12 jam",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = appSettings.reminderEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        pendingTestNotification = false
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.setReminderEnabled(true)
                                        AttendanceReminderWorker.schedule(context)
                                    }
                                } else {
                                    viewModel.setReminderEnabled(false)
                                    AttendanceReminderWorker.cancel(context)
                                }
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                pendingTestNotification = true
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                AttendanceReminderWorker.triggerNow(context)
                                Toast.makeText(context, "Notifikasi pengingat tes dikirim", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kirim Notifikasi Tes")
                    }
                }
            }

            // Kartu Lokasi Kantor & Jam Kerja (Geofence)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Lokasi Kantor & Jam Kerja",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = appSettings.officeName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Koordinat: ${String.format(Locale.US, "%.5f, %.5f", appSettings.officeLatitude, appSettings.officeLongitude)} • Radius maks ${appSettings.officeRadiusMeters.toInt()} m",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Jam Kerja: ${appSettings.workStartTime} - ${appSettings.workEndTime} WIB • Toleransi terlambat ${appSettings.lateToleranceMinutes} menit",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (user.canApproveLeave) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Wajib Dalam Radius Kantor", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (appSettings.geofenceEnabled) "Absen diblokir jika di luar radius" else "Mode WFA aktif (bebas lokasi)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = appSettings.geofenceEnabled,
                                onCheckedChange = { viewModel.setGeofenceEnabled(it) }
                            )
                        }

                        OutlinedButton(
                            onClick = { showOfficeConfigDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Atur Radius & Jam Kerja")
                        }

                        OutlinedButton(
                            onClick = {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            enabled = !isUpdatingOfficeLoc,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (isUpdatingOfficeLoc) "Mengambil Lokasi GPS..."
                                else "Set Lokasi Saya sebagai Titik Kantor"
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { viewModel.logout() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Keluar (Logout)")
            }
        }
    }
}

private enum class ActiveTimeTarget {
    WORK_START,
    WORK_END
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OfficeConfigDialog(
    initialOfficeName: String,
    initialRadiusMeters: Float,
    initialWorkStartTime: String,
    initialWorkEndTime: String,
    initialLateToleranceMinutes: Int,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Float, String, String, Int) -> Unit
) {
    var officeName by remember(initialOfficeName) { mutableStateOf(initialOfficeName) }
    var radiusText by remember(initialRadiusMeters) { mutableStateOf(initialRadiusMeters.toInt().toString()) }
    var workStartTime by remember(initialWorkStartTime) { mutableStateOf(initialWorkStartTime) }
    var workEndTime by remember(initialWorkEndTime) { mutableStateOf(initialWorkEndTime) }
    var toleranceText by remember(initialLateToleranceMinutes) {
        mutableStateOf(initialLateToleranceMinutes.toString())
    }
    var activeTimeTarget by remember { mutableStateOf<ActiveTimeTarget?>(null) }

    val parsedRadius = parseRadiusMeters(radiusText)
    val parsedTolerance = parseLateToleranceMinutes(toleranceText)
    val isFormValid = officeName.isNotBlank() && parsedRadius != null && parsedTolerance != null

    activeTimeTarget?.let { target ->
        val initialPair = parseTimeHourMinute(
            if (target == ActiveTimeTarget.WORK_START) workStartTime else workEndTime
        ) ?: (if (target == ActiveTimeTarget.WORK_START) 9 to 0 else 17 to 0)
        val timePickerState = rememberTimePickerState(
            initialHour = initialPair.first,
            initialMinute = initialPair.second,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { activeTimeTarget = null },
            title = {
                Text(
                    if (target == ActiveTimeTarget.WORK_START) "Pilih Jam Masuk" else "Pilih Jam Pulang"
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val formatted = formatTimeHHmm(timePickerState.hour, timePickerState.minute)
                        if (target == ActiveTimeTarget.WORK_START) {
                            workStartTime = formatted
                        } else {
                            workEndTime = formatted
                        }
                        activeTimeTarget = null
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTimeTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Atur Radius & Jam Kerja") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = officeName,
                    onValueChange = { officeName = it },
                    label = { Text("Nama Kantor") },
                    singleLine = true,
                    isError = officeName.isBlank(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = radiusText,
                    onValueChange = { radiusText = it },
                    label = { Text("Radius Geofence (meter)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = parsedRadius == null,
                    supportingText = {
                        Text(
                            if (parsedRadius == null) "Masukkan angka 10 - 50000 meter"
                            else "Batas jarak absensi dari titik kantor"
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                TimeSelectorField(
                    label = "Jam Masuk (WIB)",
                    value = workStartTime,
                    onClick = { activeTimeTarget = ActiveTimeTarget.WORK_START }
                )
                TimeSelectorField(
                    label = "Jam Pulang (WIB)",
                    value = workEndTime,
                    onClick = { activeTimeTarget = ActiveTimeTarget.WORK_END }
                )
                OutlinedTextField(
                    value = toleranceText,
                    onValueChange = { toleranceText = it },
                    label = { Text("Toleransi Terlambat (menit)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = parsedTolerance == null,
                    supportingText = {
                        Text(
                            if (parsedTolerance == null) "Masukkan angka 0 - 180 menit"
                            else "Status LATE jika lewat jam masuk + toleransi"
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val radius = parsedRadius ?: return@Button
                    val tolerance = parsedTolerance ?: return@Button
                    onSave(officeName.trim(), radius, workStartTime, workEndTime, tolerance)
                },
                enabled = !isSaving && isFormValid
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun TimeSelectorField(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(Icons.Default.AccessTime, contentDescription = "Pilih Jam")
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(onClick = onClick)
        )
    }
}
