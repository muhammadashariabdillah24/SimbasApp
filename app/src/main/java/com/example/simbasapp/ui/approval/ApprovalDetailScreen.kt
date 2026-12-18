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
import com.example.simbasapp.utils.calculateLeaveDays
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toFormattedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApprovalDetailScreen(
    leaveId: String,
    viewModel: ApprovalViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val detailState by viewModel.detailState.collectAsState()
    val decisionState by viewModel.decisionState.collectAsState()

    var showRejectDialog by remember { mutableStateOf(false) }
    var rejectNote by remember { mutableStateOf("") }

    LaunchedEffect(leaveId) {
        viewModel.loadApprovalDetail(leaveId)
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
            title = { Text("Tolak Pengajuan Izin") },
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
                        viewModel.decideLeave(leaveId, "REJECTED", rejectNote)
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
                title = { Text("Detail Pengajuan Izin") },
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
                onRetry = { viewModel.loadApprovalDetail(leaveId) },
                modifier = Modifier.padding(padding)
            )
            is Result.Success -> {
                val detail = state.data
                val leave = detail.leave
                val durationDays = remember(leave.startDate, leave.endDate) {
                    calculateLeaveDays(leave.startDate, leave.endDate)
                }
                val isProcessing = decisionState is Result.Loading

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Informasi Pemohon
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProfileAvatar(
                                name = leave.employeeName,
                                avatarUrl = detail.applicantAvatarUrl,
                                size = 56.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = leave.employeeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = buildString {
                                        append(leave.department)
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
                            StatusBadge(status = leave.status)
                        }
                    }

                    // Rincian Pengajuan Izin
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Rincian Pengajuan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            HorizontalDivider()
                            DetailRow("Jenis Izin", leave.leaveType.replace("_", " "))
                            DetailRow("Tanggal Mulai", leave.startDate.toFormattedDate())
                            DetailRow("Tanggal Selesai", leave.endDate.toFormattedDate())
                            if (durationDays != null) {
                                DetailRow("Durasi", "$durationDays Hari")
                            }
                            detail.applicantLeaveBalance?.let { bal ->
                                DetailRow(
                                    "Sisa Kuota Cuti (${bal.year})",
                                    "${bal.remainingDays} / ${bal.annualQuota} Hari"
                                )
                            }
                            DetailRow("Diajukan Pada", leave.createdAt.toFormattedDateTime())
                            if (!leave.reviewedAt.isNullOrBlank()) {
                                DetailRow("Diproses Pada", leave.reviewedAt.toFormattedDateTime())
                            }

                            HorizontalDivider()
                            Text(
                                text = "Alasan / Keterangan",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = leave.reason,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            if (!leave.rejectionNote.isNullOrBlank()) {
                                HorizontalDivider()
                                Text(
                                    text = "Catatan Penolakan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = leave.rejectionNote,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    // Lampiran Foto Bukti
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Lampiran Foto Bukti",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (!leave.attachmentUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = leave.attachmentUrl,
                                    contentDescription = "Lampiran Foto Bukti",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 180.dp, max = 360.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Text(
                                    text = "Tidak ada lampiran foto bukti.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (leave.status.equals("PENDING", ignoreCase = true)) {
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
                                onClick = { viewModel.decideLeave(leave.id, "APPROVED") },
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
private fun DetailRow(label: String, value: String) {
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
