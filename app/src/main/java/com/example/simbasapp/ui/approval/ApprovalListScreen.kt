package com.example.simbasapp.ui.approval

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.AttendanceCorrectionItem
import com.example.simbasapp.data.remote.response.LeaveItem
import com.example.simbasapp.data.remote.response.OvertimeItem
import com.example.simbasapp.data.remote.response.ReimbursementItem
import com.example.simbasapp.ui.claim.reimbursementCategoryLabel
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.ui.correction.correctionTimeSummary
import com.example.simbasapp.ui.correction.correctionTypeLabel
import com.example.simbasapp.utils.formatDurationMinutes
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toFormattedDateTime
import com.example.simbasapp.utils.toRupiahFormat

private data class ApprovalFilterOption(
    val key: String,
    val label: String
)

private val APPROVAL_FILTERS = listOf(
    ApprovalFilterOption("PENDING", "Menunggu"),
    ApprovalFilterOption("APPROVED", "Disetujui"),
    ApprovalFilterOption("REJECTED", "Ditolak"),
    ApprovalFilterOption("ALL", "Semua")
)

private sealed interface PendingRejectTarget {
    data class Leave(val item: LeaveItem) : PendingRejectTarget
    data class Correction(val item: AttendanceCorrectionItem) : PendingRejectTarget
    data class Overtime(val item: OvertimeItem) : PendingRejectTarget
    data class Reimbursement(val item: ReimbursementItem) : PendingRejectTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApprovalListScreen(
    viewModel: ApprovalViewModel,
    userRole: String = "",
    onNavigateToDetail: (String) -> Unit = {},
    onNavigateToCorrectionDetail: (String) -> Unit = {},
    onNavigateToOvertimeDetail: (String) -> Unit = {},
    onNavigateToReimbursementDetail: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val selectedStatus by viewModel.selectedStatusFilter.collectAsState()
    val approvalsState by viewModel.approvalsState.collectAsState()
    val correctionApprovalsState by viewModel.correctionApprovalsState.collectAsState()
    val overtimeApprovalsState by viewModel.overtimeApprovalsState.collectAsState()
    val reimbursementApprovalsState by viewModel.reimbursementApprovalsState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val decisionState by viewModel.decisionState.collectAsState()

    var rejectTarget by remember { mutableStateOf<PendingRejectTarget?>(null) }
    var rejectNote by remember { mutableStateOf("") }

    LaunchedEffect(userRole) {
        viewModel.loadAllApprovals(manual = false)
    }

    LaunchedEffect(decisionState) {
        when (val state = decisionState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetDecisionState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetDecisionState()
            }
            else -> Unit
        }
    }

    if (rejectTarget != null) {
        val dialogTitle = when (rejectTarget) {
            is PendingRejectTarget.Leave -> "Tolak Pengajuan Izin"
            is PendingRejectTarget.Correction -> "Tolak Koreksi Absen"
            is PendingRejectTarget.Overtime -> "Tolak Pengajuan Lembur"
            is PendingRejectTarget.Reimbursement -> "Tolak Reimbursement"
            null -> ""
        }
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text(dialogTitle) },
            text = {
                OutlinedTextField(
                    value = rejectNote,
                    onValueChange = { rejectNote = it },
                    label = { Text("Alasan penolakan") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    when (val target = rejectTarget) {
                        is PendingRejectTarget.Leave -> viewModel.decideLeave(target.item.id, "REJECTED", rejectNote)
                        is PendingRejectTarget.Correction -> viewModel.decideCorrection(target.item.id, "REJECTED", rejectNote)
                        is PendingRejectTarget.Overtime -> viewModel.decideOvertime(target.item.id, "REJECTED", rejectNote)
                        is PendingRejectTarget.Reimbursement -> viewModel.decideReimbursement(target.item.id, "REJECTED", rejectNote)
                        null -> Unit
                    }
                    rejectNote = ""
                    rejectTarget = null
                }) {
                    Text("Tolak")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }

    val approvalSubtitle = when {
        userRole.equals("MANAGER", ignoreCase = true) -> "Khusus Pengajuan HRD"
        userRole.equals("HR", ignoreCase = true) -> "Pengajuan Karyawan & Manajer"
        else -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Approval")
                        if (approvalSubtitle != null) {
                            Text(
                                text = approvalSubtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadAllApprovals(manual = true) },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedCategory.ordinal,
                edgePadding = 12.dp
            ) {
                ApprovalCategory.entries.forEach { category ->
                    Tab(
                        selected = selectedCategory == category,
                        onClick = { viewModel.selectCategory(category) },
                        text = { Text(category.label) }
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(APPROVAL_FILTERS, key = { it.key }) { option ->
                    FilterChip(
                        selected = selectedStatus == option.key,
                        onClick = { viewModel.selectStatusFilter(option.key) },
                        label = { Text(option.label) }
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.loadAllApprovals(manual = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                when (selectedCategory) {
                    ApprovalCategory.LEAVES -> {
                        when (val state = approvalsState) {
                            is Result.Loading -> LoadingIndicator()
                            is Result.Error -> ErrorView(
                                message = state.error,
                                onRetry = { viewModel.loadAllApprovals(manual = true) }
                            )
                            is Result.Success -> {
                                if (state.data.isEmpty()) {
                                    EmptyApprovalList(
                                        text = when (selectedStatus) {
                                            "PENDING" -> "Tidak ada pengajuan izin yang menunggu persetujuan."
                                            "APPROVED" -> "Belum ada pengajuan izin yang disetujui."
                                            "REJECTED" -> "Belum ada pengajuan izin yang ditolak."
                                            else -> "Belum ada riwayat pengajuan izin."
                                        }
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        contentPadding = PaddingValues(vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(state.data, key = { it.id }) { item ->
                                            LeaveApprovalCard(
                                                item = item,
                                                onClick = { onNavigateToDetail(item.id) },
                                                onReject = { rejectTarget = PendingRejectTarget.Leave(item) },
                                                onApprove = { viewModel.decideLeave(item.id, "APPROVED") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ApprovalCategory.CORRECTIONS -> {
                        when (val state = correctionApprovalsState) {
                            is Result.Loading -> LoadingIndicator()
                            is Result.Error -> ErrorView(
                                message = state.error,
                                onRetry = { viewModel.loadAllApprovals(manual = true) }
                            )
                            is Result.Success -> {
                                if (state.data.isEmpty()) {
                                    EmptyApprovalList(
                                        text = when (selectedStatus) {
                                            "PENDING" -> "Tidak ada pengajuan koreksi absen yang menunggu persetujuan."
                                            "APPROVED" -> "Belum ada koreksi absen yang disetujui."
                                            "REJECTED" -> "Belum ada koreksi absen yang ditolak."
                                            else -> "Belum ada riwayat pengajuan koreksi absen."
                                        }
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        contentPadding = PaddingValues(vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(state.data, key = { it.id }) { item ->
                                            CorrectionApprovalCard(
                                                item = item,
                                                onClick = { onNavigateToCorrectionDetail(item.id) },
                                                onReject = { rejectTarget = PendingRejectTarget.Correction(item) },
                                                onApprove = { viewModel.decideCorrection(item.id, "APPROVED") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ApprovalCategory.OVERTIMES -> {
                        when (val state = overtimeApprovalsState) {
                            is Result.Loading -> LoadingIndicator()
                            is Result.Error -> ErrorView(
                                message = state.error,
                                onRetry = { viewModel.loadAllApprovals(manual = true) }
                            )
                            is Result.Success -> {
                                if (state.data.isEmpty()) {
                                    EmptyApprovalList(
                                        text = when (selectedStatus) {
                                            "PENDING" -> "Tidak ada pengajuan lembur yang menunggu persetujuan."
                                            "APPROVED" -> "Belum ada pengajuan lembur yang disetujui."
                                            "REJECTED" -> "Belum ada pengajuan lembur yang ditolak."
                                            else -> "Belum ada riwayat pengajuan lembur."
                                        }
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        contentPadding = PaddingValues(vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(state.data, key = { it.id }) { item ->
                                            OvertimeApprovalCard(
                                                item = item,
                                                onClick = { onNavigateToOvertimeDetail(item.id) },
                                                onReject = { rejectTarget = PendingRejectTarget.Overtime(item) },
                                                onApprove = { viewModel.decideOvertime(item.id, "APPROVED") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ApprovalCategory.REIMBURSEMENTS -> {
                        when (val state = reimbursementApprovalsState) {
                            is Result.Loading -> LoadingIndicator()
                            is Result.Error -> ErrorView(
                                message = state.error,
                                onRetry = { viewModel.loadAllApprovals(manual = true) }
                            )
                            is Result.Success -> {
                                if (state.data.isEmpty()) {
                                    EmptyApprovalList(
                                        text = when (selectedStatus) {
                                            "PENDING" -> "Tidak ada klaim reimbursement yang menunggu persetujuan."
                                            "APPROVED" -> "Belum ada klaim reimbursement yang disetujui."
                                            "REJECTED" -> "Belum ada klaim reimbursement yang ditolak."
                                            else -> "Belum ada riwayat klaim reimbursement."
                                        }
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        contentPadding = PaddingValues(vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(state.data, key = { it.id }) { item ->
                                            ReimbursementApprovalCard(
                                                item = item,
                                                onClick = { onNavigateToReimbursementDetail(item.id) },
                                                onReject = { rejectTarget = PendingRejectTarget.Reimbursement(item) },
                                                onApprove = { viewModel.decideReimbursement(item.id, "APPROVED") }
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
    }
}

@Composable
private fun EmptyApprovalList(text: String) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LeaveApprovalCard(
    item: LeaveItem,
    onClick: () -> Unit,
    onReject: () -> Unit,
    onApprove: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.employeeName, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${item.department} • ${item.leaveType.replace("_", " ")}",
                        style = MaterialTheme.typography.bodySmall
                    )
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
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Tanggal: ${item.startDate.toFormattedDate()} - ${item.endDate.toFormattedDate()}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(text = item.reason, style = MaterialTheme.typography.bodyMedium)

            if (!item.reviewedAt.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Diproses: ${item.reviewedAt.toFormattedDateTime()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!item.rejectionNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Catatan Penolakan: ${item.rejectionNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (item.status.equals("PENDING", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reject")
                    }
                    Button(
                        onClick = onApprove,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Approve")
                    }
                }
            }
        }
    }
}

@Composable
private fun CorrectionApprovalCard(
    item: AttendanceCorrectionItem,
    onClick: () -> Unit,
    onReject: () -> Unit,
    onApprove: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.employeeName, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${item.department} • ${correctionTypeLabel(item.correctionType)}",
                        style = MaterialTheme.typography.bodySmall
                    )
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
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Tanggal Absen: ${item.targetDate.toFormattedDate()}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = correctionTimeSummary(item.requestedClockIn, item.requestedClockOut),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = item.reason, style = MaterialTheme.typography.bodyMedium)

            if (!item.reviewedAt.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Diproses: ${item.reviewedAt.toFormattedDateTime()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!item.rejectionNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Catatan Penolakan: ${item.rejectionNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (item.status.equals("PENDING", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reject")
                    }
                    Button(
                        onClick = onApprove,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Approve")
                    }
                }
            }
        }
    }
}

@Composable
private fun OvertimeApprovalCard(
    item: OvertimeItem,
    onClick: () -> Unit,
    onReject: () -> Unit,
    onApprove: () -> Unit
) {
    ApprovalClaimCard(
        title = item.employeeName,
        subtitle = "${item.department} • Lembur",
        status = item.status,
        metaLine = "${item.overtimeDate.toFormattedDate()} • ${item.startTime} - ${item.endTime} WIB (${formatDurationMinutes(item.durationMinutes)})",
        amountLine = "Estimasi Upah: ${item.estimatedPay.toRupiahFormat()}",
        description = item.reason,
        reviewedAt = item.reviewedAt,
        rejectionNote = item.rejectionNote,
        onClick = onClick,
        onReject = onReject,
        onApprove = onApprove
    )
}

@Composable
private fun ReimbursementApprovalCard(
    item: ReimbursementItem,
    onClick: () -> Unit,
    onReject: () -> Unit,
    onApprove: () -> Unit
) {
    ApprovalClaimCard(
        title = item.employeeName,
        subtitle = "${item.department} • ${reimbursementCategoryLabel(item.category)}",
        status = item.status,
        metaLine = "${item.title} (${item.expenseDate.toFormattedDate()})",
        amountLine = "Nominal Klaim: ${item.amount.toRupiahFormat()}",
        description = item.description,
        reviewedAt = item.reviewedAt,
        rejectionNote = item.rejectionNote,
        onClick = onClick,
        onReject = onReject,
        onApprove = onApprove
    )
}

@Composable
private fun ApprovalClaimCard(
    title: String,
    subtitle: String,
    status: String,
    metaLine: String,
    amountLine: String,
    description: String,
    reviewedAt: String?,
    rejectionNote: String?,
    onClick: () -> Unit,
    onReject: () -> Unit,
    onApprove: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold)
                    Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusBadge(status = status)
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Lihat Detail",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = metaLine, style = MaterialTheme.typography.bodySmall)
            Text(
                text = amountLine,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = description, style = MaterialTheme.typography.bodyMedium)

            if (!reviewedAt.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Diproses: ${reviewedAt.toFormattedDateTime()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!rejectionNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Catatan Penolakan: $rejectionNote",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (status.equals("PENDING", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f)) {
                        Text("Reject")
                    }
                    Button(onClick = onApprove, modifier = Modifier.weight(1f)) {
                        Text("Approve")
                    }
                }
            }
        }
    }
}