package com.supperpos.feature.products

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.common.UuidV7
import com.supperpos.core.model.Product
import com.supperpos.core.printing.BarcodeLabelItem
import com.supperpos.core.printing.BarcodeLabelPdfGenerator
import com.supperpos.core.printing.LabelPaperFormat
import java.io.File
import java.io.FileOutputStream

internal object ProductFileActions {

    fun copyPickedImageToInternalStorage(context: Context, sourceUri: Uri): String? = runCatching {
        val imagesDir = File(context.filesDir, "product_images").apply { mkdirs() }
        val targetFile = File(imagesDir, "${UuidV7.generate()}.jpg")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(targetFile).use { output ->
                input.copyTo(output)
            }
        }
        Uri.fromFile(targetFile).toString()
    }.getOrNull()

    fun readBytesFromUri(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull()

    fun shareBytes(context: Context, fileName: String, mimeType: String, bytes: ByteArray, chooserTitle: String) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, fileName).apply { writeBytes(bytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun generateBarcodePdfAndDispatch(
        context: Context,
        pdfGenerator: BarcodeLabelPdfGenerator,
        productsWithCopies: List<Pair<Product, Int>>,
        format: LabelPaperFormat,
        currencySymbol: String,
        useBanglaDigits: Boolean,
        launchSystemPrint: Boolean,
        shareTitle: String
    ) {
        val labelItems = productsWithCopies.map { (product, copies) ->
            BarcodeLabelItem(
                title = product.nameEn,
                subtitle = product.nameBn,
                priceText = MoneyFormatter.format(
                    money = product.sellingPrice,
                    config = MoneyFormatConfig(
                        currencySymbol = currencySymbol,
                        useBanglaDigits = useBanglaDigits
                    )
                ),
                barcodeValue = product.primaryBarcode.ifBlank { product.sku },
                copies = copies
            )
        }
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, "barcode_labels_${System.currentTimeMillis()}.pdf")
        pdfGenerator.generateToFile(labelItems, format, outFile)

        if (launchSystemPrint) {
            pdfGenerator.launchSystemPrint(context, outFile, "SupperPOS Barcode Labels")
        } else {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, shareTitle))
        }
    }
}
