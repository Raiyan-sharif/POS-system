package com.supperpos.core.printing

enum class ReceiptAlign {
    LEFT,
    CENTER,
    RIGHT
}

enum class ReceiptTextStyle {
    NORMAL,
    BOLD,
    DOUBLE_HEIGHT,
    DOUBLE_SIZE
}

sealed interface ReceiptElement {
    data class TextLine(
        val text: String,
        val align: ReceiptAlign = ReceiptAlign.LEFT,
        val style: ReceiptTextStyle = ReceiptTextStyle.NORMAL
    ) : ReceiptElement

    data class KeyValueLine(val left: String, val right: String, val bold: Boolean = false) : ReceiptElement

    data class ItemLine(val name: String, val qtyPrice: String, val total: String, val note: String = "") :
        ReceiptElement

    data class Divider(val char: Char = '-') : ReceiptElement
    data class Feed(val lines: Int = 1) : ReceiptElement
    data class QrCode(val data: String, val moduleSize: Int = 5) : ReceiptElement
    data class Barcode(val data: String, val heightDots: Int = 60) : ReceiptElement
    data class RasterBitmap(val widthPixels: Int, val heightPixels: Int, val packedBytes: ByteArray) : ReceiptElement
}

data class ReceiptDocument(
    val paperWidthMm: Int = 80,
    val charsPerLine: Int = defaultCharsForWidth(paperWidthMm),
    val elements: List<ReceiptElement>,
    val openCashDrawer: Boolean = false,
    val cutPaper: Boolean = true
) {
    companion object {
        private const val WIDTH_58MM = 58
        private const val CHARS_58MM = 32
        private const val CHARS_80MM = 48

        fun defaultCharsForWidth(paperWidthMm: Int): Int = if (paperWidthMm <= WIDTH_58MM) CHARS_58MM else CHARS_80MM
    }
}
