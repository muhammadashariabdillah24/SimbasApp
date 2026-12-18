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
import com.example.simbasapp.ui.claim.reimbursementCategoryLabel
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.ProfileAvatar
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.utils.formatDurationMinutes
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toFormattedDateTime
import com.example.simbasapp.utils.toRupiahFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OvertimeApprovalDetailScreen(
    overtimeId: String,
    viewModel: ApprovalViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val detailState by viewModel.overtimeDetailState.collectAsState()
    val decisionState by viewModel.decisionState.collectAsState()

    LaunchedEffect(overtimeId) {
        viewModel.loadOvertimeApprovalDetail(overtimeId)
    }

    ClaimApprovalDecisionHandler(
        decisionState = decisionState,
        context = context,
        onReset = { viewModel.resetDecisionState() },
        onDone = onNavigateBack
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detail Pengajuan Lembur") },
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
                onRetry = { viewModel.loadOvertimeApprovalDetail(overtimeId) },
                modifier = Modifier.padding(padding)
            )
            is Result.Success -> {
                val detail = state.data
                val ot = detail.overtime
                ClaimApprovalDetailBody(
                    padding = padding,
                    applicantName = ot.employeeName,
                    applicantDepartment = ot.department,
                    applicantRole = detail.applicantRole,
                    applicantEmployeeCode = detail.applicantEmployeeCode,
                    applicantEmail = detail.applicantEmail,
                    applicantAvatarUrl = detail.applicantAvatarUrl,
                    status = ot.status,
                    detailTitle = "Rincian Lembur",
                    rows = listOfNotNull(
                        "Tanggal Lembur" to ot.overtimeDate.toFormattedDate(),
                        "Jam Lembur" to "${ot.startTime} - ${ot.endTime} WIB",
                        "Durasi" to formatDurationMinutes(ot.durationMinutes),
                        "Tarif / Jam" to ot.hourlyRate.toRupiahFormat(),
                        "Estimasi Upah" to ot.estimatedPay.toRupiahFormat(),
                        "Diajukan Pada" to ot.createdAt.toFormattedDateTime(),
                        ot.reviewedAt?.takeIf { it.isNotBlank() }?.let { "Diproses Pada" to it.toFormattedDateTime() }
                    ),
                    reasonTitle = "Uraian Pekerjaan",
                    reasonText = ot.reason,
                    rejectionNote = ot.rejectionNote,
                    attachmentTitle = "Lampiran Bukti Lembur",
                    attachmentUrl = ot.attachmentUrl,
                    rejectDialogTitle = "Tolak Pengajuan Lembur",
                    isProcessing = decisionState is Result.Loading,
                    onApprove = { viewModel.decideOvertime(ot.id, "APPROVED") },
                    onReject = { note -> viewModel.decideOvertime(ot.id, "REJECTED", note) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReimbursementApprovalDetailScreen(
    reimbursementId: String,
    viewModel: ApprovalViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val detailState by viewModel.reimbursementDetailState.collectAsState()
    val decisionState by viewModel.decisionState.collectAsState()

    LaunchedEffect(reimbursementId) {
        viewModel.loadReimbursementApprovalDetail(reimbursementId)
    }

    ClaimApprovalDecisionHandler(
        decisionState = decisionState,
        context = context,
        onReset = { viewModel.resetDecisionState() },
        onDone = onNavigateBack
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detail Reimbursement") },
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
                onRetry = { viewModel.loadReimbursementApprovalDetail(reimbursementId) },
                modifier = Modifier.padding(padding)
            )
            is Result.Success -> {
                val detail = state.data
                val rb = detail.reimbursement
                ClaimApprovalDetailBody(
                    padding = padding,
                    applicantName = rb.employeeName,
                    applicantDepartment = rb.department,
                    applicantRole = detail.applicantRole,
                    applicantEmployeeCode = detail.applicantEmployeeCode,
                    applicantEmail = detail.applicantEmail,
                    applicantAvatarUrl = detail.applicantAvatarUrl,
                    status = rb.status,
                    detailTitle = "Rincian Reimbursement",
                    rows = listOfNotNull(
                        "Judul Klaim" to rb.title,
                        "Kategori" to reimbursementCategoryLabel(rb.category),
                        "Tanggal Transaksi" to rb.expenseDate.toFormattedDate(),
                        "Nominal Klaim" to rb.amount.toRupiahFormat(),
                        "Diajukan Pada" to rb.createdAt.toFormattedDateTime(),
                        rb.reviewedAt?.takeIf { it.isNotBlank() }?.let { "Diproses Pada" to it.toFormattedDateTime() }
                    ),
                    reasonTitle = "Keterangan Pengeluaran",
                    reasonText = rb.description,
                    rejectionNote = rb.rejectionNote,
                    attachmentTitle = "Foto Struk / Nota",
                    attachmentUrl = rb.receiptUrl,
                    rejectDialogTitle = "Tolak Reimbursement",
                    isProcessing = decisionState is Result.Loading,
                    onApprove = { viewModel.decideReimbursement(rb.id, "APPROVED") },
                    onReject = { note -> viewModel.decideReimbursement(rb.id, "REJECTED", note) }
                )
            }
        }
    }
}

@Composable
private fun ClaimApprovalDecisionHandler(
    decisionState: Result<String>?,
    context: android.content.Context,
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    LaunchedEffect(decisionState) {
        when (decisionState) {
            is Result.Success -> {
                Toast.makeText(context, decisionState.data, Toast.LENGTH_SHORT).show()
                onReset()
                onDone()
            }
            is Result.Error -> {
                Toast.makeText(context, decisionState.error, Toast.LENGTH_LONG).show()
                onReset()
            }
            else -> Unit
        }
    }
}

@Composable
private fun ClaimApprovalDetailBody(
    padding: PaddingValues,
    applicantName: String,
    applicantDepartment: String,
    applicantRole: String?,
    applicantEmployeeCode: String?,
    applicantEmail: String?,
    applicantAvatarUrl: String?,
    status: String,
    detailTitle: String,
    rows: List<Pair<String, String>>,
    reasonTitle: String,
    reasonText: String,
    rejectionNote: String?,
    attachmentTitle: String,
    attachmentUrl: String?,
    rejectDialogTitle: String,
    isProcessing: Boolean,
    onApprove: () -> Unit,
    onReject: (String) -> Unit
) {
    var showRejectDialog by remember { mutableStateOf(false) }
    var rejectNote by remember { mutableStateOf("") }

    if (showRejectDialog) {
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text(rejectDialogTitle) },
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
                        onReject(rejectNote)
                        rejectNote = ""
                        showRejectDialog = false
                    }
                ) { Text("Tolak") }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) { Text("Batal") }
            }
        )
    }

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
                    name = applicantName,
                    avatarUrl = applicantAvatarUrl,
                    size = 56.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = applicantName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append(applicantDepartment)
                            if (!applicantRole.isNullOrBlank()) append(" • $applicantRole")
                            if (!applicantEmployeeCode.isNullOrBlank()) append(" ($applicantEmployeeCode)")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!applicantEmail.isNullOrBlank()) {
                        Text(
                            text = applicantEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusBadge(status = status)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = detailTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()
                rows.forEach { (label, value) ->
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
                HorizontalDivider()
                Text(
                    text = reasonTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(text = reasonText, style = MaterialTheme.typography.bodyMedium)

                if (!rejectionNote.isNullOrBlank()) {
                    HorizontalDivider()
                    Text(
                        text = "Catatan Penolakan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = rejectionNote,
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
                    text = attachmentTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (!attachmentUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = attachmentUrl,
                        contentDescription = attachmentTitle,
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

        if (status.equals("PENDING", ignoreCase = true)) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { showRejectDialog = true },
                    enabled = !isProcessing,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) { Text("Reject") }
                Button(
                    onClick = onApprove,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) { Text(if (isProcessing) "Memproses..." else "Approve") }
            }
        }
    }
}
