package com.example.simbasapp.ui.payslip

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.ui.components.EmptyStateCard
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.SectionHeader
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.ui.theme.StatusSuccessGreen
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toRupiahFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayslipListScreen(
    viewModel: PayslipViewModel,
    onNavigateToDetail: (String) -> Unit
) {
    val payslipsState by viewModel.payslipsState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadPayslips(manual = false)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Slip Gaji",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Riwayat Payroll & Take Home Pay",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadPayslips(manual = true) },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.loadPayslips(manual = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (val state = payslipsState) {
                is Result.Loading -> LoadingIndicator()
                is Result.Error -> ErrorView(
                    message = state.error,
                    onRetry = { viewModel.loadPayslips(manual = true) }
                )
                is Result.Success -> {
                    if (state.data.isEmpty()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.ReceiptLong,
                                    title = "Belum Ada Slip Gaji",
                                    description = "Slip gaji bulanan yang diterbitkan oleh HR akan tampil otomatis di halaman ini."
                                )
                            }
                        }
                    } else {
                        val latestSlip = state.data.first()
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Kartu Ringkasan Slip Gaji Terbaru (Figma Screen 13)
                            item {
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Take Home Pay Terbaru",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                            )
                                            StatusBadge(status = "PAID")
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = latestSlip.netSalary.toRupiahFormat(),
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Periode ${latestSlip.periodLabel} • Dibayarkan ${latestSlip.paymentDate.toFormattedDate()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }

                            item {
                                SectionHeader(
                                    title = "Daftar Periode Gaji",
                                    subtitle = "Ketuk kartu untuk melihat rincian & unduh PDF A4"
                                )
                            }

                            items(state.data, key = { it.id }) { slip ->
                                ElevatedCard(
                                    onClick = { onNavigateToDetail(slip.id) },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Payments,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = slip.periodLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Dibayarkan: ${slip.paymentDate.toFormattedDate()}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = slip.netSalary.toRupiahFormat(),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = StatusSuccessGreen
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Lihat Rincian Slip Gaji",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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