package com.supperpos.core.printing

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.supperpos.core.model.usecase.ReportTableData
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

class ReportPdfWriter @Inject constructor() {

    fun writeReportPdf(table: ReportTableData, shopName: String, outputFile: File): File {
        val pdf = PdfDocument()
        try {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                textSize = 10f
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 9.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 9f
                typeface = Typeface.MONOSPACE
            }

            val allLines = buildFormattedLines(table)
            val linesPerPage = 42
            val chunks = if (allLines.isEmpty()) listOf(emptyList()) else allLines.chunked(linesPerPage)

            chunks.forEachIndexed { pageIndex, chunk ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                drawReportPage(
                    canvas = page.canvas,
                    shopName = shopName,
                    table = table,
                    lines = chunk,
                    pageIndex = pageIndex,
                    totalPages = chunks.size,
                    paints = ReportPaints(titlePaint, subPaint, headerPaint, rowPaint)
                )
                pdf.finishPage(page)
            }

            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { stream ->
                pdf.writeTo(stream)
            }
        } finally {
            pdf.close()
        }
        return outputFile
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    private fun drawReportPage(
        canvas: Canvas,
        shopName: String,
        table: ReportTableData,
        lines: List<Pair<Boolean, String>>,
        pageIndex: Int,
        totalPages: Int,
        paints: ReportPaints
    ) {
        canvas.drawColor(Color.WHITE)
        var y = 38f
        canvas.drawText("$shopName — ${table.title}", 32f, y, paints.title)
        y += 16f
        canvas.drawText("${table.subtitle}  (Page ${pageIndex + 1}/$totalPages)", 32f, y, paints.sub)
        y += 18f

        if (pageIndex == 0 && table.summaryLines.isNotEmpty()) {
            table.summaryLines.forEach { (k, v) ->
                canvas.drawText("$k: $v", 32f, y, paints.header)
                y += 14f
            }
            y += 8f
        }

        lines.forEach { (isHeader, text) ->
            canvas.drawText(text, 32f, y, if (isHeader) paints.header else paints.row)
            y += 15f
        }
    }

    private fun buildFormattedLines(table: ReportTableData): List<Pair<Boolean, String>> {
        val colCount = table.headers.size.coerceAtLeast(1)
        val colWidth = (86 / colCount).coerceIn(10, 26)
        val out = mutableListOf<Pair<Boolean, String>>()
        val headerLine = table.headers.joinToString(" | ") { it.take(colWidth).padEnd(colWidth) }
        out += true to headerLine
        out += false to "-".repeat(headerLine.length.coerceAtMost(92))
        table.rows.forEach { row ->
            val formatted = row.joinToString(" | ") { it.take(colWidth).padEnd(colWidth) }
            out += false to formatted
        }
        return out
    }

    private data class ReportPaints(val title: Paint, val sub: Paint, val header: Paint, val row: Paint)

    companion object {
        private const val A4_WIDTH = 595
        private const val A4_HEIGHT = 842
    }
}
