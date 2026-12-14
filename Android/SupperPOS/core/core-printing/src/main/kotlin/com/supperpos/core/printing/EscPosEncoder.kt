package com.supperpos.core.printing

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Encodes structured [ReceiptDocument] elements into standard ESC/POS command bytes
 * supporting alignment, text styles, formatted columns, Code 128 barcodes, QR codes,
 * monochrome raster bitmaps (`GS v 0`), cash drawer kick, and paper cut.
 */
object EscPosEncoder {

    private const val ESC = 0x1B
    private const val GS = 0x1D
    private const val LF = 0x0A
    private const val DEFAULT_GRAYSCALE_THRESHOLD = 128

    fun encode(document: ReceiptDocument): ByteArray {
        val out = ByteArrayOutputStream()
        out.writeRaw(byteArrayOf(ESC.toByte(), 0x40)) // Initialize ESC @

        document.elements.forEach { element ->
            writeElement(out, element, document.charsPerLine)
        }

        if (document.openCashDrawer) {
            out.writeRaw(openDrawerCommand())
        }
        if (document.cutPaper) {
            out.writeRaw(cutPaperCommand())
        }
        return out.toByteArray()
    }

    fun openDrawerCommand(): ByteArray = byteArrayOf(ESC.toByte(), 0x70, 0x00, 0x19, 0xFA.toByte())

    fun cutPaperCommand(): ByteArray = byteArrayOf(GS.toByte(), 0x56, 0x42, 0x00)

    fun wrapRasterOnly(
        widthPixels: Int,
        heightPixels: Int,
        packedBytes: ByteArray,
        openCashDrawer: Boolean,
        cutPaper: Boolean
    ): ByteArray {
        val doc = ReceiptDocument(
            elements = listOf(
                ReceiptElement.RasterBitmap(widthPixels, heightPixels, packedBytes),
                ReceiptElement.Feed(2)
            ),
            openCashDrawer = openCashDrawer,
            cutPaper = cutPaper
        )
        return encode(doc)
    }

    /**
     * Converts ARGB grayscale/color pixel array (dark pixels = ink) into ESC/POS `GS v 0` packed 1-bit bytes.
     */
    fun packMonochromePixels(width: Int, height: Int, argbPixels: IntArray): ByteArray {
        val bytesPerRow = (width + 7) / 8
        val packed = ByteArray(bytesPerRow * height)
        for (y in 0 until height) {
            val rowOffset = y * bytesPerRow
            for (x in 0 until width) {
                val pixel = argbPixels[y * width + x]
                val r = (pixel ushr 16) and 0xFF
                val g = (pixel ushr 8) and 0xFF
                val b = pixel and 0xFF
                val luminance = (r * 30 + g * 59 + b * 11) / 100
                if (luminance < DEFAULT_GRAYSCALE_THRESHOLD) {
                    val byteIdx = rowOffset + (x ushr 3)
                    val bitMask = 1 shl (7 - (x and 7))
                    packed[byteIdx] = (packed[byteIdx].toInt() or bitMask).toByte()
                }
            }
        }
        return packed
    }

    fun formatTwoColumnLine(left: String, right: String, width: Int): String {
        val cleanLeft = left.trim()
        val cleanRight = right.trim()
        val spaceNeeded = width - cleanLeft.length - cleanRight.length
        return if (spaceNeeded >= 1) {
            cleanLeft + " ".repeat(spaceNeeded) + cleanRight
        } else {
            val maxLeft = (width - cleanRight.length - 1).coerceAtLeast(4)
            cleanLeft.take(maxLeft) + " " + cleanRight
        }
    }

    private fun writeElement(out: ByteArrayOutputStream, element: ReceiptElement, charsPerLine: Int) {
        when (element) {
            is ReceiptElement.TextLine -> {
                writeAlign(out, element.align)
                writeStyle(out, element.style)
                out.writeLineUtf8(element.text)
                writeStyle(out, ReceiptTextStyle.NORMAL)
            }
            is ReceiptElement.KeyValueLine -> {
                writeAlign(out, ReceiptAlign.LEFT)
                writeStyle(out, if (element.bold) ReceiptTextStyle.BOLD else ReceiptTextStyle.NORMAL)
                out.writeLineUtf8(formatTwoColumnLine(element.left, element.right, charsPerLine))
                writeStyle(out, ReceiptTextStyle.NORMAL)
            }
            is ReceiptElement.ItemLine -> {
                writeAlign(out, ReceiptAlign.LEFT)
                writeStyle(out, ReceiptTextStyle.NORMAL)
                out.writeLineUtf8(element.name.take(charsPerLine))
                out.writeLineUtf8(formatTwoColumnLine("  ${element.qtyPrice}", element.total, charsPerLine))
                if (element.note.isNotBlank()) {
                    out.writeLineUtf8("  (${element.note.take(charsPerLine - 4)})")
                }
            }
            is ReceiptElement.Divider -> {
                writeAlign(out, ReceiptAlign.LEFT)
                writeStyle(out, ReceiptTextStyle.NORMAL)
                out.writeLineUtf8(element.char.toString().repeat(charsPerLine))
            }
            is ReceiptElement.Feed -> repeat(element.lines.coerceIn(1, 10)) { out.write(LF) }
            is ReceiptElement.QrCode -> writeQrCode(out, element.data, element.moduleSize)
            is ReceiptElement.Barcode -> writeCode128Barcode(out, element.data, element.heightDots)
            is ReceiptElement.RasterBitmap -> writeRasterBitmap(out, element)
        }
    }

    private fun writeAlign(out: ByteArrayOutputStream, align: ReceiptAlign) {
        val code = when (align) {
            ReceiptAlign.LEFT -> 0
            ReceiptAlign.CENTER -> 1
            ReceiptAlign.RIGHT -> 2
        }
        out.writeRaw(byteArrayOf(ESC.toByte(), 0x61, code.toByte()))
    }

    private fun writeStyle(out: ByteArrayOutputStream, style: ReceiptTextStyle) {
        val boldFlag: Byte = if (style != ReceiptTextStyle.NORMAL) 1 else 0
        val sizeFlag: Byte = when (style) {
            ReceiptTextStyle.NORMAL, ReceiptTextStyle.BOLD -> 0x00
            ReceiptTextStyle.DOUBLE_HEIGHT -> 0x01
            ReceiptTextStyle.DOUBLE_SIZE -> 0x11
        }
        out.writeRaw(byteArrayOf(ESC.toByte(), 0x45, boldFlag))
        out.writeRaw(byteArrayOf(GS.toByte(), 0x21, sizeFlag))
    }

    private fun writeCode128Barcode(out: ByteArrayOutputStream, data: String, heightDots: Int) {
        val clean = data.filter { it.code in 32..126 }.ifEmpty { "0000" }
        val payload = "{B$clean".toByteArray(StandardCharsets.US_ASCII)
        writeAlign(out, ReceiptAlign.CENTER)
        out.writeRaw(byteArrayOf(GS.toByte(), 0x68, heightDots.coerceIn(24, 160).toByte()))
        out.writeRaw(byteArrayOf(GS.toByte(), 0x48, 0x02)) // Print HRI below barcode
        out.writeRaw(byteArrayOf(GS.toByte(), 0x6B, 73, payload.size.toByte()))
        out.writeRaw(payload)
        out.write(LF)
    }

    private fun writeQrCode(out: ByteArrayOutputStream, data: String, moduleSize: Int) {
        val bytes = data.toByteArray(StandardCharsets.UTF_8)
        val storeLen = bytes.size + 3
        val pL = (storeLen and 0xFF).toByte()
        val pH = ((storeLen ushr 8) and 0xFF).toByte()
        writeAlign(out, ReceiptAlign.CENTER)
        // Model 2
        out.writeRaw(byteArrayOf(GS.toByte(), 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00))
        // Module size
        out.writeRaw(byteArrayOf(GS.toByte(), 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, moduleSize.coerceIn(2, 8).toByte()))
        // ECC level M (49)
        out.writeRaw(byteArrayOf(GS.toByte(), 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, 0x31))
        // Store symbol data
        out.writeRaw(byteArrayOf(GS.toByte(), 0x28, 0x6B, pL, pH, 0x31, 0x50, 0x30))
        out.writeRaw(bytes)
        // Print symbol
        out.writeRaw(byteArrayOf(GS.toByte(), 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30))
        out.write(LF)
    }

    private fun writeRasterBitmap(out: ByteArrayOutputStream, raster: ReceiptElement.RasterBitmap) {
        val bytesPerRow = (raster.widthPixels + 7) / 8
        val xL = (bytesPerRow and 0xFF).toByte()
        val xH = ((bytesPerRow ushr 8) and 0xFF).toByte()
        val yL = (raster.heightPixels and 0xFF).toByte()
        val yH = ((raster.heightPixels ushr 8) and 0xFF).toByte()
        writeAlign(out, ReceiptAlign.CENTER)
        out.writeRaw(byteArrayOf(GS.toByte(), 0x76, 0x30, 0x00, xL, xH, yL, yH))
        out.writeRaw(raster.packedBytes)
        out.write(LF)
    }

    private fun ByteArrayOutputStream.writeRaw(bytes: ByteArray) = write(bytes)

    private fun ByteArrayOutputStream.writeLineUtf8(line: String) {
        write(line.toByteArray(StandardCharsets.UTF_8))
        write(LF)
    }
}
