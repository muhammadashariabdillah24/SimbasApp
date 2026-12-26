package com.example.simbasapp.ui.payslip

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.theme.StatusErrorRed
import com.example.simbasapp.ui.theme.StatusSuccessGreen
import com.example.simbasapp.utils.formatDurationMinutes
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toRupiahFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayslipDetailScreen(
    payslipId: String,
    viewModel: PayslipViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToPdfPreview: (String) -> Unit = {}
) {
    val detailState by viewModel.detailState.collectAsState()

    LaunchedEffect(payslipId) {
        viewModel.loadPayslipDetail(payslipId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rincian Slip Gaji") },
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
                onRetry = { viewModel.loadPayslipDetail(payslipId) },
                modifier = Modifier.padding(padding)
            )
            is Result.Success -> {
                val payload = state.data
                val slip = payload.detail
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Kartu Hero Take Home Pay (Figma Screen 14)
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f)
                            ) {
                                Text(
                                    text = "Periode ${slip.periodLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Take Home Pay (Gaji Bersih)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = slip.netSalary.toRupiahFormat(),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${slip.employeeName} (${slip.employeeId}) • ${slip.department}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "Tanggal Pembayaran: ${slip.paymentDate.toFormattedDate()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            )
                        }
                    }

                    // 2. Kartu Komponen Pendapatan
                    ElevatedCard(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Pendapatan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = StatusSuccessGreen
                            )
                            HorizontalDivider()
                            SalaryRow("Gaji Pokok", slip.baseSalary.toRupiahFormat())
                            SalaryRow("Tunjangan & Reimbursement", slip.allowances.toRupiahFormat())
                            SalaryRow("Lembur", slip.overtimePay.toRupiahFormat())
                        }
                    }

                    // 3. Kartu Komponen Potongan
                    ElevatedCard(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Potongan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = StatusErrorRed
                            )
                            HorizontalDivider()
                            SalaryRow("Potongan Lainnya", "- ${slip.deductions.toRupiahFormat()}")
                            SalaryRow("PPh 21", "- ${slip.taxPph21.toRupiahFormat()}")
                        }
                    }

                    // 4. Rincian Lembur Disetujui
                    if (payload.approvedOvertimes.isNotEmpty()) {
                        ElevatedCard(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Rincian Lembur Disetujui",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                HorizontalDivider()
                                payload.approvedOvertimes.forEach { ot ->
                                    SalaryRow(
                                        label = "${ot.overtimeDate.toFormattedDate()} (${formatDurationMinutes(ot.durationMinutes)})",
                                        amount = ot.estimatedPay.toRupiahFormat()
                                    )
                                }
                            }
                        }
                    }

                    // 5. Rincian Reimbursement Disetujui
                    if (payload.approvedReimbursements.isNotEmpty()) {
                        ElevatedCard(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Rincian Reimbursement Disetujui",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                HorizontalDivider()
                                payload.approvedReimbursements.forEach { rb ->
                                    SalaryRow(
                                        label = "${rb.title} (${rb.expenseDate.toFormattedDate()})",
                                        amount = rb.amount.toRupiahFormat()
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onNavigateToPdfPreview(slip.id) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Preview & Bagikan Slip Gaji (PDF)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SalaryRow(label: String, amount: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = amount,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}