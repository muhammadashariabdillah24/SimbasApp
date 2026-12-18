package com.example.simbasapp.ui.holiday

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.HolidayItem
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toIsoDateUtc
import com.example.simbasapp.utils.toUtcDateMillis
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidayCalendarScreen(
    canManageHolidays: Boolean,
    viewModel: HolidayViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val selectedYear by viewModel.selectedYear.collectAsState()
    val holidaysState by viewModel.holidaysState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val actionState by viewModel.actionState.collectAsState()

    val currentYear = remember {
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta")).get(Calendar.YEAR)
    }
    val yearOptions = remember(currentYear) {
        listOf(currentYear, currentYear + 1)
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<HolidayItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadHolidays(manual = false)
    }

    LaunchedEffect(actionState) {
        when (val state = actionState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetActionState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetActionState()
            }
            else -> Unit
        }
    }

    if (showAddDialog) {
        AddHolidayDialog(
            isSaving = actionState is Result.Loading,
            onDismiss = { showAddDialog = false },
            onSave = { date, name, collective ->
                viewModel.addHoliday(date, name, collective)
                showAddDialog = false
            }
        )
    }

    deleteTarget?.let { target ->
        val isDeleting = actionState is Result.Loading
        AlertDialog(
            onDismissRequest = { if (!isDeleting) deleteTarget = null },
            title = { Text("Hapus Hari Libur") },
            text = {
                Text("Hapus \"${target.name}\" (${target.holidayDate.toFormattedDate()}) dari kalender perusahaan?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteHoliday(target.id)
                        deleteTarget = null
                    },
                    enabled = !isDeleting,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteTarget = null },
                    enabled = !isDeleting
                ) {
                    Text("Batal")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kalender Hari Libur") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadHolidays(manual = true) },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        },
        floatingActionButton = {
            if (canManageHolidays) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Hari Libur")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedYear == null,
                        onClick = { viewModel.selectYear(null) },
                        label = { Text("Semua") }
                    )
                }
                items(yearOptions) { year ->
                    FilterChip(
                        selected = selectedYear == year,
                        onClick = { viewModel.selectYear(year) },
                        label = { Text(year.toString()) }
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.loadHolidays(manual = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                when (val state = holidaysState) {
                    is Result.Loading -> LoadingIndicator()
                    is Result.Error -> ErrorView(
                        message = state.error,
                        onRetry = { viewModel.loadHolidays(manual = true) }
                    )
                    is Result.Success -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EventAvailable,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "Hari libur nasional & cuti bersama tidak memotong kuota cuti tahunan dan menonaktifkan notifikasi pengingat absensi pada hari tersebut.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }

                            if (state.data.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Belum ada data hari libur untuk periode ini.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                items(state.data, key = { it.id }) { item ->
                                    HolidayCard(
                                        item = item,
                                        canDelete = canManageHolidays,
                                        onDelete = { deleteTarget = item }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HolidayCard(
    item: HolidayItem,
    canDelete: Boolean,
    onDelete: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.holidayDate.toFormattedDate(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (item.isCollectiveLeave) Color(0xFFEDE7F6) else Color(0xFFFFEBEE)
                ) {
                    Text(
                        text = if (item.isCollectiveLeave) "Cuti Bersama" else "Libur Nasional",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isCollectiveLeave) Color(0xFF5E35B1) else Color(0xFFC62828),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            if (canDelete) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Hapus Hari Libur",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddHolidayDialog(
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    var holidayDate by remember { mutableStateOf("") }
    var holidayName by remember { mutableStateOf("") }
    var isCollectiveLeave by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = holidayDate.toUtcDateMillis() ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            holidayDate = millis.toIsoDateUtc()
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

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Tambah Hari Libur") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = if (holidayDate.isNotBlank()) holidayDate.toFormattedDate() else "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tanggal Libur") },
                        placeholder = { Text("Pilih tanggal dari kalender") },
                        trailingIcon = {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { showDatePicker = true }
                    )
                }

                OutlinedTextField(
                    value = holidayName,
                    onValueChange = { holidayName = it },
                    label = { Text("Nama Hari Libur / Cuti Bersama") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kategori Cuti Bersama", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = isCollectiveLeave,
                        onCheckedChange = { isCollectiveLeave = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(holidayDate.trim(), holidayName.trim(), isCollectiveLeave) },
                enabled = !isSaving && holidayDate.isNotBlank() && holidayName.isNotBlank()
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
