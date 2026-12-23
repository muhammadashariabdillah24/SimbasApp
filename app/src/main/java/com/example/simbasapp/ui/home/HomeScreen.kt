package com.example.simbasapp.ui.home

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.model.UserModel
import com.example.simbasapp.data.remote.response.AttendanceItem
import com.example.simbasapp.ui.components.ProfileAvatar
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.utils.LocationUtils
import com.example.simbasapp.utils.deleteCachedCameraImage
import com.example.simbasapp.utils.getImageUri
import com.example.simbasapp.utils.getIndonesianGreeting
import com.example.simbasapp.utils.getRecentMonthOptions
import com.example.simbasapp.utils.getTodayHeaderDate
import com.example.simbasapp.utils.prepareCompressedImageFile
import com.example.simbasapp.utils.toFormattedDate
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    user: UserModel,
    viewModel: HomeViewModel,
    onNavigateToAttendanceDetail: (String) -> Unit = {},
    onNavigateToTeamAttendance: () -> Unit = {},
    onNavigateToCorrectionList: () -> Unit = {},
    onNavigateToHolidayCalendar: () -> Unit = {},
    onNavigateToClaimList: () -> Unit = {},
    onNavigateToEmployeeDirectory: () -> Unit = {},
    onNavigateToHrPayrollIssue: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appSettings by viewModel.appSettings.collectAsState()
    val todayState by viewModel.todayAttendance.collectAsState()
    val todayHoliday by viewModel.todayHoliday.collectAsState()
    val historyState by viewModel.historyState.collectAsState()
    val selectedMonthKey by viewModel.selectedMonthKey.collectAsState()
    val submitState by viewModel.submitState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    val monthOptions = remember { getRecentMonthOptions(count = 6) }
    val isHr = remember(user.role) { user.role.equals("HR", ignoreCase = true) }

    var tempUri by remember { mutableStateOf<Uri?>(null) }
    var capturedUri by remember { mutableStateOf<Uri?>(null) }
    var latitude by remember { mutableStateOf<Double?>(null) }
    var longitude by remember { mutableStateOf<Double?>(null) }
    var addressName by remember { mutableStateOf<String?>(null) }
    var isFetchingLoc by remember { mutableStateOf(false) }
    var isPreparingPhoto by remember { mutableStateOf(false) }

    LaunchedEffect(user.userId) {
        viewModel.refresh(manual = false)
    }

    val greeting = remember { getIndonesianGreeting() }
    val todayDateLabel = remember { getTodayHeaderDate() }

    val distanceMeters = remember(latitude, longitude, appSettings.officeLatitude, appSettings.officeLongitude) {
        val lat = latitude
        val lon = longitude
        if (lat != null && lon != null) {
            LocationUtils.calculateDistanceMeters(
                lat,
                lon,
                appSettings.officeLatitude,
                appSettings.officeLongitude
            )
        } else {
            null
        }
    }
    val isWithinOfficeRadius = remember(distanceMeters, appSettings.officeRadiusMeters) {
        distanceMeters != null && LocationUtils.isWithinRadius(distanceMeters, appSettings.officeRadiusMeters)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            if (capturedUri != null && capturedUri != tempUri) {
                deleteCachedCameraImage(context, capturedUri)
            }
            capturedUri = tempUri
        } else {
            deleteCachedCameraImage(context, tempUri)
        }
        tempUri = null
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val locGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        if (locGranted) {
            scope.launch {
                isFetchingLoc = true
                val loc = LocationUtils.getCurrentLocation(context)
                latitude = loc?.latitude
                longitude = loc?.longitude
                addressName = if (loc != null) {
                    LocationUtils.getAddressName(context, loc.latitude, loc.longitude)
                } else {
                    null
                }
                isFetchingLoc = false
            }
        }
        if (cameraGranted) {
            val uri = getImageUri(context)
            tempUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "Izin kamera & lokasi diperlukan untuk absensi", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(submitState) {
        when (val state = submitState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                deleteCachedCameraImage(context, capturedUri)
                capturedUri = null
                viewModel.resetSubmitState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetSubmitState()
            }
            else -> Unit
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "SimbasApp",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Absensi & Beranda • $todayDateLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refresh(manual = true) },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh(manual = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Bagian Profil & Ucapan Selamat Pagi/Siang/Sore/Malam
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ProfileAvatar(
                                name = user.name,
                                avatarUrl = user.avatarUrl,
                                size = 60.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$greeting,",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = user.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "${user.department} • ${user.role}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }

                if (user.canApproveLeave) {
                    item {
                        ElevatedCard(
                            onClick = onNavigateToTeamAttendance,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Dashboard Kehadiran Tim",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Pantau absensi harian karyawan & status cuti",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Buka Dashboard Kehadiran Tim",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (isHr) {
                    item {
                        ElevatedCard(
                            onClick = onNavigateToEmployeeDirectory,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Badge,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Direktori & Data Karyawan (HR)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Kelola NIK, departemen, jabatan, dan gaji pokok karyawan",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Buka Direktori Karyawan",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        ElevatedCard(
                            onClick = onNavigateToHrPayrollIssue,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Payments,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Penerbitan Slip Gaji (Payroll HR)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Hitung otomatis lembur & reimbursement lalu terbitkan slip gaji",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Buka Penerbitan Slip Gaji",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    ElevatedCard(
                        onClick = onNavigateToCorrectionList,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EditCalendar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Koreksi Absensi",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Ajukan perbaikan jam masuk/pulang jika lupa absen atau kendala GPS",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Buka Koreksi Absensi",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    ElevatedCard(
                        onClick = onNavigateToClaimList,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lembur & Reimbursement",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Ajukan jam lembur & klaim biaya operasional ke slip gaji",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Buka Lembur & Reimbursement",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    ElevatedCard(
                        onClick = onNavigateToHolidayCalendar,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Kalender Hari Libur",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Daftar libur nasional & cuti bersama perusahaan",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Buka Kalender Hari Libur",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                todayHoliday?.let { holiday ->
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EventAvailable,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Column {
                                    Text(
                                        text = if (holiday.isCollectiveLeave) "Hari Ini Cuti Bersama" else "Hari Ini Libur Nasional",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = holiday.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // Ringkasan Kehadiran Hari Ini
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Kehadiran Hari Ini",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (todayState is Result.Success) {
                                    val item = (todayState as Result.Success).data
                                    if (item != null) StatusBadge(status = item.status)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            when (val state = todayState) {
                                is Result.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                is Result.Error -> Text(
                                    text = state.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                is Result.Success -> {
                                    val item = state.data
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceAround
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Jam Masuk", style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                text = item?.clockIn ?: "--:--",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Jam Pulang", style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                text = item?.clockOut ?: "--:--",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val toleranceLabel = if (appSettings.lateToleranceMinutes > 0) {
                                        " • Toleransi ${appSettings.lateToleranceMinutes} mnt"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "Jam kerja: ${appSettings.workStartTime} - ${appSettings.workEndTime} WIB$toleranceLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Kartu Absensi Kehadiran (Selfie + GPS + Geofencing)
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Absensi Kehadiran",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                            )

                            if (capturedUri != null) {
                                AsyncImage(
                                    model = capturedUri,
                                    contentDescription = "Selfie Absensi",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = when {
                                            isFetchingLoc -> "Mendeteksi lokasi GPS..."
                                            !addressName.isNullOrBlank() -> addressName!!
                                            latitude != null && longitude != null ->
                                                "GPS: ${String.format(Locale.US, "%.5f, %.5f", latitude, longitude)}"
                                            else -> "Koordinat GPS belum diambil"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (!isFetchingLoc && !addressName.isNullOrBlank() && latitude != null && longitude != null) {
                                        Text(
                                            text = "${String.format(Locale.US, "%.5f, %.5f", latitude, longitude)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (distanceMeters != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val roundedDistance = distanceMeters.roundToInt()
                                val maxRadius = appSettings.officeRadiusMeters.roundToInt()
                                val (statusText, statusColor) = when {
                                    !appSettings.geofenceEnabled ->
                                        "Mode WFA aktif (${roundedDistance} m dari ${appSettings.officeName})" to
                                            MaterialTheme.colorScheme.primary
                                    isWithinOfficeRadius ->
                                        "Dalam radius ${appSettings.officeName} (${roundedDistance} m / maks ${maxRadius} m)" to
                                            Color(0xFF2E7D32)
                                    else ->
                                        "Di luar radius ${appSettings.officeName} (${roundedDistance} m, maks ${maxRadius} m)" to
                                            MaterialTheme.colorScheme.error
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = statusColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedButton(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.CAMERA,
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (capturedUri == null) "Ambil Selfie & Lokasi GPS" else "Ulangi Foto Selfie")
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            val isSubmitting = submitState is Result.Loading || isPreparingPhoto
                            val geofenceAllowed = !appSettings.geofenceEnabled || isWithinOfficeRadius
                            val canSubmit = !isSubmitting &&
                                capturedUri != null &&
                                latitude != null &&
                                longitude != null &&
                                geofenceAllowed

                            val resolvedLocationName = remember(addressName, latitude, longitude, distanceMeters) {
                                val lat = latitude
                                val lon = longitude
                                if (lat == null || lon == null) {
                                    null
                                } else {
                                    val base = addressName ?: String.format(Locale.US, "%.5f, %.5f", lat, lon)
                                    val dist = distanceMeters?.roundToInt()
                                    if (dist != null) "$base ($dist m)" else base
                                }
                            }

                            val onSubmitAttendance: (String) -> Unit = { type ->
                                val uri = capturedUri
                                val lat = latitude
                                val lon = longitude
                                if (uri != null && lat != null && lon != null) {
                                    scope.launch {
                                        isPreparingPhoto = true
                                        try {
                                            val file = prepareCompressedImageFile(context, uri)
                                            viewModel.submitAttendance(
                                                type,
                                                lat,
                                                lon,
                                                resolvedLocationName,
                                                file
                                            )
                                        } catch (e: Exception) {
                                            Toast.makeText(
                                                context,
                                                e.localizedMessage ?: "Gagal memproses foto absensi",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } finally {
                                            isPreparingPhoto = false
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Button(
                                    onClick = { onSubmitAttendance("CLOCK_IN") },
                                    enabled = canSubmit,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Absen Masuk")
                                }
                                FilledTonalButton(
                                    onClick = { onSubmitAttendance("CLOCK_OUT") },
                                    enabled = canSubmit,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Absen Pulang")
                                }
                            }
                        }
                    }
                }

                // Riwayat Absensi
                item {
                    Text(
                        text = "Riwayat Absensi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedMonthKey == null,
                                onClick = { viewModel.selectMonthFilter(null) },
                                label = { Text("Semua (30)") }
                            )
                        }
                        items(monthOptions, key = { it.key }) { option ->
                            FilterChip(
                                selected = selectedMonthKey == option.key,
                                onClick = { viewModel.selectMonthFilter(option.key) },
                                label = { Text(option.label) }
                            )
                        }
                    }
                }

                when (val state = historyState) {
                    is Result.Loading -> item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    is Result.Error -> item {
                        Text(state.error, color = MaterialTheme.colorScheme.error)
                    }
                    is Result.Success -> {
                        if (state.data.isEmpty()) {
                            item {
                                Text(
                                    text = if (selectedMonthKey == null) {
                                        "Belum ada riwayat absensi."
                                    } else {
                                        "Tidak ada riwayat absensi pada bulan ini."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(state.data, key = { it.id }) { item ->
                                AttendanceHistoryCard(
                                    item = item,
                                    onClick = { onNavigateToAttendanceDetail(item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceHistoryCard(
    item: AttendanceItem,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.date.toFormattedDate(), fontWeight = FontWeight.Bold)
                Text(
                    text = "Masuk: ${item.clockIn ?: "-"}  |  Pulang: ${item.clockOut ?: "-"}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (!item.locationName.isNullOrBlank()) {
                    Text(
                        text = item.locationName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusBadge(status = item.status)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Lihat Detail",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}