package com.example.simbasapp.ui.approval

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Inbox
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
import com.example.simbasapp.ui.components.EmptyStateCard
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.ProfileAvatar
import com.example.simbasapp.ui.components.RoleBadge
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.ui.correction.correctionTimeSummary
import com.example.simbasapp.ui.correction.correctionTypeLabel
import com.example.simbasapp.ui.theme.StatusErrorContainer
import com.example.simbasapp.ui.theme.StatusErrorRed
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
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = dialogTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = rejectNote,
                    onValueChange = { rejectNote = it },
                    label = { Text("Alasan penolakan") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (val target = rejectTarget) {
                            is PendingRejectTarget.Leave -> viewModel.decideLeave(target.item.id, "REJECTED", rejectNote)
                            is PendingRejectTarget.Correction -> viewModel.decideCorrection(target.item.id, "REJECTED", rejectNote)
                            is PendingRejectTarget.Overtime -> viewModel.decideOvertime(target.item.id, "REJECTED", rejectNote)
                            is PendingRejectTarget.Reimbursement -> viewModel.decideReimbursement(target.item.id, "REJECTED", rejectNote)
                            null -> Unit
                        }
                        rejectNote = ""
                        rejectTarget = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusErrorRed)
                ) {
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Pusat Approval",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (userRole.isNotBlank()) {
                                RoleBadge(role = userRole)
                            }
                        }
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
                    val count = when (category) {
                        ApprovalCategory.LEAVES -> (approvalsState as? Result.Success)?.data?.size
                        ApprovalCategory.CORRECTIONS -> (correctionApprovalsState as? Result.Success)?.data?.size
                        ApprovalCategory.OVERTIMES -> (overtimeApprovalsState as? Result.Success)?.data?.size
                        ApprovalCategory.REIMBURSEMENTS -> (reimbursementApprovalsState as? Result.Success)?.data?.size
                    }
                    val tabTitle = if (count != null && count > 0) "${category.label} ($count)" else category.label
                    Tab(
                        selected = selectedCategory == category,
                        onClick = { viewModel.selectCategory(category) },
                        text = {
                            Text(
                                text = tabTitle,
                                fontWeight = if (selectedCategory == category) FontWeight.Bold else FontWeight.Normal
                            )
                        }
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
            EmptyStateCard(
                icon = Icons.Default.Inbox,
                title = "Daftar Kosong",
                description = text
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
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(
                    name = item.employeeName,
                    avatarUrl = null,
                    size = 40.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.employeeName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${item.department} • ${item.leaveType.replace("_", " ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tanggal: ${item.startDate.toFormattedDate()} – ${item.endDate.toFormattedDate()}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Text(text = item.reason, style = MaterialTheme.typography.bodyMedium)

            if (!item.reviewedAt.isNullOrBlank()) {
                Text(
                    text = "Diproses: ${item.reviewedAt.toFormattedDateTime()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!item.rejectionNote.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Catatan Penolakan: ${item.rejectionNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusErrorRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (item.status.equals("PENDING", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusErrorRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Tolak")
                    }
                    Button(
                        onClick = onApprove,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Setujui")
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
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(
                    name = item.employeeName,
                    avatarUrl = null,
                    size = 40.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.employeeName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${item.department} • ${correctionTypeLabel(item.correctionType)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Tanggal Absen: ${item.targetDate.toFormattedDate()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = correctionTimeSummary(item.requestedClockIn, item.requestedClockOut),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(text = item.reason, style = MaterialTheme.typography.bodyMedium)

            if (!item.reviewedAt.isNullOrBlank()) {
                Text(
                    text = "Diproses: ${item.reviewedAt.toFormattedDateTime()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!item.rejectionNote.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Catatan Penolakan: ${item.rejectionNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusErrorRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (item.status.equals("PENDING", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusErrorRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Tolak")
                    }
                    Button(
                        onClick = onApprove,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Setujui")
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
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(
                    name = title,
                    avatarUrl = null,
                    size = 40.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = amountLine,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(text = description, style = MaterialTheme.typography.bodyMedium)

            if (!reviewedAt.isNullOrBlank()) {
                Text(
                    text = "Diproses: ${reviewedAt.toFormattedDateTime()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!rejectionNote.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Catatan Penolakan: $rejectionNote",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusErrorRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (status.equals("PENDING", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusErrorRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Tolak")
                    }
                    Button(
                        onClick = onApprove,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Setujui")
                    }
                }
            }
        }
    }
}