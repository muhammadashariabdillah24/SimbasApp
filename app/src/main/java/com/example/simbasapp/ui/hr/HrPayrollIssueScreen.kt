package com.example.simbasapp.ui.hr

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.ProfileDto
import com.example.simbasapp.ui.components.RoleBadge
import com.example.simbasapp.ui.components.SectionHeader
import com.example.simbasapp.ui.components.StatusBadge
import com.example.simbasapp.ui.theme.HrAdminPurpleAccent
import com.example.simbasapp.ui.theme.HrAdminPurpleContainer
import com.example.simbasapp.ui.theme.StatusSuccessGreen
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
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Penerbitan Slip Gaji",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            RoleBadge(role = "HR")
                        }
                        Text(
                            text = "Kalkulasi Payroll, Lembur & Reimbursement",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Kartu Pemilihan Karyawan, Periode & Tanggal Bayar (Figma Screen 17)
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Target Karyawan & Periode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedEmployee?.let { "${it.name} (${it.department})" } ?: "Memuat daftar karyawan...",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Karyawan Penerima") },
                            shape = RoundedCornerShape(12.dp),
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

                    Text(
                        text = "Periode Penggajian",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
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
                            shape = RoundedCornerShape(12.dp),
                            trailingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { showPaymentDatePicker = true }
                        )
                    }
                }
            }

            // 2. Kartu Sinkronisasi Otomatis Server (Aksen Ungu HR Admin)
            when (val previewState = payrollPreviewState) {
                is Result.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                is Result.Success -> {
                    val preview = previewState.data
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = HrAdminPurpleContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = HrAdminPurpleAccent.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(16.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = HrAdminPurpleAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Sinkronisasi Otomatis • ${selectedMonth.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = HrAdminPurpleAccent
                                )
                            }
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

            // 3. Kartu Komponen Rincian Pendapatan & Potongan
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Rincian Komponen Slip Gaji",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    PayrollAmountField("Gaji Pokok (Rp)", baseSalaryText) { baseSalaryText = it }
                    PayrollAmountField("Tunjangan & Reimbursement (Rp)", allowancesText) { allowancesText = it }
                    PayrollAmountField("Upah Lembur (Rp)", overtimePayText) { overtimePayText = it }
                    HorizontalDivider()
                    PayrollAmountField("Potongan Lainnya (Rp)", deductionsText) { deductionsText = it }
                    PayrollAmountField("Pajak PPh 21 (Rp)", taxPph21Text) { taxPph21Text = it }
                }
            }

            // 4. Kartu Hero Total Gaji Bersih (Take Home Pay)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Total Gaji Bersih",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Take Home Pay",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                    }
                    Text(
                        text = netSalary.toRupiahFormat(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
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
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Default.Send, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSubmitting) "Menerbitkan..." else "Terbitkan Slip Gaji",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            // 5. Riwayat Penerbitan Slip Gaji Terbaru
            val issuedList = (issuedPayslipsState as? Result.Success)?.data.orEmpty()
            if (issuedList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader(
                    title = "Riwayat Penerbitan Terbaru",
                    subtitle = "10 slip gaji terakhir yang diterbitkan HR"
                )
                issuedList.take(10).forEach { slip ->
                    ElevatedCard(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = slip.employeeName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${slip.periodLabel} • ${slip.department}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusBadge(status = "PAID")
                            }
                            Text(
                                text = slip.netSalary.toRupiahFormat(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = StatusSuccessGreen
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
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        supportingText = { Text(parsed.toRupiahFormat()) },
        modifier = Modifier.fillMaxWidth()
    )
}