package com.supperpos.core.printing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/**
 * Renders a [ReceiptDocument] (including Bangla Unicode text) onto a high-contrast Bitmap
 * sized to thermal paper width (384 px for 58 mm, 576 px for 80 mm) and outputs ESC/POS
 * `GS v 0` raster bytes for printers without built-in Bengali glyph tables.
 */
object ReceiptBitmapRenderer {

    private const val WIDTH_58MM_DOTS = 384
    private const val WIDTH_80MM_DOTS = 576
    private const val FONT_NORMAL_PX = 22f
    private const val FONT_DOUBLE_HEIGHT_PX = 30f
    private const val FONT_DOUBLE_SIZE_PX = 36f

    fun encodeAsEscPosRaster(document: ReceiptDocument): ByteArray {
        val widthDots = if (document.paperWidthMm <= 58) WIDTH_58MM_DOTS else WIDTH_80MM_DOTS
        val bitmap = renderBitmap(document, widthDots)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val packed = EscPosEncoder.packMonochromePixels(bitmap.width, bitmap.height, pixels)
        val width = bitmap.width
        val height = bitmap.height
        bitmap.recycle()
        return EscPosEncoder.wrapRasterOnly(
            widthPixels = width,
            heightPixels = height,
            packedBytes = packed,
            openCashDrawer = document.openCashDrawer,
            cutPaper = document.cutPaper
        )
    }

    fun renderBitmap(document: ReceiptDocument, widthDots: Int): Bitmap {
        val layouts = buildElementLayouts(document, widthDots)
        val totalHeight = layouts.sumOf { it.height + it.bottomGap }.coerceAtLeast(64) + 16
        val bitmap = Bitmap.createBitmap(widthDots, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        var y = 8f
        layouts.forEach { entry ->
            entry.draw(canvas, y)
            y += entry.height + entry.bottomGap
        }
        return bitmap
    }

    private fun buildElementLayouts(document: ReceiptDocument, widthDots: Int): List<RenderedBlock> =
        document.elements.map { element ->
            when (element) {
                is ReceiptElement.TextLine -> {
                    val tp = createPaint(element.style)
                    val align = toLayoutAlign(element.align)
                    val layout = StaticLayout.Builder.obtain(element.text, 0, element.text.length, tp, widthDots)
                        .setAlignment(align).build()
                    RenderedBlock(layout.height, bottomGap = 4) { c, y ->
                        c.save()
                        c.translate(0f, y)
                        layout.draw(c)
                        c.restore()
                    }
                }
                is ReceiptElement.KeyValueLine -> {
                    val tp = createPaint(if (element.bold) ReceiptTextStyle.BOLD else ReceiptTextStyle.NORMAL)
                    RenderedBlock(30, bottomGap = 4) { c, y ->
                        c.drawText(element.left, 0f, y + 22f, tp)
                        val rightAlign = TextPaint(tp).apply { textAlign = Paint.Align.RIGHT }
                        c.drawText(element.right, widthDots.toFloat(), y + 22f, rightAlign)
                    }
                }
                is ReceiptElement.ItemLine -> {
                    val tp = createPaint(ReceiptTextStyle.NORMAL)
                    RenderedBlock(56, bottomGap = 4) { c, y ->
                        c.drawText(element.name, 0f, y + 22f, tp)
                        c.drawText("  ${element.qtyPrice}", 0f, y + 48f, tp)
                        val rightAlign = TextPaint(tp).apply { textAlign = Paint.Align.RIGHT }
                        c.drawText(element.total, widthDots.toFloat(), y + 48f, rightAlign)
                    }
                }
                is ReceiptElement.Divider -> RenderedBlock(12, bottomGap = 4) { c, y ->
                    val paint = Paint().apply {
                        color = Color.BLACK
                        strokeWidth = 2f
                    }
                    c.drawLine(0f, y + 6f, widthDots.toFloat(), y + 6f, paint)
                }
                is ReceiptElement.Feed -> RenderedBlock(element.lines * 18, bottomGap = 0) { _, _ -> }
                is ReceiptElement.Barcode -> RenderedBlock(56, bottomGap = 6) { c, y ->
                    drawBarcodeOnCanvas(c, element.data, widthDots, y)
                }
                is ReceiptElement.QrCode -> RenderedBlock(28, bottomGap = 4) { c, y ->
                    val tp = createPaint(ReceiptTextStyle.NORMAL).apply { textAlign = Paint.Align.CENTER }
                    c.drawText("[${element.data}]", widthDots / 2f, y + 20f, tp)
                }
                is ReceiptElement.RasterBitmap -> RenderedBlock(16, bottomGap = 4) { _, _ -> }
            }
        }

    private fun drawBarcodeOnCanvas(canvas: Canvas, data: String, widthDots: Int, y: Float) {
        val modules = Code128Encoder.encode(data)
        val barWidth = (widthDots - 32f) / modules.size.toFloat()
        val barPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        modules.forEachIndexed { idx, isBar ->
            if (isBar) {
                val x = 16f + idx * barWidth
                canvas.drawRect(x, y, x + barWidth, y + 48f, barPaint)
            }
        }
    }

    private fun createPaint(style: ReceiptTextStyle): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = when (style) {
            ReceiptTextStyle.NORMAL, ReceiptTextStyle.BOLD -> FONT_NORMAL_PX
            ReceiptTextStyle.DOUBLE_HEIGHT -> FONT_DOUBLE_HEIGHT_PX
            ReceiptTextStyle.DOUBLE_SIZE -> FONT_DOUBLE_SIZE_PX
        }
        typeface = if (style == ReceiptTextStyle.NORMAL) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
    }

    private fun toLayoutAlign(align: ReceiptAlign): Layout.Alignment = when (align) {
        ReceiptAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
        ReceiptAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
        ReceiptAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
    }
}

private data class RenderedBlock(val height: Int, val bottomGap: Int, val draw: (Canvas, Float) -> Unit)
