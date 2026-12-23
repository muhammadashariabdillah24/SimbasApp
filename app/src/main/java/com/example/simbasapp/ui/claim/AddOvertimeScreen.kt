package com.example.simbasapp.ui.claim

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.simbasapp.data.Result
import com.example.simbasapp.utils.calculateOvertimeEstimatedPay
import com.example.simbasapp.utils.calculateOvertimeMinutes
import com.example.simbasapp.utils.formatDurationMinutes
import com.example.simbasapp.utils.formatTimeHHmm
import com.example.simbasapp.utils.parseTimeHourMinute
import com.example.simbasapp.utils.prepareCompressedImageFile
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toIsoDateUtc
import com.example.simbasapp.utils.toRupiahFormat
import com.example.simbasapp.utils.toUtcDateMillis
import kotlinx.coroutines.launch

private enum class OvertimeTimeTarget {
    START,
    END
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOvertimeScreen(
    viewModel: ClaimViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appSettings by viewModel.appSettings.collectAsState()
    val submitState by viewModel.submitState.collectAsState()

    var overtimeDate by remember { mutableStateOf("") }
    var startTime by remember { mutableStateOf(appSettings.workEndTime) }
    var hasUserEditedStartTime by remember { mutableStateOf(false) }
    var endTime by remember { mutableStateOf("20:00") }
    var reason by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var activeTimeTarget by remember { mutableStateOf<OvertimeTimeTarget?>(null) }
    var isPreparingAttachment by remember { mutableStateOf(false) }

    LaunchedEffect(appSettings.workEndTime) {
        if (!hasUserEditedStartTime && appSettings.workEndTime.isNotBlank()) {
            startTime = appSettings.workEndTime
        }
    }

    val durationMinutes = remember(startTime, endTime) {
        calculateOvertimeMinutes(startTime, endTime)
    }
    val estimatedPay = remember(durationMinutes, appSettings.overtimeHourlyRate) {
        durationMinutes?.let { calculateOvertimeEstimatedPay(it, appSettings.overtimeHourlyRate) }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) attachmentUri = uri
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
        val maxMillis = remember { System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000 }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = overtimeDate.toUtcDateMillis() ?: System.currentTimeMillis(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= maxMillis
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { overtimeDate = it.toIsoDateUtc() }
                        showDatePicker = false
                    },
                    enabled = datePickerState.selectedDateMillis != null
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    activeTimeTarget?.let { target ->
        val pair = parseTimeHourMinute(if (target == OvertimeTimeTarget.START) startTime else endTime)
            ?: (if (target == OvertimeTimeTarget.START) 17 to 0 else 20 to 0)
        val timePickerState = rememberTimePickerState(
            initialHour = pair.first,
            initialMinute = pair.second,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { activeTimeTarget = null },
            title = {
                Text(if (target == OvertimeTimeTarget.START) "Jam Mulai Lembur" else "Jam Selesai Lembur")
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val formatted = formatTimeHHmm(timePickerState.hour, timePickerState.minute)
                    if (target == OvertimeTimeTarget.START) {
                        startTime = formatted
                        hasUserEditedStartTime = true
                    } else {
                        endTime = formatted
                    }
                    activeTimeTarget = null
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { activeTimeTarget = null }) { Text("Batal") }
            }
        )
    }

    val isLoading = submitState is Result.Loading || isPreparingAttachment

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajukan Lembur") },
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
            ClaimPickerField(
                label = "Tanggal Lembur",
                value = if (overtimeDate.isNotBlank()) overtimeDate.toFormattedDate() else "",
                placeholder = "Pilih tanggal dari kalender",
                icon = Icons.Default.CalendarMonth,
                onClick = { showDatePicker = true }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    ClaimPickerField(
                        label = "Jam Mulai",
                        value = startTime,
                        placeholder = "17:00",
                        icon = Icons.Default.AccessTime,
                        onClick = { activeTimeTarget = OvertimeTimeTarget.START }
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    ClaimPickerField(
                        label = "Jam Selesai",
                        value = endTime,
                        placeholder = "20:00",
                        icon = Icons.Default.AccessTime,
                        onClick = { activeTimeTarget = OvertimeTimeTarget.END }
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (durationMinutes == null) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (durationMinutes != null && estimatedPay != null) {
                        Text(
                            text = "Durasi: ${formatDurationMinutes(durationMinutes)} • Estimasi: ${estimatedPay.toRupiahFormat()}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Tarif lembur: ${appSettings.overtimeHourlyRate.toRupiahFormat()} / jam",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else {
                        Text(
                            text = "Jam selesai harus lebih besar dari jam mulai (maks. 12 jam).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Uraian Pekerjaan Lembur") },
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
                    Text("Lampirkan Bukti Lembur (Opsional)")
                }
            } else {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AsyncImage(
                            model = attachmentUri,
                            contentDescription = "Lampiran Lembur",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        OutlinedButton(
                            onClick = { attachmentUri = null },
                            enabled = !isLoading,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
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
                            viewModel.submitOvertime(
                                overtimeDate = overtimeDate.trim(),
                                startTime = startTime,
                                endTime = endTime,
                                reason = reason.trim(),
                                attachmentFile = file
                            )
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                e.localizedMessage ?: "Gagal memproses lampiran",
                                Toast.LENGTH_SHORT
                            ).show()
                        } finally {
                            isPreparingAttachment = false
                        }
                    }
                },
                enabled = !isLoading &&
                    overtimeDate.isNotBlank() &&
                    durationMinutes != null &&
                    reason.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(if (isLoading) "Mengirim..." else "Kirim Pengajuan Lembur")
            }
        }
    }
}

@Composable
internal fun ClaimPickerField(
    label: String,
    value: String,
    placeholder: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = { Icon(imageVector = icon, contentDescription = label) },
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