package com.supperpos.core.printing

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

enum class ReceiptPdfFormat(val widthPt: Int) {
    THERMAL_58MM(164),
    THERMAL_80MM(226),
    A4_INVOICE(595)
}

class ReceiptPdfGenerator @Inject constructor() {

    fun generateToFile(document: ReceiptDocument, format: ReceiptPdfFormat, outputFile: File): File {
        val margin = if (format == ReceiptPdfFormat.A4_INVOICE) 36f else 8f
        val lineStep = if (format == ReceiptPdfFormat.A4_INVOICE) 18f else 12f
        val estimatedHeight = computeEstimatedHeight(document, margin, lineStep, format)

        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(format.widthPt, estimatedHeight, 1).create()
            val page = pdf.startPage(pageInfo)
            drawDocumentOnPage(page.canvas, document, format, margin, lineStep)
            pdf.finishPage(page)

            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { stream ->
                pdf.writeTo(stream)
            }
        } finally {
            pdf.close()
        }
        return outputFile
    }

    fun launchSystemPrint(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        printManager.print(jobName, PdfFilePrintAdapter(pdfFile), PrintAttributes.Builder().build())
    }

    fun sharePdf(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    private fun computeEstimatedHeight(
        document: ReceiptDocument,
        margin: Float,
        lineStep: Float,
        format: ReceiptPdfFormat
    ): Int {
        if (format == ReceiptPdfFormat.A4_INVOICE) return A4_HEIGHT_PT
        val contentHeight = document.elements.sumOf { el ->
            when (el) {
                is ReceiptElement.ItemLine -> (lineStep * 2.2f).toInt()
                is ReceiptElement.Feed -> (el.lines * lineStep * 0.7f).toInt()
                is ReceiptElement.Barcode -> 42
                is ReceiptElement.QrCode -> 28
                else -> lineStep.toInt() + 2
            }
        }
        return (contentHeight + margin * 2 + 24).toInt().coerceAtLeast(180)
    }

    private fun drawDocumentOnPage(
        canvas: Canvas,
        document: ReceiptDocument,
        format: ReceiptPdfFormat,
        margin: Float,
        lineStep: Float
    ) {
        canvas.drawColor(Color.WHITE)
        val baseSize = if (format == ReceiptPdfFormat.A4_INVOICE) 11f else 7.5f
        val leftX = margin
        val rightX = format.widthPt - margin
        var y = margin + baseSize
        document.elements.forEach { element ->
            y += drawElementOnPage(canvas, element, leftX, rightX, y, baseSize, lineStep)
        }
    }

    private fun drawElementOnPage(
        canvas: Canvas,
        element: ReceiptElement,
        leftX: Float,
        rightX: Float,
        y: Float,
        baseSize: Float,
        lineStep: Float
    ): Float {
        val centerX = (leftX + rightX) / 2f
        return when (element) {
            is ReceiptElement.TextLine -> drawTextLine(canvas, element, leftX, centerX, rightX, y, baseSize, lineStep)
            is ReceiptElement.KeyValueLine -> {
                val style = if (element.bold) ReceiptTextStyle.BOLD else ReceiptTextStyle.NORMAL
                canvas.drawText(element.left, leftX, y, buildPaint(baseSize, style, ReceiptAlign.LEFT))
                canvas.drawText(element.right, rightX, y, buildPaint(baseSize, style, ReceiptAlign.RIGHT))
                lineStep
            }
            is ReceiptElement.ItemLine -> {
                val normal = buildPaint(baseSize, ReceiptTextStyle.NORMAL, ReceiptAlign.LEFT)
                val right = buildPaint(baseSize, ReceiptTextStyle.NORMAL, ReceiptAlign.RIGHT)
                canvas.drawText(element.name, leftX, y, normal)
                canvas.drawText("  ${element.qtyPrice}", leftX, y + lineStep * 0.9f, normal)
                canvas.drawText(element.total, rightX, y + lineStep * 0.9f, right)
                lineStep * 1.9f
            }
            is ReceiptElement.Divider -> {
                val linePaint = Paint().apply {
                    color = Color.GRAY
                    strokeWidth = 0.7f
                }
                canvas.drawLine(leftX, y - 4f, rightX, y - 4f, linePaint)
                lineStep * 0.6f
            }
            is ReceiptElement.Feed -> lineStep * 0.6f * element.lines
            is ReceiptElement.Barcode -> {
                drawCode128OnPdf(canvas, element.data, leftX, y - 6f, rightX, y + 26f)
                38f
            }
            is ReceiptElement.QrCode -> {
                canvas.drawText(
                    "[${element.data}]",
                    centerX,
                    y,
                    buildPaint(baseSize * 0.9f, ReceiptTextStyle.NORMAL, ReceiptAlign.CENTER)
                )
                lineStep
            }
            is ReceiptElement.RasterBitmap -> 8f
        }
    }

    private fun drawTextLine(
        canvas: Canvas,
        element: ReceiptElement.TextLine,
        leftX: Float,
        centerX: Float,
        rightX: Float,
        y: Float,
        baseSize: Float,
        lineStep: Float
    ): Float {
        val paint = buildPaint(baseSize, element.style, element.align)
        val x = when (element.align) {
            ReceiptAlign.LEFT -> leftX
            ReceiptAlign.CENTER -> centerX
            ReceiptAlign.RIGHT -> rightX
        }
        canvas.drawText(element.text, x, y, paint)
        return lineStep + if (element.style == ReceiptTextStyle.DOUBLE_SIZE) 4f else 0f
    }

    private fun buildPaint(baseSize: Float, style: ReceiptTextStyle, align: ReceiptAlign): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = when (style) {
                ReceiptTextStyle.NORMAL, ReceiptTextStyle.BOLD -> baseSize
                ReceiptTextStyle.DOUBLE_HEIGHT -> baseSize * 1.25f
                ReceiptTextStyle.DOUBLE_SIZE -> baseSize * 1.45f
            }
            typeface = if (style == ReceiptTextStyle.NORMAL) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
            textAlign = when (align) {
                ReceiptAlign.LEFT -> Paint.Align.LEFT
                ReceiptAlign.CENTER -> Paint.Align.CENTER
                ReceiptAlign.RIGHT -> Paint.Align.RIGHT
            }
        }

    private fun drawCode128OnPdf(canvas: Canvas, data: String, left: Float, top: Float, right: Float, bottom: Float) {
        val modules = Code128Encoder.encode(data)
        val barWidth = (right - left) / modules.size.toFloat()
        val barPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        modules.forEachIndexed { idx, isBar ->
            if (isBar) {
                val x = left + idx * barWidth
                canvas.drawRect(x, top, x + barWidth, bottom, barPaint)
            }
        }
    }

    companion object {
        private const val A4_HEIGHT_PT = 842
    }
}
