package com.example.simbasapp.utils

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.simbasapp.data.remote.response.PayslipWithExtras
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object PayslipPdfGenerator {

    private const val PAGE_WIDTH = 595   // A4 width in points (72 dpi)
    private const val PAGE_HEIGHT = 842  // A4 height in points (72 dpi)
    private const val MARGIN = 40f

    fun generatePayslipPdf(context: Context, payload: PayslipWithExtras): File {
        val slip = payload.detail
        val outputDir = File(context.cacheDir, "payslips").apply { mkdirs() }
        val sanitizedPeriod = slip.periodLabel
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        val fileName = "SlipGaji_${slip.employeeId}_${sanitizedPeriod.ifBlank { slip.id.take(8) }}.pdf"
        val outFile = File(outputDir, fileName)

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val headerBgPaint = Paint().apply {
            color = Color.rgb(25, 118, 210)
            style = Paint.Style.FILL
        }
        val cardBgPaint = Paint().apply {
            color = Color.rgb(245, 247, 250)
            style = Paint.Style.FILL
        }
        val highlightBgPaint = Paint().apply {
            color = Color.rgb(232, 245, 233)
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(218, 222, 228)
            strokeWidth = 1f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitleWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(227, 242, 253)
            textSize = 11f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 118, 210)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(55, 65, 81)
            textSize = 11f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(107, 114, 128)
            textSize = 9.5f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            textSize = 11f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val deductionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(185, 28, 28)
            textSize = 11f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 83, 45)
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val totalValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 83, 45)
            textSize = 14f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val rightEdge = PAGE_WIDTH - MARGIN
        var y = MARGIN

        // Header Banner
        canvas.drawRoundRect(MARGIN, y, rightEdge, y + 72f, 10f, 10f, headerBgPaint)
        canvas.drawText("SIMBAS HRIS • SLIP GAJI KARYAWAN", MARGIN + 18f, y + 30f, titlePaint)
        canvas.drawText(
            "Periode: ${slip.periodLabel}   |   Tanggal Pembayaran: ${slip.paymentDate.toFormattedDate()}",
            MARGIN + 18f,
            y + 52f,
            subtitleWhitePaint
        )
        y += 92f

        // Employee Metadata Box
        canvas.drawRoundRect(MARGIN, y, rightEdge, y + 78f, 8f, 8f, cardBgPaint)
        canvas.drawText("Nama Karyawan : ${slip.employeeName}", MARGIN + 16f, y + 24f, labelPaint)
        canvas.drawText("ID / NIK               : ${slip.employeeId}", MARGIN + 16f, y + 44f, labelPaint)
        canvas.drawText("Departemen        : ${slip.department}", MARGIN + 16f, y + 64f, labelPaint)
        y += 100f

        // Earnings & Deductions Section
        canvas.drawText("RINCIAN PENDAPATAN & POTONGAN", MARGIN, y, sectionPaint)
        y += 10f
        canvas.drawLine(MARGIN, y, rightEdge, y, dividerPaint)
        y += 22f

        fun drawRow(label: String, amount: String, isDeduction: Boolean = false) {
            canvas.drawText(label, MARGIN, y, labelPaint)
            canvas.drawText(amount, rightEdge, y, if (isDeduction) deductionPaint else valuePaint)
            y += 22f
        }

        drawRow("Gaji Pokok", slip.baseSalary.toRupiahFormat())
        drawRow("Tunjangan & Reimbursement", slip.allowances.toRupiahFormat())
        drawRow("Upah Lembur", slip.overtimePay.toRupiahFormat())
        drawRow("Potongan Lainnya", "- ${slip.deductions.toRupiahFormat()}", isDeduction = true)
        drawRow("Pajak Penghasilan (PPh 21)", "- ${slip.taxPph21.toRupiahFormat()}", isDeduction = true)

        y += 4f
        canvas.drawRoundRect(MARGIN, y, rightEdge, y + 44f, 8f, 8f, highlightBgPaint)
        canvas.drawText("GAJI BERSIH (TAKE HOME PAY)", MARGIN + 16f, y + 27f, totalLabelPaint)
        canvas.drawText(slip.netSalary.toRupiahFormat(), rightEdge - 16f, y + 27f, totalValuePaint)
        y += 66f

        // Approved Overtimes Summary (if any)
        if (payload.approvedOvertimes.isNotEmpty() && y < PAGE_HEIGHT - 140f) {
            canvas.drawText("LAMPIRAN LEMBUR DISETUJUI", MARGIN, y, sectionPaint)
            y += 8f
            canvas.drawLine(MARGIN, y, rightEdge, y, dividerPaint)
            y += 18f
            payload.approvedOvertimes.take(5).forEach { ot ->
                canvas.drawText(
                    "• ${ot.overtimeDate.toFormattedDate()} (${formatDurationMinutes(ot.durationMinutes)})",
                    MARGIN,
                    y,
                    mutedPaint
                )
                canvas.drawText(ot.estimatedPay.toRupiahFormat(), rightEdge, y, valuePaint.apply { textSize = 10f })
                y += 17f
            }
            valuePaint.textSize = 11f
            y += 10f
        }

        // Approved Reimbursements Summary (if any)
        if (payload.approvedReimbursements.isNotEmpty() && y < PAGE_HEIGHT - 120f) {
            canvas.drawText("LAMPIRAN REIMBURSEMENT DISETUJUI", MARGIN, y, sectionPaint)
            y += 8f
            canvas.drawLine(MARGIN, y, rightEdge, y, dividerPaint)
            y += 18f
            payload.approvedReimbursements.take(5).forEach { rb ->
                val title = if (rb.title.length > 42) rb.title.take(39) + "..." else rb.title
                canvas.drawText(
                    "• $title (${rb.expenseDate.toFormattedDate()})",
                    MARGIN,
                    y,
                    mutedPaint
                )
                canvas.drawText(rb.amount.toRupiahFormat(), rightEdge, y, valuePaint.apply { textSize = 10f })
                y += 17f
            }
            valuePaint.textSize = 11f
        }

        // Footer
        val footerY = PAGE_HEIGHT - MARGIN
        canvas.drawLine(MARGIN, footerY - 18f, rightEdge, footerY - 18f, dividerPaint)
        canvas.drawText(
            "Dokumen ini diterbitkan secara elektronik oleh sistem SimbasApp HRIS dan sah tanpa tanda tangan basah.",
            MARGIN,
            footerY,
            mutedPaint
        )

        document.finishPage(page)
        FileOutputStream(outFile).use { stream ->
            document.writeTo(stream)
        }
        document.close()
        return outFile
    }

    fun getShareableUri(context: Context, pdfFile: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
    }
}