package com.supperpos.core.printing

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.inject.Inject

enum class LabelPaperFormat {
    A4_SHEET,
    THERMAL_58MM
}

data class BarcodeLabelItem(
    val title: String,
    val subtitle: String,
    val priceText: String,
    val barcodeValue: String,
    val copies: Int = 1
)

class BarcodeLabelPdfGenerator @Inject constructor() {

    fun generateToFile(items: List<BarcodeLabelItem>, format: LabelPaperFormat, outputFile: File): File {
        val expanded = items.flatMap { item ->
            List(item.copies.coerceIn(1, MAX_COPIES_PER_ITEM)) { item }
        }
        val document = PdfDocument()
        try {
            when (format) {
                LabelPaperFormat.A4_SHEET -> drawA4Pages(document, expanded)
                LabelPaperFormat.THERMAL_58MM -> drawThermalPages(document, expanded)
            }
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { stream ->
                document.writeTo(stream)
            }
        } finally {
            document.close()
        }
        return outputFile
    }

    fun launchSystemPrint(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = PdfFilePrintAdapter(pdfFile)
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    private fun drawA4Pages(document: PdfDocument, labels: List<BarcodeLabelItem>) {
        val perPage = A4_COLUMNS * A4_ROWS
        val chunks = if (labels.isEmpty()) listOf(emptyList()) else labels.chunked(perPage)
        val cellWidth = (A4_WIDTH - (A4_MARGIN * 2) - (A4_GAP * (A4_COLUMNS - 1))) / A4_COLUMNS.toFloat()
        val cellHeight = (A4_HEIGHT - (A4_MARGIN * 2) - (A4_GAP * (A4_ROWS - 1))) / A4_ROWS.toFloat()

        chunks.forEachIndexed { pageIndex, pageLabels ->
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageIndex + 1).create()
            val page = document.startPage(pageInfo)
            pageLabels.forEachIndexed { idx, label ->
                val col = idx % A4_COLUMNS
                val row = idx / A4_COLUMNS
                val left = A4_MARGIN + col * (cellWidth + A4_GAP)
                val top = A4_MARGIN + row * (cellHeight + A4_GAP)
                drawSingleLabel(
                    canvas = page.canvas,
                    bounds = RectF(left, top, left + cellWidth, top + cellHeight),
                    label = label,
                    drawBorder = true
                )
            }
            document.finishPage(page)
        }
    }

    private fun drawThermalPages(document: PdfDocument, labels: List<BarcodeLabelItem>) {
        val effective = labels.ifEmpty { listOf(BarcodeLabelItem("Sample", "", "৳0", "0000")) }
        effective.forEachIndexed { pageIndex, label ->
            val pageInfo = PdfDocument.PageInfo.Builder(THERMAL_WIDTH, THERMAL_HEIGHT, pageIndex + 1).create()
            val page = document.startPage(pageInfo)
            drawSingleLabel(
                canvas = page.canvas,
                bounds = RectF(4f, 4f, THERMAL_WIDTH - 4f, THERMAL_HEIGHT - 4f),
                label = label,
                drawBorder = false
            )
            document.finishPage(page)
        }
    }

    private fun drawSingleLabel(canvas: Canvas, bounds: RectF, label: BarcodeLabelItem, drawBorder: Boolean) {
        if (drawBorder) {
            val borderPaint = Paint().apply {
                color = Color.LTGRAY
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            canvas.drawRoundRect(bounds, 4f, 4f, borderPaint)
        }

        val pad = 6f
        val innerWidth = (bounds.width() - pad * 2).coerceAtLeast(20f)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 8.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val pricePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 7.5f
            textAlign = Paint.Align.CENTER
        }

        val truncatedTitle = ellipsizeText(label.title, titlePaint, innerWidth)
        canvas.drawText(truncatedTitle, bounds.left + pad, bounds.top + 14f, titlePaint)
        canvas.drawText(label.priceText, bounds.left + pad, bounds.top + 25f, pricePaint)

        val barsTop = bounds.top + 30f
        val barsBottom = (bounds.bottom - 16f).coerceAtLeast(barsTop + 12f)
        drawCode128Bars(
            canvas = canvas,
            left = bounds.left + pad,
            top = barsTop,
            right = bounds.right - pad,
            bottom = barsBottom,
            barcodeValue = label.barcodeValue
        )
        canvas.drawText(label.barcodeValue, bounds.centerX(), bounds.bottom - 5f, codePaint)
    }

    private fun drawCode128Bars(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        barcodeValue: String
    ) {
        val modules = Code128Encoder.encode(barcodeValue)
        val moduleWidth = (right - left) / modules.size.toFloat()
        val barPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        modules.forEachIndexed { idx, isBar ->
            if (isBar) {
                val x0 = left + idx * moduleWidth
                canvas.drawRect(x0, top, x0 + moduleWidth, bottom, barPaint)
            }
        }
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        val count = paint.breakText(text, true, maxWidth, null)
        return if (count >= text.length) text else text.take((count - 1).coerceAtLeast(1)) + "…"
    }

    companion object {
        private const val A4_WIDTH = 595
        private const val A4_HEIGHT = 842
        private const val A4_MARGIN = 24f
        private const val A4_GAP = 8f
        private const val A4_COLUMNS = 3
        private const val A4_ROWS = 8
        private const val THERMAL_WIDTH = 164
        private const val THERMAL_HEIGHT = 96
        private const val MAX_COPIES_PER_ITEM = 100
    }
}

internal class PdfFilePrintAdapter(private val file: File) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder(file.name)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        runCatching {
            FileInputStream(file).use { input ->
                FileOutputStream(destination.fileDescriptor).use { output ->
                    input.copyTo(output)
                }
            }
        }.onSuccess {
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        }.onFailure { err ->
            callback.onWriteFailed(err.message)
        }
    }
}
