package com.example.simbasapp.ui.team

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.TeamAttendanceItem
import com.example.simbasapp.data.remote.response.TeamAttendanceSummary
import com.example.simbasapp.data.remote.response.summarizeTeamAttendance
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.ProfileAvatar
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toIsoDateUtc
import com.example.simbasapp.utils.toUtcDateMillis

private enum class TeamStatusFilter(val label: String) {
    ALL("Semua"),
    ON_TIME("Tepat Waktu"),
    LATE("Terlambat"),
    ON_LEAVE("Cuti/Izin"),
    NOT_CLOCKED_IN("Belum Absen")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamAttendanceScreen(
    viewModel: TeamAttendanceViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToAttendanceDetail: (String) -> Unit
) {
    val selectedDate by viewModel.selectedDate.collectAsState()
    val teamState by viewModel.teamState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    var statusFilter by remember { mutableStateOf(TeamStatusFilter.ALL) }
    var departmentFilter by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadTeamAttendance(manual = false)
    }

    val effectiveDateLabel = remember(selectedDate, teamState) {
        val rawDate = selectedDate ?: (teamState as? Result.Success)?.data?.firstOrNull()?.attendanceDate
        if (!rawDate.isNullOrBlank()) rawDate.toFormattedDate() else "Hari Ini"
    }

    if (showDatePicker) {
        val initialMillis = remember(selectedDate, teamState) {
            val rawDate = selectedDate ?: (teamState as? Result.Success)?.data?.firstOrNull()?.attendanceDate
            rawDate?.toUtcDateMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            viewModel.selectDate(millis.toIsoDateUtc())
                        }
                        showDatePicker = false
                    },
                    enabled = datePickerState.selectedDateMillis != null
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Kehadiran Tim")
                        Text(
                            text = effectiveDateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    if (selectedDate != null) {
                        IconButton(onClick = { viewModel.selectDate(null) }) {
                            Icon(Icons.Default.Today, contentDescription = "Hari Ini")
                        }
                    }
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = "Pilih Tanggal")
                    }
                    IconButton(
                        onClick = { viewModel.loadTeamAttendance(manual = true) },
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
            onRefresh = { viewModel.loadTeamAttendance(manual = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (val state = teamState) {
                is Result.Loading -> LoadingIndicator()
                is Result.Error -> ErrorView(
                    message = state.error,
                    onRetry = { viewModel.loadTeamAttendance(manual = true) }
                )
                is Result.Success -> {
                    val items = state.data
                    val departments = remember(items) {
                        items.map { it.department }.filter { it.isNotBlank() }.distinct().sorted()
                    }
                    val departmentScopedItems = remember(items, departmentFilter) {
                        if (departmentFilter == null) items
                        else items.filter { it.department.equals(departmentFilter, ignoreCase = true) }
                    }
                    val summary = remember(departmentScopedItems) {
                        departmentScopedItems.summarizeTeamAttendance()
                    }
                    val filteredItems = remember(departmentScopedItems, statusFilter) {
                        when (statusFilter) {
                            TeamStatusFilter.ALL -> departmentScopedItems
                            TeamStatusFilter.ON_TIME -> departmentScopedItems.filter {
                                it.teamStatus.equals("ON_TIME", ignoreCase = true)
                            }
                            TeamStatusFilter.LATE -> departmentScopedItems.filter {
                                it.teamStatus.equals("LATE", ignoreCase = true)
                            }
                            TeamStatusFilter.ON_LEAVE -> departmentScopedItems.filter {
                                it.teamStatus.equals("ON_LEAVE", ignoreCase = true)
                            }
                            TeamStatusFilter.NOT_CLOCKED_IN -> departmentScopedItems.filter {
                                it.teamStatus.equals("NOT_CLOCKED_IN", ignoreCase = true) ||
                                    it.teamStatus.equals("ABSENT", ignoreCase = true)
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            TeamSummaryCard(summary = summary)
                        }

                        if (departments.size > 1) {
                            item {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    item {
                                        FilterChip(
                                            selected = departmentFilter == null,
                                            onClick = { departmentFilter = null },
                                            label = { Text("Semua Dept") }
                                        )
                                    }
                                    items(departments) { dept ->
                                        FilterChip(
                                            selected = departmentFilter == dept,
                                            onClick = {
                                                departmentFilter = if (departmentFilter == dept) null else dept
                                            },
                                            label = { Text(dept) }
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(TeamStatusFilter.entries) { filter ->
                                    FilterChip(
                                        selected = statusFilter == filter,
                                        onClick = { statusFilter = filter },
                                        label = { Text(filter.label) }
                                    )
                                }
                            }
                        }

                        if (filteredItems.isEmpty()) {
                            item {
                                Text(
                                    text = "Tidak ada data karyawan untuk filter yang dipilih.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        } else {
                            items(filteredItems, key = { it.userId }) { member ->
                                TeamAttendanceCard(
                                    item = member,
                                    onClick = member.attendanceId?.let { id ->
                                        { onNavigateToAttendanceDetail(id) }
                                    }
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
private fun TeamSummaryCard(summary: TeamAttendanceSummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rekap Kehadiran",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Total ${summary.total} Karyawan",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryStat("Tepat Waktu", summary.onTime, Color(0xFF2E7D32), Modifier.weight(1f))
                SummaryStat("Terlambat", summary.late, Color(0xFFEF6C00), Modifier.weight(1f))
                SummaryStat("Cuti/Izin", summary.onLeave, Color(0xFF5E35B1), Modifier.weight(1f))
                SummaryStat("Belum Absen", summary.notClockedIn, Color(0xFF616161), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryStat(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TeamAttendanceCard(
    item: TeamAttendanceItem,
    onClick: (() -> Unit)?
) {
    val content: @Composable ColumnScope.() -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProfileAvatar(
                name = item.employeeName,
                avatarUrl = item.avatarUrl,
                size = 44.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.employeeName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = buildString {
                        append("${item.department} • ${item.role}")
                        if (!item.employeeCode.isNullOrBlank()) {
                            append(" (${item.employeeCode})")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                when {
                    item.attendanceId != null -> {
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
                    item.teamStatus.equals("ON_LEAVE", ignoreCase = true) -> {
                        Text(
                            text = "Izin disetujui: ${item.leaveType?.replace("_", " ") ?: "Cuti/Izin"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF5E35B1)
                        )
                    }
                    else -> {
                        Text(
                            text = "Belum ada catatan absensi pada tanggal ini",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusBadge(status = item.teamStatus)
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Lihat Detail",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (onClick != null) {
        ElevatedCard(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}
