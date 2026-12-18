package com.example.simbasapp.ui.payslip

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.utils.formatDurationMinutes
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toRupiahFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayslipDetailScreen(
    payslipId: String,
    viewModel: PayslipViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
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
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(slip.periodLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("${slip.employeeName} (${slip.employeeId}) • ${slip.department}", style = MaterialTheme.typography.bodySmall)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            SalaryRow("Gaji Pokok", slip.baseSalary.toRupiahFormat())
                            SalaryRow("Tunjangan & Reimbursement", slip.allowances.toRupiahFormat())
                            SalaryRow("Lembur", slip.overtimePay.toRupiahFormat())
                            SalaryRow("Potongan", "- ${slip.deductions.toRupiahFormat()}")
                            SalaryRow("PPh 21", "- ${slip.taxPph21.toRupiahFormat()}")

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Gaji Bersih (Take Home Pay)", fontWeight = FontWeight.Bold)
                                Text(
                                    text = slip.netSalary.toRupiahFormat(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (payload.approvedOvertimes.isNotEmpty()) {
                        Card(modifier = Modifier.fillMaxWidth()) {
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

                    if (payload.approvedReimbursements.isNotEmpty()) {
                        Card(modifier = Modifier.fillMaxWidth()) {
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

                    if (slip.pdfUrl.isNotBlank()) {
                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(slip.pdfUrl))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Unduh Slip Gaji (PDF)")
                        }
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
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}