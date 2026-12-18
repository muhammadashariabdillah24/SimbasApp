package com.example.simbasapp.ui.leave

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.simbasapp.data.Result
import com.example.simbasapp.utils.calculateEffectiveLeaveDays
import com.example.simbasapp.utils.calculateLeaveDays
import com.example.simbasapp.utils.prepareCompressedImageFile
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toIsoDateUtc
import com.example.simbasapp.utils.toUtcDateMillis
import kotlinx.coroutines.launch

private enum class ActiveDatePickerTarget {
    START_DATE,
    END_DATE
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddLeaveScreen(
    viewModel: LeaveViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val submitState by viewModel.submitState.collectAsState()
    val balanceState by viewModel.leaveBalanceState.collectAsState()
    val holidaysState by viewModel.holidaysState.collectAsState()

    val leaveTypes = listOf("SAKIT", "CUTI_TAHUNAN", "IZIN_PRIBADI")
    var selectedType by remember { mutableStateOf(leaveTypes.first()) }
    var startDate by remember { mutableStateOf("") }
    var endDate by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }
    var activeDatePicker by remember { mutableStateOf<ActiveDatePickerTarget?>(null) }
    var isPreparingAttachment by remember { mutableStateOf(false) }

    val selectedStartYear = remember(startDate) { startDate.take(4).toIntOrNull() }
    LaunchedEffect(selectedStartYear) {
        viewModel.loadMyLeaveBalance(selectedStartYear)
    }

    val holidayDates = remember(holidaysState) {
        (holidaysState as? Result.Success)?.data?.map { it.holidayDate }?.toSet().orEmpty()
    }
    val requestedDays = remember(startDate, endDate) {
        if (startDate.isNotBlank() && endDate.isNotBlank()) calculateLeaveDays(startDate, endDate) else null
    }
    val effectiveRequestedDays = remember(startDate, endDate, holidayDates) {
        if (startDate.isNotBlank() && endDate.isNotBlank()) {
            calculateEffectiveLeaveDays(startDate, endDate, holidayDates)
        } else {
            null
        }
    }
    val excludedHolidayDays = remember(requestedDays, effectiveRequestedDays) {
        val raw = requestedDays ?: return@remember 0L
        val eff = effectiveRequestedDays ?: return@remember 0L
        (raw - eff).coerceAtLeast(0L)
    }
    val activeBalance = (balanceState as? Result.Success)?.data
    val isSingleYearAnnualQuotaExceeded = remember(selectedType, effectiveRequestedDays, activeBalance, startDate, endDate) {
        if (!selectedType.equals("CUTI_TAHUNAN", ignoreCase = true) ||
            effectiveRequestedDays == null ||
            activeBalance == null
        ) {
            false
        } else {
            val endYear = endDate.take(4).toIntOrNull()
            selectedStartYear == activeBalance.year &&
                endYear == activeBalance.year &&
                effectiveRequestedDays > activeBalance.availableDays
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            attachmentUri = uri
        }
    }

    LaunchedEffect(submitState) {
        when (val state = submitState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetSubmitState()
                onNavigateBack()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetSubmitState()
            }
            else -> Unit
        }
    }

    activeDatePicker?.let { target ->
        val startMillis = remember(startDate) { startDate.toUtcDateMillis() }
        val initialMillis = remember(target, startDate, endDate) {
            when (target) {
                ActiveDatePickerTarget.START_DATE -> startDate.toUtcDateMillis()
                ActiveDatePickerTarget.END_DATE -> endDate.toUtcDateMillis() ?: startDate.toUtcDateMillis()
            }
        }
        val selectableDates = remember(target, startMillis) {
            if (target == ActiveDatePickerTarget.END_DATE && startMillis != null) {
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                        return utcTimeMillis >= startMillis
                    }
                }
            } else {
                DatePickerDefaults.AllDates
            }
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = selectableDates
        )

        DatePickerDialog(
            onDismissRequest = { activeDatePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedMillis = datePickerState.selectedDateMillis
                        if (pickedMillis != null) {
                            val pickedIso = pickedMillis.toIsoDateUtc()
                            when (target) {
                                ActiveDatePickerTarget.START_DATE -> {
                                    startDate = pickedIso
                                    val currentEndMillis = endDate.toUtcDateMillis()
                                    if (currentEndMillis == null || currentEndMillis < pickedMillis) {
                                        endDate = pickedIso
                                    }
                                }
                                ActiveDatePickerTarget.END_DATE -> {
                                    endDate = pickedIso
                                }
                            }
                        }
                        activeDatePicker = null
                    },
                    enabled = datePickerState.selectedDateMillis != null
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDatePicker = null }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        text = if (target == ActiveDatePickerTarget.START_DATE) {
                            "Pilih Tanggal Mulai"
                        } else {
                            "Pilih Tanggal Selesai"
                        },
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 12.dp)
                    )
                }
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Form Pengajuan Izin") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Jenis Izin", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                leaveTypes.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type.replace("_", " ")) }
                    )
                }
            }

            if (selectedType == "CUTI_TAHUNAN" && activeBalance != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSingleYearAnnualQuotaExceeded) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Kuota Cuti Tahunan ${activeBalance.year}: tersedia ${activeBalance.availableDays} dari ${activeBalance.annualQuota} hari",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSingleYearAnnualQuotaExceeded) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                        if (effectiveRequestedDays != null && requestedDays != null) {
                            val detailText = when {
                                isSingleYearAnnualQuotaExceeded ->
                                    "Pengajuan $effectiveRequestedDays hari kerja melebihi sisa kuota tersedia."
                                excludedHolidayDays > 0 ->
                                    "Durasi $requestedDays hari kalender • Potong kuota $effectiveRequestedDays hari ($excludedHolidayDays hari libur dikecualikan)"
                                else ->
                                    "Durasi pengajuan: $effectiveRequestedDays hari"
                            }
                            Text(
                                text = detailText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSingleYearAnnualQuotaExceeded) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        }
                    }
                }
            }

            CalendarDateField(
                label = "Tanggal Mulai",
                displayValue = if (startDate.isNotBlank()) startDate.toFormattedDate() else "",
                placeholder = "Pilih tanggal dari kalender",
                onClick = { activeDatePicker = ActiveDatePickerTarget.START_DATE }
            )

            CalendarDateField(
                label = "Tanggal Selesai",
                displayValue = if (endDate.isNotBlank()) endDate.toFormattedDate() else "",
                placeholder = "Pilih tanggal dari kalender",
                onClick = { activeDatePicker = ActiveDatePickerTarget.END_DATE }
            )

            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Alasan / Keterangan") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            val isLoading = submitState is Result.Loading || isPreparingAttachment
            if (attachmentUri == null) {
                OutlinedButton(
                    onClick = { galleryLauncher.launch("image/*") },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Lampirkan Foto Bukti (Opsional)")
                }
            } else {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Lampiran Foto Bukti",
                            style = MaterialTheme.typography.labelLarge
                        )
                        AsyncImage(
                            model = attachmentUri,
                            contentDescription = "Lampiran Foto Bukti",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        OutlinedButton(
                            onClick = { attachmentUri = null },
                            enabled = !isLoading,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hapus")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    scope.launch {
                        isPreparingAttachment = true
                        try {
                            val file = attachmentUri?.let { prepareCompressedImageFile(context, it) }
                            viewModel.submitLeave(selectedType, startDate.trim(), endDate.trim(), reason.trim(), file)
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                e.localizedMessage ?: "Gagal memproses foto lampiran",
                                Toast.LENGTH_SHORT
                            ).show()
                        } finally {
                            isPreparingAttachment = false
                        }
                    }
                },
                enabled = !isLoading &&
                    startDate.isNotBlank() &&
                    endDate.isNotBlank() &&
                    reason.isNotBlank() &&
                    !isSingleYearAnnualQuotaExceeded,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(if (isLoading) "Mengirim..." else "Kirim Pengajuan")
            }
        }
    }
}

@Composable
private fun CalendarDateField(
    label: String,
    displayValue: String,
    placeholder: String,
    onClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = displayValue,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = "Buka Kalender"
                )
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
