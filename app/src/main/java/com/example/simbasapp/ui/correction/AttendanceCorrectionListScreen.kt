package com.example.simbasapp.ui.correction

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
import com.example.simbasapp.data.remote.response.AttendanceCorrectionItem
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toFormattedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceCorrectionListScreen(
    viewModel: AttendanceCorrectionViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToAddCorrection: () -> Unit
) {
    val context = LocalContext.current
    val correctionsState by viewModel.correctionsState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val cancelState by viewModel.cancelState.collectAsState()

    var cancelTarget by remember { mutableStateOf<AttendanceCorrectionItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadMyCorrections(manual = false)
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
            title = { Text("Batalkan Koreksi Absen") },
            text = {
                Text(
                    "Yakin ingin membatalkan pengajuan koreksi absen tanggal ${target.targetDate.toFormattedDate()}?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelCorrection(target.id)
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
                title = { Text("Koreksi Absensi") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadMyCorrections(manual = true) },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNavigateToAddCorrection) {
                Icon(Icons.Default.Add, contentDescription = "Ajukan Koreksi Absen")
            }
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.loadMyCorrections(manual = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (val state = correctionsState) {
                is Result.Loading -> LoadingIndicator()
                is Result.Error -> ErrorView(
                    message = state.error,
                    onRetry = { viewModel.loadMyCorrections(manual = true) }
                )
                is Result.Success -> {
                    if (state.data.isEmpty()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            item {
                                Text(
                                    text = "Belum ada riwayat pengajuan koreksi absen.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(state.data, key = { it.id }) { item ->
                                CorrectionHistoryCard(
                                    item = item,
                                    isCancelling = cancelState is Result.Loading,
                                    onCancelClick = { cancelTarget = item }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CorrectionHistoryCard(
    item: AttendanceCorrectionItem,
    isCancelling: Boolean,
    onCancelClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.targetDate.toFormattedDate(),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = correctionTypeLabel(item.correctionType),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                StatusBadge(status = item.status)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = correctionTimeSummary(item.requestedClockIn, item.requestedClockOut),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.reason,
                style = MaterialTheme.typography.bodyMedium
            )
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
                    onClick = onCancelClick,
                    enabled = !isCancelling,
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

internal fun correctionTypeLabel(type: String): String {
    return when (type.uppercase()) {
        "CLOCK_IN" -> "Koreksi Jam Masuk"
        "CLOCK_OUT" -> "Koreksi Jam Pulang"
        "BOTH" -> "Koreksi Masuk & Pulang"
        else -> type
    }
}

internal fun correctionTimeSummary(clockIn: String?, clockOut: String?): String {
    return buildString {
        if (!clockIn.isNullOrBlank()) {
            append("Masuk: $clockIn WIB")
        }
        if (!clockOut.isNullOrBlank()) {
            if (isNotEmpty()) append("  |  ")
            append("Pulang: $clockOut WIB")
        }
    }
}
