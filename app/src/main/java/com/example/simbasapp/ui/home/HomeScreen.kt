package com.example.simbasapp.ui.home

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.model.UserModel
import com.example.simbasapp.data.remote.response.AnnouncementItem
import com.example.simbasapp.data.remote.response.AttendanceItem
import com.example.simbasapp.ui.announcement.AnnouncementCategoryChip
import com.example.simbasapp.ui.announcement.AnnouncementDetailDialog
import com.example.simbasapp.ui.components.ProfileAvatar
import com.example.simbasapp.ui.components.RoleBadge
import com.example.simbasapp.ui.components.SectionHeader
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.ui.theme.HrAdminPurpleAccent
import com.example.simbasapp.ui.theme.HrAdminPurpleContainer
import com.example.simbasapp.ui.theme.StatusSuccessGreen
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
    onNavigateToHrPayrollIssue: () -> Unit = {},
    onNavigateToAnnouncements: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appSettings by viewModel.appSettings.collectAsState()
    val todayState by viewModel.todayAttendance.collectAsState()
    val todayHoliday by viewModel.todayHoliday.collectAsState()
    val announcementsState by viewModel.announcementsState.collectAsState()
    val historyState by viewModel.historyState.collectAsState()
    val selectedMonthKey by viewModel.selectedMonthKey.collectAsState()
    val submitState by viewModel.submitState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    val monthOptions = remember { getRecentMonthOptions(count = 6) }
    val isHr = remember(user.role) { user.role.equals("HR", ignoreCase = true) }

    var selectedAnnouncement by remember { mutableStateOf<AnnouncementItem?>(null) }

    var tempUriString by rememberSaveable(user.userId) { mutableStateOf<String?>(null) }
    var capturedUriString by rememberSaveable(user.userId) { mutableStateOf<String?>(null) }
    var latitude by rememberSaveable(user.userId) { mutableStateOf<Double?>(null) }
    var longitude by rememberSaveable(user.userId) { mutableStateOf<Double?>(null) }
    var addressName by rememberSaveable(user.userId) { mutableStateOf<String?>(null) }
    var isFetchingLoc by remember { mutableStateOf(false) }
    var isPreparingPhoto by remember { mutableStateOf(false) }

    val tempUri = remember(tempUriString) { tempUriString?.let(Uri::parse) }
    val capturedUri = remember(capturedUriString) { capturedUriString?.let(Uri::parse) }

    val fetchCurrentGps: (Boolean) -> Unit = { showErrorToast ->
        if (!isFetchingLoc) {
            scope.launch {
                isFetchingLoc = true
                val loc = try {
                    LocationUtils.getCurrentLocation(context)
                } finally {
                    isFetchingLoc = false
                }
                if (loc != null) {
                    latitude = loc.latitude
                    longitude = loc.longitude
                    scope.launch {
                        LocationUtils.getAddressName(context, loc.latitude, loc.longitude)?.let { name ->
                            addressName = name
                        }
                    }
                } else if (showErrorToast) {
                    Toast.makeText(
                        context,
                        "Lokasi GPS belum didapat. Pastikan GPS aktif lalu ketuk 'Ambil Ulang GPS'.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(user.userId) {
        viewModel.refresh(manual = false)
        if (LocationUtils.hasLocationPermission(context) && (latitude == null || longitude == null)) {
            fetchCurrentGps(false)
        }
    }

    val greeting = remember { getIndonesianGreeting() }
    val todayDateLabel = remember { getTodayHeaderDate() }

    // Menghitung jarak koordinat pengguna ke titik kantor berdasarkan pengaturan geofence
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

    val locationOnlyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val locGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locGranted) {
            fetchCurrentGps(true)
        } else {
            Toast.makeText(context, "Izin lokasi diperlukan untuk mendeteksi GPS", Toast.LENGTH_SHORT).show()
        }
    }

    // Launcher kamera untuk pengambilan foto selfie absensi
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val pendingUri = tempUri
        if (success && pendingUri != null) {
            if (capturedUri != null && capturedUri != pendingUri) {
                deleteCachedCameraImage(context, capturedUri)
            }
            capturedUriString = pendingUri.toString()
            if (LocationUtils.hasLocationPermission(context) && (latitude == null || longitude == null)) {
                fetchCurrentGps(true)
            }
        } else {
            deleteCachedCameraImage(context, pendingUri)
        }
        tempUriString = null
    }

    // Launcher izin kamera & lokasi GPS secara bersamaan
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val locGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        if (locGranted && (latitude == null || longitude == null)) {
            fetchCurrentGps(false)
        } else if (!locGranted && cameraGranted) {
            Toast.makeText(context, "Izin lokasi diperlukan agar GPS terdeteksi untuk absensi", Toast.LENGTH_SHORT).show()
        }
        if (cameraGranted) {
            val uri = getImageUri(context)
            tempUriString = uri.toString()
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "Izin kamera & lokasi diperlukan untuk absensi", Toast.LENGTH_SHORT).show()
        }
    }

    // Observasi status pengiriman absensi masuk/pulang
    LaunchedEffect(submitState) {
        when (val state = submitState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                deleteCachedCameraImage(context, capturedUri)
                capturedUriString = null
                viewModel.resetSubmitState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetSubmitState()
            }
            else -> Unit
        }
    }

    selectedAnnouncement?.let { item ->
        AnnouncementDetailDialog(
            announcement = item,
            onDismiss = { selectedAnnouncement = null }
        )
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
                // 1. Kartu Profil & Ucapan Selamat Pagi/Siang/Sore/Malam (Figma Hero Card)
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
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
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f)
                                    ) {
                                        Text(
                                            text = user.department,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                    RoleBadge(role = user.role)
                                }
                            }
                        }
                    }
                }

                // 2. Kartu Dashboard Kehadiran Tim (Khusus Manager & HR)
                if (user.canApproveLeave) {
                    item {
                        ElevatedCard(
                            onClick = onNavigateToTeamAttendance,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Groups,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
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

                // 3. Kartu Modul Khusus HR Admin dengan Aksen Ungu Figma
                if (isHr) {
                    item {
                        ElevatedCard(
                            onClick = onNavigateToEmployeeDirectory,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = HrAdminPurpleAccent.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(HrAdminPurpleAccent)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(HrAdminPurpleContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Badge,
                                        contentDescription = null,
                                        tint = HrAdminPurpleAccent
                                    )
                                }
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
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = HrAdminPurpleAccent.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(HrAdminPurpleAccent)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(HrAdminPurpleContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Payments,
                                        contentDescription = null,
                                        tint = HrAdminPurpleAccent
                                    )
                                }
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

                // 4. Grid 2-Kolom Menu Cepat (Koreksi Absen & Lembur & Klaim)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ElevatedCard(
                            onClick = onNavigateToCorrectionList,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EditCalendar,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "Koreksi Absen",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Perbaikan jam masuk/pulang",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ElevatedCard(
                            onClick = onNavigateToClaimList,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ReceiptLong,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "Lembur & Klaim",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Otomatis masuk slip gaji",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 5. Kartu Kalender Hari Libur
                item {
                    ElevatedCard(
                        onClick = onNavigateToHolidayCalendar,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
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

                // Banner Informasi Jika Hari Ini Libur / Cuti Bersama
                todayHoliday?.let { holiday ->
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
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

                // 5b. Pengumuman Perusahaan
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Pengumuman Perusahaan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = onNavigateToAnnouncements) {
                            Text(if (user.canApproveLeave) "Kelola" else "Lihat Semua")
                        }
                    }
                }

                when (val annState = announcementsState) {
                    is Result.Loading -> item {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    is Result.Error -> item {
                        Text(
                            text = annState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    is Result.Success -> {
                        val announcements = annState.data
                        if (announcements.isEmpty()) {
                            item {
                                ElevatedCard(
                                    onClick = onNavigateToAnnouncements,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (user.canApproveLeave) {
                                            "Belum ada pengumuman aktif. Ketuk untuk membuat pengumuman perusahaan."
                                        } else {
                                            "Belum ada pengumuman perusahaan terbaru."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(announcements.take(3), key = { it.id }) { announcement ->
                                ElevatedCard(
                                    onClick = { selectedAnnouncement = announcement },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AnnouncementCategoryChip(category = announcement.category)
                                                if (announcement.isPinned) {
                                                    Icon(
                                                        imageVector = Icons.Default.PushPin,
                                                        contentDescription = "Disematkan",
                                                        tint = HrAdminPurpleAccent,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            if (announcement.authorName.isNotBlank()) {
                                                Text(
                                                    text = announcement.authorName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = announcement.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = announcement.content,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Ringkasan Kehadiran Hari Ini
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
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

                // 7. Kartu Absensi Kehadiran (Selfie + GPS + Geofencing)
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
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
                                            StatusSuccessGreen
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

                            Spacer(modifier = Modifier.height(8.dp))

                            TextButton(
                                onClick = {
                                    if (LocationUtils.hasLocationPermission(context)) {
                                        fetchCurrentGps(true)
                                    } else {
                                        locationOnlyLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                },
                                enabled = !isFetchingLoc
                            ) {
                                Text(
                                    if (isFetchingLoc) "Mengambil GPS..."
                                    else if (latitude == null || longitude == null) "Ambil Ulang GPS"
                                    else "Perbarui Lokasi GPS"
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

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

                            Spacer(modifier = Modifier.height(10.dp))

                            val isSubmitting = submitState is Result.Loading || isPreparingPhoto
                            val geofenceAllowed = !appSettings.geofenceEnabled || isWithinOfficeRadius
                            val todaySuccess = todayState as? Result.Success
                            val actionState = resolveAttendanceActionState(
                                isSubmitting = isSubmitting,
                                isFetchingLocation = isFetchingLoc,
                                hasSelfie = capturedUri != null,
                                hasLocation = latitude != null && longitude != null,
                                geofenceEnabled = appSettings.geofenceEnabled,
                                isWithinOfficeRadius = isWithinOfficeRadius,
                                officeRadiusMeters = appSettings.officeRadiusMeters.roundToInt(),
                                isTodayLoaded = todaySuccess != null,
                                hasClockedIn = todaySuccess?.data?.clockIn != null,
                                hasClockedOut = todaySuccess?.data?.clockOut != null
                            )

                            Text(
                                text = actionState.statusMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    actionState.isReady -> StatusSuccessGreen
                                    !geofenceAllowed && latitude != null -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            )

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
                                    enabled = actionState.canClockIn,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Absen Masuk")
                                }
                                FilledTonalButton(
                                    onClick = { onSubmitAttendance("CLOCK_OUT") },
                                    enabled = actionState.canClockOut,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Absen Pulang")
                                }
                            }
                        }
                    }
                }

                // 8. Riwayat Absensi & Filter Bulan
                item {
                    SectionHeader(
                        title = "Riwayat Absensi",
                        subtitle = "Ketuk kartu untuk melihat bukti foto & koordinat GPS",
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
        shape = RoundedCornerShape(16.dp),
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