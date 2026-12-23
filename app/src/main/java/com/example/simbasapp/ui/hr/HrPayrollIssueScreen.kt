package com.example.simbasapp.ui.hr

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.ProfileDto
import com.example.simbasapp.utils.getRecentMonthOptions
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toIsoDateUtc
import com.example.simbasapp.utils.toRupiahFormat
import com.example.simbasapp.utils.toUtcDateMillis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HrPayrollIssueScreen(
    viewModel: HrManagementViewModel,
    initialEmployeeId: String = "",
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val employeesState by viewModel.employeesState.collectAsState()
    val payrollPreviewState by viewModel.payrollPreviewState.collectAsState()
    val issuedPayslipsState by viewModel.issuedPayslipsState.collectAsState()
    val actionState by viewModel.actionState.collectAsState()

    val monthOptions = remember { getRecentMonthOptions(count = 6) }
    var selectedMonth by remember { mutableStateOf(monthOptions.first()) }
    var selectedEmployee by remember { mutableStateOf<ProfileDto?>(null) }
    var employeeMenuExpanded by remember { mutableStateOf(false) }

    var paymentDate by remember { mutableStateOf(System.currentTimeMillis().toIsoDateUtc()) }
    var showPaymentDatePicker by remember { mutableStateOf(false) }

    var baseSalaryText by remember { mutableStateOf("0") }
    var allowancesText by remember { mutableStateOf("0") }
    var overtimePayText by remember { mutableStateOf("0") }
    var deductionsText by remember { mutableStateOf("0") }
    var taxPph21Text by remember { mutableStateOf("0") }

    LaunchedEffect(Unit) {
        viewModel.loadEmployees(manual = false)
        viewModel.loadIssuedPayslips()
    }

    LaunchedEffect(employeesState, initialEmployeeId) {
        val list = (employeesState as? Result.Success)?.data ?: return@LaunchedEffect
        if (selectedEmployee == null && list.isNotEmpty()) {
            selectedEmployee = list.firstOrNull { it.id == initialEmployeeId } ?: list.first()
        }
    }

    LaunchedEffect(selectedEmployee?.id, selectedMonth.key) {
        val emp = selectedEmployee ?: return@LaunchedEffect
        viewModel.loadPayrollPreview(emp.id, selectedMonth.key)
    }

    LaunchedEffect(payrollPreviewState) {
        val preview = (payrollPreviewState as? Result.Success)?.data ?: return@LaunchedEffect
        baseSalaryText = preview.baseSalary.toString()
        allowancesText = (preview.defaultAllowances + preview.approvedReimbursementTotal).toString()
        overtimePayText = preview.approvedOvertimePay.toString()
    }

    LaunchedEffect(actionState) {
        when (val state = actionState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetActionState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetActionState()
            }
            else -> Unit
        }
    }

    if (showPaymentDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = paymentDate.toUtcDateMillis() ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showPaymentDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { paymentDate = it.toIsoDateUtc() }
                        showPaymentDatePicker = false
                    },
                    enabled = pickerState.selectedDateMillis != null
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showPaymentDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    val baseSalary = baseSalaryText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val allowances = allowancesText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val overtimePay = overtimePayText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val deductions = deductionsText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val taxPph21 = taxPph21Text.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val netSalary = ((baseSalary + allowances + overtimePay) - (deductions + taxPph21)).coerceAtLeast(0L)

    val isSubmitting = actionState is Result.Loading
    val employees = (employeesState as? Result.Success)?.data.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Penerbitan Slip Gaji (HR)") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Pilih Karyawan", style = MaterialTheme.typography.labelLarge)
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = selectedEmployee?.let { "${it.name} (${it.department})" } ?: "Memuat daftar karyawan...",
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(enabled = employees.isNotEmpty()) { employeeMenuExpanded = true }
                )
                DropdownMenu(
                    expanded = employeeMenuExpanded,
                    onDismissRequest = { employeeMenuExpanded = false }
                ) {
                    employees.forEach { emp ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(emp.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${emp.employeeCode ?: "-"} • ${emp.department} (${emp.role})",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            },
                            onClick = {
                                selectedEmployee = emp
                                employeeMenuExpanded = false
                            }
                        )
                    }
                }
            }

            Text("Periode Penggajian", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(monthOptions, key = { it.key }) { option ->
                    FilterChip(
                        selected = selectedMonth.key == option.key,
                        onClick = { selectedMonth = option },
                        label = { Text(option.label) }
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = paymentDate.toFormattedDate(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Tanggal Pembayaran Gaji") },
                    trailingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable { showPaymentDatePicker = true }
                )
            }

            when (val previewState = payrollPreviewState) {
                is Result.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                is Result.Success -> {
                    val preview = previewState.data
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Sinkronisasi Otomatis Periode ${selectedMonth.label}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "• Lembur Disetujui (${preview.approvedOvertimeCount}x): ${preview.approvedOvertimePay.toRupiahFormat()}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "• Reimbursement Disetujui (${preview.approvedReimbursementCount}x): ${preview.approvedReimbursementTotal.toRupiahFormat()}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                else -> Unit
            }

            PayrollAmountField("Gaji Pokok (Rp)", baseSalaryText) { baseSalaryText = it }
            PayrollAmountField("Tunjangan & Reimbursement (Rp)", allowancesText) { allowancesText = it }
            PayrollAmountField("Upah Lembur (Rp)", overtimePayText) { overtimePayText = it }
            PayrollAmountField("Potongan Lainnya (Rp)", deductionsText) { deductionsText = it }
            PayrollAmountField("Pajak PPh 21 (Rp)", taxPph21Text) { taxPph21Text = it }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Total Gaji Bersih", fontWeight = FontWeight.Bold)
                    Text(
                        text = netSalary.toRupiahFormat(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Button(
                onClick = {
                    val emp = selectedEmployee ?: return@Button
                    viewModel.issuePayslip(
                        targetUserId = emp.id,
                        periodLabel = selectedMonth.label,
                        paymentDate = paymentDate,
                        baseSalary = baseSalary,
                        allowances = allowances,
                        overtimePay = overtimePay,
                        deductions = deductions,
                        taxPph21 = taxPph21
                    )
                },
                enabled = !isSubmitting && selectedEmployee != null && paymentDate.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Default.Send, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isSubmitting) "Menerbitkan..." else "Terbitkan Slip Gaji")
            }

            val issuedList = (issuedPayslipsState as? Result.Success)?.data.orEmpty()
            if (issuedList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Riwayat Penerbitan Slip Gaji Terbaru",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                issuedList.take(10).forEach { slip ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(slip.employeeName, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${slip.periodLabel} • ${slip.department}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun PayrollAmountField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    val parsed = value.filter { it.isDigit() }.toLongOrNull() ?: 0L
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onValueChange(input.filter { it.isDigit() }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        supportingText = { Text(parsed.toRupiahFormat()) },
        modifier = Modifier.fillMaxWidth()
    )
}