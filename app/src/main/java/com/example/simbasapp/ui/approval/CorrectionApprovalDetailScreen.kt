package com.example.simbasapp.ui.approval

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.simbasapp.data.Result
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.ProfileAvatar
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.ui.correction.correctionTypeLabel
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toFormattedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorrectionApprovalDetailScreen(
    correctionId: String,
    viewModel: ApprovalViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val detailState by viewModel.correctionDetailState.collectAsState()
    val decisionState by viewModel.decisionState.collectAsState()

    var showRejectDialog by remember { mutableStateOf(false) }
    var rejectNote by remember { mutableStateOf("") }

    LaunchedEffect(correctionId) {
        viewModel.loadCorrectionApprovalDetail(correctionId)
    }

    LaunchedEffect(decisionState) {
        when (val state = decisionState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetDecisionState()
                onNavigateBack()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetDecisionState()
            }
            else -> Unit
        }
    }

    if (showRejectDialog) {
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Tolak Koreksi Absen") },
            text = {
                OutlinedTextField(
                    value = rejectNote,
                    onValueChange = { rejectNote = it },
                    label = { Text("Alasan penolakan") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.decideCorrection(correctionId, "REJECTED", rejectNote)
                        rejectNote = ""
                        showRejectDialog = false
                    }
                ) {
                    Text("Tolak")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detail Koreksi Absen") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        }
    ) { padding ->
        when (val state = detailState) {
            is Result.Loading -> LoadingIndicator(modifier = Modifier.padding(padding))
            is Result.Error -> ErrorView(
                message = state.error,
                onRetry = { viewModel.loadCorrectionApprovalDetail(correctionId) },
                modifier = Modifier.padding(padding)
            )
            is Result.Success -> {
                val detail = state.data
                val corr = detail.correction
                val existing = detail.existingAttendance
                val isProcessing = decisionState is Result.Loading

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProfileAvatar(
                                name = corr.employeeName,
                                avatarUrl = detail.applicantAvatarUrl,
                                size = 56.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = corr.employeeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = buildString {
                                        append(corr.department)
                                        if (!detail.applicantRole.isNullOrBlank()) {
                                            append(" • ${detail.applicantRole}")
                                        }
                                        if (!detail.applicantEmployeeCode.isNullOrBlank()) {
                                            append(" (${detail.applicantEmployeeCode})")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!detail.applicantEmail.isNullOrBlank()) {
                                    Text(
                                        text = detail.applicantEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusBadge(status = corr.status)
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Rincian Koreksi Absen",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            HorizontalDivider()
                            CorrectionDetailRow("Tanggal Absensi", corr.targetDate.toFormattedDate())
                            CorrectionDetailRow("Jenis Koreksi", correctionTypeLabel(corr.correctionType))
                            corr.requestedClockIn?.let {
                                CorrectionDetailRow("Jam Masuk Diajukan", "$it WIB")
                            }
                            corr.requestedClockOut?.let {
                                CorrectionDetailRow("Jam Pulang Diajukan", "$it WIB")
                            }
                            CorrectionDetailRow("Diajukan Pada", corr.createdAt.toFormattedDateTime())
                            if (!corr.reviewedAt.isNullOrBlank()) {
                                CorrectionDetailRow("Diproses Pada", corr.reviewedAt.toFormattedDateTime())
                            }

                            HorizontalDivider()
                            Text(
                                text = "Catatan Absensi Saat Ini",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (existing == null) {
                                    "Belum ada data absensi pada tanggal tersebut."
                                } else {
                                    "Masuk: ${existing.clockIn ?: "-"}  |  Pulang: ${existing.clockOut ?: "-"}"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )

                            HorizontalDivider()
                            Text(
                                text = "Alasan / Keterangan",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = corr.reason,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            if (!corr.rejectionNote.isNullOrBlank()) {
                                HorizontalDivider()
                                Text(
                                    text = "Catatan Penolakan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = corr.rejectionNote,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Lampiran Bukti",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (!corr.attachmentUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = corr.attachmentUrl,
                                    contentDescription = "Lampiran Bukti Koreksi",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 180.dp, max = 360.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Text(
                                    text = "Tidak ada lampiran bukti.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (corr.status.equals("PENDING", ignoreCase = true)) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showRejectDialog = true },
                                enabled = !isProcessing,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Reject")
                            }
                            Button(
                                onClick = { viewModel.decideCorrection(corr.id, "APPROVED") },
                                enabled = !isProcessing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text(if (isProcessing) "Memproses..." else "Approve")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CorrectionDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
