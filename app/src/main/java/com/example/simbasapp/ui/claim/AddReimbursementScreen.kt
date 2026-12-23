package com.example.simbasapp.ui.claim

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.simbasapp.data.Result
import com.example.simbasapp.utils.prepareCompressedImageFile
import com.example.simbasapp.utils.toFormattedDate
import com.example.simbasapp.utils.toIsoDateUtc
import com.example.simbasapp.utils.toRupiahFormat
import com.example.simbasapp.utils.toUtcDateMillis
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddReimbursementScreen(
    viewModel: ClaimViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val submitState by viewModel.submitState.collectAsState()

    val categories = listOf("TRANSPORT", "KONSUMSI", "KESEHATAN", "PERALATAN_KERJA", "LAINNYA")
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var expenseDate by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<Uri?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var isPreparingReceipt by remember { mutableStateOf(false) }

    val parsedAmount = remember(amountText) {
        amountText.filter { it.isDigit() }.toLongOrNull()?.takeIf { it > 0L }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) receiptUri = uri
    }

    LaunchedEffect(submitState) {
        when (val state = submitState) {
            is Result.Success -> {
                Toast.makeText(context, state.data, Toast.LENGTH_SHORT).show()
                viewModel.resetSubmitState()
                onNavigateBack()
            }
            is Result.Error -> {
                Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
                viewModel.resetSubmitState()
            }
            else -> Unit
        }
    }

    if (showDatePicker) {
        val todayMillis = remember { System.currentTimeMillis() }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = expenseDate.toUtcDateMillis() ?: todayMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { expenseDate = it.toIsoDateUtc() }
                        showDatePicker = false
                    },
                    enabled = datePickerState.selectedDateMillis != null
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val isLoading = submitState is Result.Loading || isPreparingReceipt

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajukan Reimbursement") },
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
            Text("Kategori Biaya", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                categories.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(reimbursementCategoryLabel(category)) }
                    )
                }
            }

            ClaimPickerField(
                label = "Tanggal Transaksi / Struk",
                value = if (expenseDate.isNotBlank()) expenseDate.toFormattedDate() else "",
                placeholder = "Pilih tanggal dari kalender",
                icon = Icons.Default.CalendarMonth,
                onClick = { showDatePicker = true }
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Judul Klaim (mis. Transport Kunjungan Klien)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { input -> amountText = input.filter { it.isDigit() } },
                label = { Text("Nominal Klaim (Rp)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = {
                    Text(
                        if (parsedAmount != null) parsedAmount.toRupiahFormat()
                        else "Masukkan nominal lebih dari Rp 0"
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Keterangan Pengeluaran") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            if (receiptUri == null) {
                OutlinedButton(
                    onClick = { galleryLauncher.launch("image/*") },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unggah Foto Struk / Nota (Wajib)")
                }
            } else {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Foto Struk / Nota", style = MaterialTheme.typography.labelLarge)
                        AsyncImage(
                            model = receiptUri,
                            contentDescription = "Foto Struk Reimbursement",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        OutlinedButton(
                            onClick = { receiptUri = null },
                            enabled = !isLoading,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hapus")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    val amount = parsedAmount ?: return@Button
                    val uri = receiptUri ?: return@Button
                    scope.launch {
                        isPreparingReceipt = true
                        try {
                            val file = prepareCompressedImageFile(context, uri)
                            viewModel.submitReimbursement(
                                expenseDate = expenseDate.trim(),
                                category = selectedCategory,
                                title = title.trim(),
                                amount = amount,
                                description = description.trim(),
                                receiptFile = file
                            )
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                e.localizedMessage ?: "Gagal memproses foto struk",
                                Toast.LENGTH_SHORT
                            ).show()
                        } finally {
                            isPreparingReceipt = false
                        }
                    }
                },
                enabled = !isLoading &&
                    expenseDate.isNotBlank() &&
                    title.isNotBlank() &&
                    parsedAmount != null &&
                    description.isNotBlank() &&
                    receiptUri != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(if (isLoading) "Mengirim..." else "Kirim Pengajuan Reimbursement")
            }
        }
    }
}