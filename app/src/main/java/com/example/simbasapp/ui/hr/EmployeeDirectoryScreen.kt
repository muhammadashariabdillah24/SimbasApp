package com.example.simbasapp.ui.hr

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.remote.response.ProfileDto
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.components.ProfileAvatar
import com.example.simbasapp.utils.toRupiahFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeDirectoryScreen(
    viewModel: HrManagementViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToIssuePayslip: (String) -> Unit
) {
    val context = LocalContext.current
    val employeesState by viewModel.employeesState.collectAsState()
    val actionState by viewModel.actionState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf("ALL") }
    var editingEmployee by remember { mutableStateOf<ProfileDto?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadEmployees(manual = false)
    }

    LaunchedEffect(actionState) {
        when (val state = actionState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                editingEmployee = null
                viewModel.resetActionState()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetActionState()
            }
            else -> Unit
        }
    }

    editingEmployee?.let { employee ->
        EditEmployeeDialog(
            employee = employee,
            isSaving = actionState is Result.Loading,
            onDismiss = { editingEmployee = null },
            onSave = { code, name, dept, role, baseSalary, defaultAllowances ->
                viewModel.updateEmployeeProfile(
                    targetUserId = employee.id,
                    employeeCode = code,
                    name = name,
                    department = dept,
                    role = role,
                    baseSalary = baseSalary,
                    defaultAllowances = defaultAllowances
                )
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Direktori Karyawan (HR)") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadEmployees(manual = true) },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat Ulang")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari nama, NIK, departemen, atau email...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus Pencarian")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "Semua", "EMPLOYEE" to "Employee", "MANAGER" to "Manager", "HR" to "HR")
                    .forEach { (code, label) ->
                        FilterChip(
                            selected = selectedRole == code,
                            onClick = { selectedRole = code },
                            label = { Text(label) }
                        )
                    }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.loadEmployees(manual = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                when (val state = employeesState) {
                    is Result.Loading -> LoadingIndicator()
                    is Result.Error -> ErrorView(
                        message = state.error,
                        onRetry = { viewModel.loadEmployees(manual = true) }
                    )
                    is Result.Success -> {
                        val filtered = remember(state.data, searchQuery, selectedRole) {
                            val q = searchQuery.trim().lowercase()
                            state.data.filter { emp ->
                                val matchesRole = selectedRole == "ALL" || emp.role.equals(selectedRole, ignoreCase = true)
                                val matchesQuery = q.isEmpty() ||
                                    emp.name.lowercase().contains(q) ||
                                    emp.email.lowercase().contains(q) ||
                                    emp.department.lowercase().contains(q) ||
                                    (emp.employeeCode?.lowercase()?.contains(q) == true)
                                matchesRole && matchesQuery
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Text(
                                    text = "Menampilkan ${filtered.size} dari ${state.data.size} karyawan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(filtered, key = { it.id }) { emp ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            ProfileAvatar(
                                                name = emp.name,
                                                avatarUrl = emp.avatarUrl,
                                                size = 48.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(emp.name, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = "${emp.employeeCode?.takeIf { it.isNotBlank() } ?: "NIK belum diatur"} • ${emp.department}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = emp.email,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            AssistChip(
                                                onClick = {},
                                                label = { Text(emp.role) }
                                            )
                                        }

                                        HorizontalDivider()

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Gaji Pokok: ${emp.baseSalary.toRupiahFormat()}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "Tunjangan: ${emp.defaultAllowances.toRupiahFormat()}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { editingEmployee = emp },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Edit Data & Gaji")
                                            }
                                            FilledTonalButton(
                                                onClick = { onNavigateToIssuePayslip(emp.id) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Terbitkan Slip")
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditEmployeeDialog(
    employee: ProfileDto,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String, Long, Long) -> Unit
) {
    var employeeCode by remember(employee) { mutableStateOf(employee.employeeCode.orEmpty()) }
    var name by remember(employee) { mutableStateOf(employee.name) }
    var department by remember(employee) { mutableStateOf(employee.department) }
    var role by remember(employee) { mutableStateOf(employee.role.uppercase()) }
    var baseSalaryText by remember(employee) { mutableStateOf(employee.baseSalary.toString()) }
    var allowanceText by remember(employee) { mutableStateOf(employee.defaultAllowances.toString()) }

    val parsedBase = baseSalaryText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val parsedAllowance = allowanceText.filter { it.isDigit() }.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Edit Profil & Kompensasi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = employeeCode,
                    onValueChange = { employeeCode = it },
                    label = { Text("NIK / Kode Karyawan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = department,
                    onValueChange = { department = it },
                    label = { Text("Departemen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Hak Akses (Role)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("EMPLOYEE", "MANAGER", "HR").forEach { itemRole ->
                        FilterChip(
                            selected = role == itemRole,
                            onClick = { role = itemRole },
                            label = { Text(itemRole) }
                        )
                    }
                }
                OutlinedTextField(
                    value = baseSalaryText,
                    onValueChange = { input -> baseSalaryText = input.filter { it.isDigit() } },
                    label = { Text("Gaji Pokok Default (Rp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text(parsedBase.toRupiahFormat()) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = allowanceText,
                    onValueChange = { input -> allowanceText = input.filter { it.isDigit() } },
                    label = { Text("Tunjangan Tetap Default (Rp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text(parsedAllowance.toRupiahFormat()) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        employeeCode.trim().ifBlank { null },
                        name.trim(),
                        department.trim(),
                        role,
                        parsedBase,
                        parsedAllowance
                    )
                },
                enabled = !isSaving && name.isNotBlank() && department.isNotBlank()
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Batal")
            }
        }
    )
}