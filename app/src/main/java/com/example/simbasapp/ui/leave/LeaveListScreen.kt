package com.example.simbasapp.ui.leave

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.LeaveBalanceItem
import com.example.simbasapp.data.remote.response.LeaveItem
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.utils.toFormattedDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaveListScreen(
    viewModel: LeaveViewModel,
    onNavigateToAddLeave: () -> Unit,
    onNavigateToHolidayCalendar: () -> Unit = {}
) {
    val context = LocalContext.current
    val leavesState by viewModel.leavesState.collectAsState()
    val balanceState by viewModel.leaveBalanceState.collectAsState()
    val cancelState by viewModel.cancelState.collectAsState()

    var cancelTarget by remember { mutableStateOf<LeaveItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadMyLeaves()
        viewModel.loadMyLeaveBalance(null)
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
        AlertDialog(
            onDismissRequest = { if (!isCancelling) cancelTarget = null },
            title = { Text("Batalkan Pengajuan Izin") },
            text = {
                Text(
                    "Yakin ingin membatalkan pengajuan ${target.leaveType.replace("_", " ")} (${target.startDate.toFormattedDate()} - ${target.endDate.toFormattedDate()})?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelLeave(target.id)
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
                title = { Text("Pengajuan Izin & Cuti") },
                actions = {
                    IconButton(onClick = onNavigateToHolidayCalendar) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = "Kalender Hari Libur")
                    }
                    IconButton(onClick = {
                        viewModel.loadMyLeaves()
                        viewModel.loadMyLeaveBalance(null)
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNavigateToAddLeave) {
                Icon(Icons.Default.Add, contentDescription = "Ajukan Izin")
            }
        }
    ) { padding ->
        when (val state = leavesState) {
            is Result.Loading -> LoadingIndicator(modifier = Modifier.padding(padding))
            is Result.Error -> ErrorView(
                message = state.error,
                onRetry = {
                    viewModel.loadMyLeaves()
                    viewModel.loadMyLeaveBalance(null)
                },
                modifier = Modifier.padding(padding)
            )
            is Result.Success -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        LeaveQuotaCard(balanceState = balanceState)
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
                                    text = "Belum ada riwayat pengajuan izin.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(state.data, key = { it.id }) { leave ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = leave.leaveType.replace("_", " "),
                                            fontWeight = FontWeight.Bold
                                        )
                                        StatusBadge(status = leave.status)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${leave.startDate.toFormattedDate()} - ${leave.endDate.toFormattedDate()}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = leave.reason, style = MaterialTheme.typography.bodyMedium)
                                    if (!leave.rejectionNote.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Catatan Atasan: ${leave.rejectionNote}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    if (leave.status.equals("PENDING", ignoreCase = true)) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedButton(
                                            onClick = { cancelTarget = leave },
                                            enabled = cancelState !is Result.Loading,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Cancel,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Batalkan Pengajuan")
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
private fun LeaveQuotaCard(balanceState: Result<LeaveBalanceItem>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (balanceState) {
                is Result.Loading -> {
                    Text(
                        text = "Saldo Cuti Tahunan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is Result.Error -> {
                    Text(
                        text = "Saldo Cuti Tahunan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = balanceState.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                is Result.Success -> {
                    val balance = balanceState.data
                    val progress = if (balance.annualQuota > 0) {
                        (balance.remainingDays.toFloat() / balance.annualQuota.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saldo Cuti Tahunan ${balance.year}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "${balance.remainingDays} / ${balance.annualQuota} hari",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Terpakai: ${balance.usedDays} hari",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Menunggu: ${balance.pendingDays} hari • Tersedia: ${balance.availableDays} hari",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}