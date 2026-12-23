package com.example.simbasapp.ui.payslip

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.simbasapp.data.Result
import com.example.simbasapp.ui.components.ErrorView
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.utils.PayslipPdfGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayslipPdfViewerScreen(
    payslipId: String,
    viewModel: PayslipViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val detailState by viewModel.detailState.collectAsState()

    var generatedFile by remember { mutableStateOf<File?>(null) }
    var renderedPages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var isRenderingPdf by remember { mutableStateOf(false) }
    var renderError by remember { mutableStateOf<String?>(null) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, offsetChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 3f)
        offset = if (scale > 1f) offset + offsetChange else Offset.Zero
    }

    LaunchedEffect(payslipId) {
        viewModel.loadPayslipDetail(payslipId)
    }

    LaunchedEffect(detailState) {
        val success = detailState as? Result.Success ?: return@LaunchedEffect
        isRenderingPdf = true
        renderError = null
        try {
            val (file, bitmaps) = withContext(Dispatchers.IO) {
                val pdfFile = PayslipPdfGenerator.generatePayslipPdf(context, success.data)
                val pages = mutableListOf<Bitmap>()
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (index in 0 until renderer.pageCount) {
                            renderer.openPage(index).use { page ->
                                val width = page.width * 2
                                val height = page.height * 2
                                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(android.graphics.Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                pages.add(bitmap)
                            }
                        }
                    }
                }
                pdfFile to pages
            }
            generatedFile = file
            renderedPages = bitmaps
        } catch (e: Exception) {
            renderError = e.localizedMessage ?: "Gagal merender dokumen PDF"
        } finally {
            isRenderingPdf = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Preview Slip Gaji PDF", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Cubit layar untuk memperbesar (zoom)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    val externalUrl = (detailState as? Result.Success)?.data?.detail?.pdfUrl.orEmpty()
                    if (externalUrl.isNotBlank()) {
                        IconButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, externalUrl.toUri()))
                                }.onFailure {
                                    Toast.makeText(context, "Tidak ada aplikasi pembuka PDF", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = "Buka Tautan PDF")
                        }
                    }
                    IconButton(
                        onClick = {
                            val file = generatedFile ?: return@IconButton
                            runCatching {
                                val uri = PayslipPdfGenerator.getShareableUri(context, file)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Bagikan / Simpan Slip Gaji PDF"))
                            }.onFailure {
                                Toast.makeText(context, "Gagal membagikan PDF", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = generatedFile != null
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Bagikan PDF")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFECEFF1))
                .padding(padding)
        ) {
            when {
                detailState is Result.Loading || isRenderingPdf -> {
                    LoadingIndicator()
                }
                detailState is Result.Error -> {
                    ErrorView(
                        message = (detailState as Result.Error).error,
                        onRetry = { viewModel.loadPayslipDetail(payslipId) }
                    )
                }
                renderError != null -> {
                    ErrorView(
                        message = renderError!!,
                        onRetry = { viewModel.loadPayslipDetail(payslipId) }
                    )
                }
                renderedPages.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                            .transformable(state = transformState),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        itemsIndexed(renderedPages) { index, bitmap ->
                            Surface(
                                shadowElevation = 4.dp,
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "Halaman ${index + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth()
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