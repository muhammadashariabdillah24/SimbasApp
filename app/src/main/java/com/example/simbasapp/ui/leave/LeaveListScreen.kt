package com.example.simbasapp.ui.leave

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.LeaveBalanceItem
import com.example.simbasapp.data.remote.response.LeaveItem
import com.example.simbasapp.ui.components.EmptyStateCard
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.SectionHeader
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.ui.theme.StatusErrorContainer
import com.example.simbasapp.ui.theme.StatusErrorRed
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
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "Batalkan Pengajuan Izin",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusErrorRed)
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
                title = {
                    Column {
                        Text(
                            text = "Pengajuan Izin & Cuti",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Kuota Cuti Tahunan & Riwayat Izin",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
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
            ExtendedFloatingActionButton(
                onClick = onNavigateToAddLeave,
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Ajukan Izin", fontWeight = FontWeight.Bold) }
            )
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
                    contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Kartu Hero Kuota Cuti Tahunan (Figma Screen 05)
                    item {
                        LeaveQuotaCard(balanceState = balanceState)
                    }

                    item {
                        SectionHeader(
                            title = "Riwayat Pengajuan",
                            subtitle = "Pengajuan berstatus Menunggu masih dapat dibatalkan"
                        )
                    }

                    if (state.data.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.EventNote,
                                title = "Belum Ada Riwayat Izin",
                                description = "Ketuk tombol Ajukan Izin di kanan bawah untuk membuat pengajuan cuti atau izin baru."
                            )
                        }
                    } else {
                        items(state.data, key = { it.id }) { leave ->
                            ElevatedCard(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = leave.leaveType.replace("_", " "),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        StatusBadge(status = leave.status)
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CalendarMonth,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "${leave.startDate.toFormattedDate()} – ${leave.endDate.toFormattedDate()}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    Text(
                                        text = leave.reason,
                                        style = MaterialTheme.typography.bodyMedium
                                    )

                                    if (!leave.rejectionNote.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = StatusErrorContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Catatan Atasan: ${leave.rejectionNote}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = StatusErrorRed,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }

                                    if (leave.status.equals("PENDING", ignoreCase = true)) {
                                        OutlinedButton(
                                            onClick = { cancelTarget = leave },
                                            enabled = cancelState !is Result.Loading,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = StatusErrorRed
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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (balanceState) {
                is Result.Loading -> {
                    Text(
                        text = "Saldo Cuti Tahunan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is Result.Error -> {
                    Text(
                        text = "Saldo Cuti Tahunan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = balanceState.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusErrorRed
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
                        Column {
                            Text(
                                text = "Kuota Cuti Tahunan ${balance.year}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "${balance.remainingDays}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "/ ${balance.annualQuota} hari tersisa",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Terpakai: ${balance.usedDays} hr",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Menunggu: ${balance.pendingDays} hr",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Tersedia: ${balance.availableDays} hr",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}