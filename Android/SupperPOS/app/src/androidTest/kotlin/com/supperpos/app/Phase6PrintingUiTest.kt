package com.supperpos.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.designsystem.theme.SupperPosTheme
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.PrinterConfig
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
import com.supperpos.core.model.SalePayment
import com.supperpos.core.printing.EscPosEncoder
import com.supperpos.core.printing.PrintJobSnapshot
import com.supperpos.core.printing.PrintJobStatus
import com.supperpos.core.printing.ReceiptBitmapRenderer
import com.supperpos.core.printing.ReceiptPdfFormat
import com.supperpos.core.printing.ReceiptPdfGenerator
import com.supperpos.core.printing.ReceiptRenderOptions
import com.supperpos.core.printing.ReceiptRenderer
import com.supperpos.feature.settings.PrinterEditorState
import com.supperpos.feature.settings.SettingsCallbacks
import com.supperpos.feature.settings.SettingsScreenContent
import com.supperpos.feature.settings.SettingsUiState
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class Phase6PrintingUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bitmapRendererRendersEnglishAndBanglaReceiptToEscPosRaster() {
        val doc = ReceiptRenderer.renderTestReceipt(
            printerName = "Bangla 80mm",
            address = "192.168.1.50:9100",
            paperWidthMm = 80
        )

        val bitmap = ReceiptBitmapRenderer.renderBitmap(doc, widthDots = 576)
        assertTrue(bitmap.width == 576 && bitmap.height > 100)
        bitmap.recycle()

        val rasterBytes = ReceiptBitmapRenderer.encodeAsEscPosRaster(doc)
        assertTrue(rasterBytes.size > 200)
        assertTrue(rasterBytes.takeLast(4).toByteArray().contentEquals(EscPosEncoder.cutPaperCommand()))
    }

    @Test
    fun receiptPdfGeneratorWritesValidThermalAndA4Pdf() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val now = 1_797_206_400_000L
        val sale = Sale(
            id = "s1",
            businessId = "b1",
            branchId = "br1",
            invoiceNumber = "DHK1-D01-261214-0099",
            shiftId = "sh1",
            subtotal = Money.fromMajor(500),
            itemDiscount = Money.ZERO,
            cartDiscount = Money.ZERO,
            tax = Money.ZERO,
            serviceCharge = Money.ZERO,
            rounding = Money.ZERO,
            grandTotal = Money.fromMajor(500),
            paid = Money.fromMajor(500),
            change = Money.ZERO,
            due = Money.ZERO,
            createdAt = now,
            updatedAt = now
        )
        val details = SaleDetails(
            sale = sale,
            items = listOf(
                SaleItem(
                    id = "si1",
                    saleId = "s1",
                    businessId = "b1",
                    branchId = "br1",
                    productId = "p1",
                    productName = "Miniket Rice 5kg",
                    quantity = 1.0,
                    unitPrice = Money.fromMajor(500),
                    costPrice = Money.fromMajor(400),
                    discount = Money.ZERO,
                    tax = Money.ZERO,
                    lineTotal = Money.fromMajor(500)
                )
            ),
            payments = listOf(SalePayment("sp1", "s1", "b1", "br1", PaymentMethod.CASH, Money.fromMajor(500), "", now))
        )
        val doc = ReceiptRenderer.renderSaleReceipt(
            details = details,
            options = ReceiptRenderOptions("Bismillah Store", "Dhaka", moneyConfig = MoneyFormatConfig())
        )
        val generator = ReceiptPdfGenerator()

        val thermalFile = generator.generateToFile(
            doc,
            ReceiptPdfFormat.THERMAL_80MM,
            File(ctx.cacheDir, "test_thermal.pdf")
        )
        val a4File = generator.generateToFile(
            doc,
            ReceiptPdfFormat.A4_INVOICE,
            File(ctx.cacheDir, "test_a4.pdf")
        )

        assertTrue(thermalFile.exists() && thermalFile.length() > 500L)
        assertTrue(a4File.exists() && a4File.length() > 500L)
        assertTrue(thermalFile.readBytes().take(4).toByteArray().decodeToString() == "%PDF")
        assertTrue(a4File.readBytes().take(4).toByteArray().decodeToString() == "%PDF")
    }

    @Test
    fun settingsScreenAddsLanPrinterAndQueuesTestPrint() {
        composeRule.setContent {
            SupperPosTheme {
                var state by remember {
                    mutableStateOf(
                        SettingsUiState(
                            isLoading = false,
                            businessId = "b1",
                            branchId = "br1",
                            shopName = "Bismillah Store",
                            branchName = "Mirpur"
                        )
                    )
                }
                SettingsScreenContent(
                    state = state,
                    callbacks = SettingsCallbacks(
                        onAddPrinter = {
                            state = state.copy(editingPrinter = PrinterEditorState(), showPrinterDialog = true)
                        },
                        onSavePrinter = { editor ->
                            val printer = PrinterConfig(
                                id = "pr-1",
                                businessId = "b1",
                                branchId = "br1",
                                name = editor.name,
                                transportType = editor.transportType,
                                address = editor.address,
                                paperWidthMm = editor.paperWidthMm,
                                printAsImage = editor.printAsImage,
                                isDefaultReceipt = editor.isDefaultReceipt,
                                isKitchenPrinter = editor.isKitchenPrinter,
                                createdAt = 1L,
                                updatedAt = 1L
                            )
                            state = state.copy(
                                printers = state.printers + printer,
                                editingPrinter = null,
                                showPrinterDialog = false
                            )
                        },
                        onDismissPrinterDialog = {
                            state = state.copy(editingPrinter = null, showPrinterDialog = false)
                        },
                        onTestPrint = { printer ->
                            state = state.copy(
                                printJobs = state.printJobs + PrintJobSnapshot(
                                    id = "job-1",
                                    title = "Test: ${printer.name}",
                                    printerName = printer.name,
                                    status = PrintJobStatus.QUEUED,
                                    attempts = 0,
                                    maxAttempts = 3
                                )
                            )
                        }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("btn_add_printer").performClick()
        composeRule.onNodeWithTag("input_printer_name").performTextReplacement("Front Counter LAN")
        composeRule.onNodeWithTag("input_printer_address").performTextReplacement("192.168.1.50:9100")
        composeRule.onNodeWithTag("btn_save_printer").performClick()

        composeRule.onNodeWithTag("printer_card_Front Counter LAN").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_test_print_Front Counter LAN").performClick()

        composeRule.onNodeWithTag("print_queue_card").assertIsDisplayed()
        composeRule.onNodeWithText("Test: Front Counter LAN (Front Counter LAN)").assertIsDisplayed()
    }
}
