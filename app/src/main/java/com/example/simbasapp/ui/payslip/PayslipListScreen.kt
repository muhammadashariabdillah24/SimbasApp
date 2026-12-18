package com.example.simbasapp.ui.payslip

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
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
                title = { Text("Slip Gaji") },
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
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            item {
                                Text(
                                    text = "Belum ada data slip gaji.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(state.data, key = { it.id }) { slip ->
                                ElevatedCard(
                                    onClick = { onNavigateToDetail(slip.id) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(slip.periodLabel, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "Dibayarkan: ${slip.paymentDate.toFormattedDate()}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Text(
                                            text = slip.netSalary.toRupiahFormat(),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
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