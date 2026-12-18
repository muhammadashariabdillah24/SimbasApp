package com.example.simbasapp.ui.correction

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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.simbasapp.data.Result
import com.example.simbasapp.utils.formatTimeHHmm
import com.example.simbasapp.utils.parseTimeHourMinute
import com.example.simbasapp.utils.prepareCompressedImageFile
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toIsoDateUtc
import com.example.simbasapp.utils.toUtcDateMillis
import kotlinx.coroutines.launch

private enum class CorrectionTimeTarget {
    CLOCK_IN,
    CLOCK_OUT
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddAttendanceCorrectionScreen(
    viewModel: AttendanceCorrectionViewModel,
    initialDate: String = "",
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val submitState by viewModel.submitState.collectAsState()

    val correctionTypes = listOf("CLOCK_IN", "CLOCK_OUT", "BOTH")
    var selectedType by remember { mutableStateOf("CLOCK_OUT") }
    var targetDate by remember(initialDate) { mutableStateOf(initialDate) }
    var clockInTime by remember { mutableStateOf("08:30") }
    var clockOutTime by remember { mutableStateOf("17:00") }
    var reason by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var activeTimeTarget by remember { mutableStateOf<CorrectionTimeTarget?>(null) }
    var isPreparingAttachment by remember { mutableStateOf(false) }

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

    if (showDatePicker) {
        val todayMillis = remember { System.currentTimeMillis() }
        val selectableDates = remember(todayMillis) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis <= todayMillis
                }
            }
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = targetDate.toUtcDateMillis() ?: todayMillis,
            selectableDates = selectableDates
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            targetDate = picked.toIsoDateUtc()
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
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        text = "Pilih Tanggal Absensi",
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 12.dp)
                    )
                }
            )
        }
    }

    activeTimeTarget?.let { target ->
        val initialPair = parseTimeHourMinute(
            if (target == CorrectionTimeTarget.CLOCK_IN) clockInTime else clockOutTime
        ) ?: (if (target == CorrectionTimeTarget.CLOCK_IN) 8 to 30 else 17 to 0)
        val timePickerState = rememberTimePickerState(
            initialHour = initialPair.first,
            initialMinute = initialPair.second,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { activeTimeTarget = null },
            title = {
                Text(
                    if (target == CorrectionTimeTarget.CLOCK_IN) "Pilih Jam Masuk" else "Pilih Jam Pulang"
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
                        if (target == CorrectionTimeTarget.CLOCK_IN) {
                            clockInTime = formatted
                        } else {
                            clockOutTime = formatted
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

    val needsClockIn = selectedType == "CLOCK_IN" || selectedType == "BOTH"
    val needsClockOut = selectedType == "CLOCK_OUT" || selectedType == "BOTH"
    val isLoading = submitState is Result.Loading || isPreparingAttachment

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajukan Koreksi Absen") },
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
            Text("Jenis Koreksi", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                correctionTypes.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(correctionTypeLabel(type)) }
                    )
                }
            }

            ClickablePickerField(
                label = "Tanggal Absensi",
                value = if (targetDate.isNotBlank()) targetDate.toFormattedDate() else "",
                placeholder = "Pilih tanggal dari kalender",
                icon = Icons.Default.CalendarMonth,
                onClick = { showDatePicker = true }
            )

            if (needsClockIn) {
                ClickablePickerField(
                    label = "Jam Masuk Diajukan (WIB)",
                    value = clockInTime,
                    placeholder = "08:30",
                    icon = Icons.Default.AccessTime,
                    onClick = { activeTimeTarget = CorrectionTimeTarget.CLOCK_IN }
                )
            }

            if (needsClockOut) {
                ClickablePickerField(
                    label = "Jam Pulang Diajukan (WIB)",
                    value = clockOutTime,
                    placeholder = "17:00",
                    icon = Icons.Default.AccessTime,
                    onClick = { activeTimeTarget = CorrectionTimeTarget.CLOCK_OUT }
                )
            }

            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Alasan Koreksi (mis. lupa absen pulang / kendala GPS)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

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
                            text = "Lampiran Bukti",
                            style = MaterialTheme.typography.labelLarge
                        )
                        AsyncImage(
                            model = attachmentUri,
                            contentDescription = "Lampiran Bukti Koreksi",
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
                            viewModel.submitCorrection(
                                targetDate = targetDate.trim(),
                                correctionType = selectedType,
                                requestedClockIn = if (needsClockIn) clockInTime else null,
                                requestedClockOut = if (needsClockOut) clockOutTime else null,
                                reason = reason.trim(),
                                attachmentFile = file
                            )
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                e.localizedMessage ?: "Gagal memproses foto bukti",
                                Toast.LENGTH_SHORT
                            ).show()
                        } finally {
                            isPreparingAttachment = false
                        }
                    }
                },
                enabled = !isLoading && targetDate.isNotBlank() && reason.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(if (isLoading) "Mengirim..." else "Kirim Pengajuan Koreksi")
            }
        }
    }
}

@Composable
private fun ClickablePickerField(
    label: String,
    value: String,
    placeholder: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                Icon(imageVector = icon, contentDescription = label)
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
