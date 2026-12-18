package com.example.simbasapp.ui.claim

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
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
import com.example.simbasapp.data.remote.response.OvertimeItem
import com.example.simbasapp.data.remote.response.ReimbursementItem
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.utils.formatDurationMinutes
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toFormattedDateTime
import com.example.simbasapp.utils.toRupiahFormat

private sealed interface CancelClaimTarget {
    data class Overtime(val item: OvertimeItem) : CancelClaimTarget
    data class Reimbursement(val item: ReimbursementItem) : CancelClaimTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClaimListScreen(
    viewModel: ClaimViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToAddOvertime: () -> Unit,
    onNavigateToAddReimbursement: () -> Unit
) {
    val context = LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsState()
    val overtimesState by viewModel.overtimesState.collectAsState()
    val reimbursementsState by viewModel.reimbursementsState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val cancelState by viewModel.cancelState.collectAsState()

    var cancelTarget by remember { mutableStateOf<CancelClaimTarget?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadAll(manual = false)
    }

    LaunchedEffect(cancelState) {
        when (val state = cancelState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetCancelState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetCancelState()
            }
            else -> Unit
        }
    }

    cancelTarget?.let { target ->
        val isCancelling = cancelState is Result.Loading
        val message = when (target) {
            is CancelClaimTarget.Overtime ->
                "Batalkan pengajuan lembur tanggal ${target.item.overtimeDate.toFormattedDate()}?"
            is CancelClaimTarget.Reimbursement ->
                "Batalkan klaim \"${target.item.title}\" (${target.item.amount.toRupiahFormat()})?"
        }
        AlertDialog(
            onDismissRequest = { if (!isCancelling) cancelTarget = null },
            title = { Text("Batalkan Pengajuan") },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = {
                        when (target) {
                            is CancelClaimTarget.Overtime -> viewModel.cancelOvertime(target.item.id)
                            is CancelClaimTarget.Reimbursement -> viewModel.cancelReimbursement(target.item.id)
                        }
                        cancelTarget = null
                    },
                    enabled = !isCancelling,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Ya, Batalkan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { cancelTarget = null },
                    enabled = !isCancelling
                ) {
                    Text("Tutup")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lembur & Reimbursement") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadAll(manual = true) },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == ClaimTab.OVERTIME) {
                        onNavigateToAddOvertime()
                    } else {
                        onNavigateToAddReimbursement()
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = if (selectedTab == ClaimTab.OVERTIME) {
                        "Ajukan Lembur"
                    } else {
                        "Ajukan Reimbursement"
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
                Tab(
                    selected = selectedTab == ClaimTab.OVERTIME,
                    onClick = { viewModel.selectTab(ClaimTab.OVERTIME) },
                    text = { Text("Lembur") }
                )
                Tab(
                    selected = selectedTab == ClaimTab.REIMBURSEMENT,
                    onClick = { viewModel.selectTab(ClaimTab.REIMBURSEMENT) },
                    text = { Text("Reimbursement") }
                )
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.loadAll(manual = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                when (selectedTab) {
                    ClaimTab.OVERTIME -> {
                        when (val state = overtimesState) {
                            is Result.Loading -> LoadingIndicator()
                            is Result.Error -> ErrorView(
                                message = state.error,
                                onRetry = { viewModel.loadAll(manual = true) }
                            )
                            is Result.Success -> {
                                val approvedTotal = remember(state.data) {
                                    state.data.filter { it.status.equals("APPROVED", true) }
                                        .sumOf { it.estimatedPay }
                                }
                                val pendingCount = remember(state.data) {
                                    state.data.count { it.status.equals("PENDING", true) }
                                }
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    item {
                                        ClaimSummaryCard(
                                            title = "Total Lembur Disetujui",
                                            amountText = approvedTotal.toRupiahFormat(),
                                            subtitle = "$pendingCount pengajuan menunggu • Otomatis masuk ke komponen Lembur slip gaji"
                                        )
                                    }
                                    if (state.data.isEmpty()) {
                                        item {
                                            EmptyClaimMessage("Belum ada pengajuan lembur.")
                                        }
                                    } else {
                                        items(state.data, key = { it.id }) { item ->
                                            OvertimeHistoryCard(
                                                item = item,
                                                isCancelling = cancelState is Result.Loading,
                                                onCancel = { cancelTarget = CancelClaimTarget.Overtime(item) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ClaimTab.REIMBURSEMENT -> {
                        when (val state = reimbursementsState) {
                            is Result.Loading -> LoadingIndicator()
                            is Result.Error -> ErrorView(
                                message = state.error,
                                onRetry = { viewModel.loadAll(manual = true) }
                            )
                            is Result.Success -> {
                                val approvedTotal = remember(state.data) {
                                    state.data.filter { it.status.equals("APPROVED", true) }
                                        .sumOf { it.amount }
                                }
                                val pendingCount = remember(state.data) {
                                    state.data.count { it.status.equals("PENDING", true) }
                                }
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    item {
                                        ClaimSummaryCard(
                                            title = "Total Reimbursement Disetujui",
                                            amountText = approvedTotal.toRupiahFormat(),
                                            subtitle = "$pendingCount klaim menunggu • Otomatis masuk ke Tunjangan slip gaji"
                                        )
                                    }
                                    if (state.data.isEmpty()) {
                                        item {
                                            EmptyClaimMessage("Belum ada pengajuan reimbursement.")
                                        }
                                    } else {
                                        items(state.data, key = { it.id }) { item ->
                                            ReimbursementHistoryCard(
                                                item = item,
                                                isCancelling = cancelState is Result.Loading,
                                                onCancel = { cancelTarget = CancelClaimTarget.Reimbursement(item) }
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
private fun ClaimSummaryCard(
    title: String,
    amountText: String,
    subtitle: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun EmptyClaimMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OvertimeHistoryCard(
    item: OvertimeItem,
    isCancelling: Boolean,
    onCancel: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.overtimeDate.toFormattedDate(), fontWeight = FontWeight.Bold)
                    Text(
                        text = "${item.startTime} - ${item.endTime} WIB (${formatDurationMinutes(item.durationMinutes)})",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                StatusBadge(status = item.status)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Estimasi Upah Lembur: ${item.estimatedPay.toRupiahFormat()}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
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
                    text = "Catatan Atasan: ${item.rejectionNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (item.status.equals("PENDING", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isCancelling,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Batalkan Pengajuan")
                }
            }
        }
    }
}

@Composable
private fun ReimbursementHistoryCard(
    item: ReimbursementItem,
    isCancelling: Boolean,
    onCancel: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${reimbursementCategoryLabel(item.category)} • ${item.expenseDate.toFormattedDate()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(status = item.status)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.amount.toRupiahFormat(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = item.description, style = MaterialTheme.typography.bodyMedium)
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
                    text = "Catatan Atasan: ${item.rejectionNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (item.status.equals("PENDING", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isCancelling,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Batalkan Pengajuan")
                }
            }
        }
    }
}

internal fun reimbursementCategoryLabel(category: String): String {
    return when (category.uppercase()) {
        "TRANSPORT" -> "Transportasi"
        "KONSUMSI" -> "Konsumsi"
        "KESEHATAN" -> "Kesehatan"
        "PERALATAN_KERJA" -> "Peralatan Kerja"
        else -> "Lainnya"
    }
}
