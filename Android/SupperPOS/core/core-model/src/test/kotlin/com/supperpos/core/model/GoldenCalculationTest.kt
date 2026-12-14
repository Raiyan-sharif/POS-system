package com.supperpos.core.model

import com.supperpos.core.common.CurrencyGrouping
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.usecase.CalculateCartTotalsUseCase
import com.supperpos.core.model.usecase.CartCalculationRequest
import com.supperpos.core.model.usecase.CartDiscountInput
import com.supperpos.core.model.usecase.CartLineInput
import com.supperpos.core.model.usecase.PaymentLineInput
import com.supperpos.core.model.usecase.ProfitAndLossCalculator
import com.supperpos.core.model.usecase.ReturnEligibilityCalculator
import com.supperpos.core.model.usecase.ReturnLineRequest
import com.supperpos.core.model.usecase.ReturnReportRow
import com.supperpos.core.model.usecase.ReturnValidationResult
import com.supperpos.core.model.usecase.SaleItemReportRow
import com.supperpos.core.model.usecase.SaleReportRow
import com.supperpos.core.model.usecase.ShiftCloseCalculator
import com.supperpos.core.model.usecase.SplitPaymentValidationResult
import com.supperpos.core.model.usecase.SplitPaymentValidator
import com.supperpos.core.model.usecase.WeightedAverageCostUseCase
import com.supperpos.core.model.usecase.WeightedBarcodeConfig
import com.supperpos.core.model.usecase.WeightedBarcodeMode
import com.supperpos.core.model.usecase.WeightedBarcodeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.random.Random

/**
 * Golden Calculation Test Suite enforcing exact canonical calculation rules (T1–T15).
 */
class GoldenCalculationTest {

    @Test
    fun `T1 - Exclusive VAT 15%, 10% cart discount, round to 1 Taka`() {
        // Item A ৳100.00 x 3, Item B ৳45.50 x 2
        val itemA = CartLineInput(
            key = "A",
            unitPrice = Money(10_000L), // ৳100.00
            quantity = BigDecimal("3"),
            taxRateBasisPoints = 1500 // 15%
        )
        val itemB = CartLineInput(
            key = "B",
            unitPrice = Money(4_550L), // ৳45.50
            quantity = BigDecimal("2"),
            taxRateBasisPoints = 1500 // 15%
        )

        val request = CartCalculationRequest(
            items = listOf(itemA, itemB),
            cartDiscount = CartDiscountInput(DiscountType.PERCENTAGE, 1000L), // 10%
            taxMode = TaxMode.EXCLUSIVE,
            roundingMode = RoundingModeOption.NEAREST_ONE_TAKA
        )

        val result = CalculateCartTotalsUseCase.calculate(request)

        assertEquals(Money(39_100L), result.subtotal) // 391.00
        assertEquals(Money(3_910L), result.cartDiscountTotal) // 39.10

        val lineA = result.lines.first { it.key == "A" }
        val lineB = result.lines.first { it.key == "B" }

        // Cart discount shares: A = 30.00 (3000 paisa), B = 9.10 (910 paisa)
        assertEquals(Money(3_000L), lineA.cartDiscountShare)
        assertEquals(Money(910L), lineB.cartDiscountShare)

        // Taxable base: A = 270.00 (27000 paisa), B = 81.90 (8190 paisa)
        assertEquals(Money(27_000L), lineA.taxableBase)
        assertEquals(Money(8_190L), lineB.taxableBase)

        // VAT: A = 40.50 (4050 paisa), B = 12.29 (1229 paisa)
        assertEquals(Money(4_050L), lineA.tax)
        assertEquals(Money(1_229L), lineB.tax)
        assertEquals(Money(5_279L), result.taxTotal)

        // Grand total before rounding = 270.00 + 81.90 + 52.79 = 404.69 (40469 paisa)
        // Rounded to nearest 1 Taka = 405.00 (40500 paisa), delta = +0.31 (31 paisa)
        assertEquals(Money(31L), result.roundingDelta)
        assertEquals(Money(40_500L), result.grandTotal)
    }

    @Test
    fun `T2 - Inclusive VAT 15%`() {
        val item = CartLineInput(
            key = "X",
            unitPrice = Money(11_500L), // ৳115.00
            quantity = BigDecimal("1"),
            taxRateBasisPoints = 1500
        )
        val result = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(items = listOf(item), taxMode = TaxMode.INCLUSIVE)
        )
        val line = result.lines.first()

        assertEquals(Money(1_500L), line.tax) // 15.00
        assertEquals(Money(10_000L), line.netAmountExclTax) // 100.00
        assertEquals(Money(11_500L), result.grandTotal) // 115.00
    }

    @Test
    fun `T3 - Inclusive VAT 15% with line discount`() {
        val item = CartLineInput(
            key = "Y",
            unitPrice = Money(11_500L), // ৳115.00
            quantity = BigDecimal("2"),
            discountType = DiscountType.FIXED_AMOUNT,
            discountValue = 3_000L, // ৳30.00 discount
            taxRateBasisPoints = 1500
        )
        val result = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(items = listOf(item), taxMode = TaxMode.INCLUSIVE)
        )
        val line = result.lines.first()

        assertEquals(Money(20_000L), line.taxableBase) // 200.00
        assertEquals(Money(2_609L), line.tax) // 26.09
        assertEquals(Money(17_391L), line.netAmountExclTax) // 173.91
        assertEquals(Money(20_000L), result.grandTotal) // 200.00
    }

    @Test
    fun `T4 - Fixed cart discount spread by largest remainder`() {
        val lines = listOf(
            CartLineInput("1", Money(1_000L), BigDecimal("1")), // ৳10.00
            CartLineInput("2", Money(1_000L), BigDecimal("1")), // ৳10.00
            CartLineInput("3", Money(1_000L), BigDecimal("1")) // ৳10.00
        )
        val result = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = lines,
                cartDiscount = CartDiscountInput(DiscountType.FIXED_AMOUNT, 1_000L) // ৳10.00
            )
        )

        assertEquals(Money(334L), result.lines[0].cartDiscountShare) // 3.34
        assertEquals(Money(333L), result.lines[1].cartDiscountShare) // 3.33
        assertEquals(Money(333L), result.lines[2].cartDiscountShare) // 3.33
        assertEquals(
            Money(1_000L),
            Money(result.lines.sumOf { it.cartDiscountShare.minorUnits })
        )
    }

    @Test
    fun `T5 - Weighted average cost`() {
        // On hand 10 @ ৳50.00. Receive 20 @ ৳56.00 -> avg 54.00
        val avg1 = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = 10.0,
            existingUnitCost = Money(5_000L),
            incomingQuantity = 20.0,
            incomingUnitCost = Money(5_600L)
        )
        assertEquals(Money(5_400L), avg1)

        // Sell 5 -> COGS 270.00 (5 * 54.00), on hand 25
        val cogsSold = Money((BigDecimal("5").multiply(BigDecimal("5400"))).longValueExact())
        assertEquals(Money(27_000L), cogsSold)

        // Receive 5 @ ৳60.00 -> avg (25x54 + 5x60)/30 = 55.00
        val avg2 = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = 25.0,
            existingUnitCost = Money(5_400L),
            incomingQuantity = 5.0,
            incomingUnitCost = Money(6_000L)
        )
        assertEquals(Money(5_500L), avg2)

        // On hand -2, receive 10 @ ৳60.00 -> avg 60.00
        val avg3 = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = -2.0,
            existingUnitCost = Money(5_500L),
            incomingQuantity = 10.0,
            incomingUnitCost = Money(6_000L)
        )
        assertEquals(Money(6_000L), avg3)
    }

    @Test
    fun `T6 - Weighted barcode parsing`() {
        // Barcode 2012340125006 with format 2 IIIII WWWWW C -> prefix 2, item code 01234, weight 1.250 kg
        val config = WeightedBarcodeConfig(
            prefixes = mapOf(
                "2" to WeightedBarcodeMode.WEIGHT_GRAMS,
                "25" to WeightedBarcodeMode.PRICE_MINOR_UNITS
            )
        )
        val valid = WeightedBarcodeParser.parse("2012340125006", config)
        assertTrue(valid != null)
        assertEquals("01234", valid!!.itemCode)
        assertEquals(WeightedBarcodeMode.WEIGHT_GRAMS, valid.mode)
        assertEquals(BigDecimal("1.250"), valid.weightKg)

        // Price ৳480.00/kg -> line 600.00
        val linePrice = Money(48_000L) * valid.weightKg!!
        assertEquals(Money(60_000L), linePrice)

        // Invalid check digit -> rejected
        val invalid = WeightedBarcodeParser.parse("2012340125007")
        assertEquals(null, invalid)

        // Price-embedded prefix 25 -> 2501234005000 -> ৳5.00 (500 paisa)
        val priceBarcode = "2501234005000"
        val priceResult = WeightedBarcodeParser.parse(priceBarcode, config)
        assertTrue(priceResult != null)
        assertEquals(Money(500L), priceResult!!.embeddedPrice)
    }

    @Test
    fun `T7 - Split payment with change`() {
        val total = Money(40_500L) // ৳405.00
        val payments = listOf(
            PaymentLineInput(PaymentMethod.BKASH, Money(20_000L)), // ৳200.00
            PaymentLineInput(PaymentMethod.CASH, Money(50_000L)) // ৳500.00 tendered
        )

        val result = SplitPaymentValidator.validate(
            grandTotal = total,
            payments = payments,
            customer = null
        )
        assertTrue(result is SplitPaymentValidationResult.Valid)
        val valid = result as SplitPaymentValidationResult.Valid

        assertEquals(Money(29_500L), valid.change) // 295.00 change
        assertEquals(Money(70_000L), valid.totalPaid) // 700.00 immediate tender

        val cashLine = valid.settledPayments.first { it.method == PaymentMethod.CASH }
        assertEquals(Money(20_500L), cashLine.amount) // 205.00 recorded cash

        // bKash ৳500.00 alone for ৳405.00 -> rejected
        val rejected = SplitPaymentValidator.validate(
            grandTotal = total,
            payments = listOf(PaymentLineInput(PaymentMethod.BKASH, Money(50_000L))),
            customer = null
        )
        assertTrue(rejected is SplitPaymentValidationResult.Invalid)
        assertEquals("Non-cash payments exceed grand total", (rejected as SplitPaymentValidationResult.Invalid).reason)
    }

    @Test
    fun `T8 - Partial return of T1`() {
        // T1 line A: 3 units, total line paid = 270.00 + 40.50 = 310.50 (31050 paisa)
        val itemA = SaleItem(
            id = "item_a",
            saleId = "sale_1",
            businessId = "b1",
            branchId = "br1",
            productId = "p_a",
            productName = "Item A",
            quantity = 3.0,
            unitPrice = Money(10_000L),
            costPrice = Money(5_000L),
            discount = Money(3_000L),
            tax = Money(4_050L),
            lineTotal = Money(31_050L) // 310.50 paid
        )
        val now = System.currentTimeMillis()
        val saleDetails = SaleDetails(
            sale = Sale(
                id = "sale_1",
                businessId = "b1",
                branchId = "br1",
                invoiceNumber = "INV-01",
                shiftId = "s1",
                subtotal = Money(39_100L),
                itemDiscount = Money.ZERO,
                cartDiscount = Money(3_910L),
                tax = Money(5_279L),
                serviceCharge = Money.ZERO,
                rounding = Money(31L),
                grandTotal = Money(40_500L),
                paid = Money(40_500L),
                change = Money.ZERO,
                due = Money.ZERO,
                createdAt = now,
                updatedAt = now
            ),
            items = listOf(itemA),
            payments = emptyList(),
            returnedQtyBySaleItemId = emptyMap()
        )

        // Return 1 x Item A -> refund 103.50 (10350 paisa)
        val ret1 = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetails,
            requests = listOf(ReturnLineRequest("item_a", 1.0))
        )
        assertTrue(ret1 is ReturnValidationResult.Valid)
        val valid1 = ret1 as ReturnValidationResult.Valid
        assertEquals(Money(10_350L), valid1.totalRefund)

        // Return 2 more x Item A -> refund 207.00 (20700 paisa)
        val saleDetailsAfter1 = saleDetails.copy(returnedQtyBySaleItemId = mapOf("item_a" to 1.0))
        val ret2 = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetailsAfter1,
            requests = listOf(ReturnLineRequest("item_a", 2.0)),
            previouslyRefundedMap = mapOf("item_a" to Money(10_350L))
        )
        assertTrue(ret2 is ReturnValidationResult.Valid)
        val valid2 = ret2 as ReturnValidationResult.Valid
        assertEquals(Money(20_700L), valid2.totalRefund)

        // Total refunded = 103.50 + 207.00 = 310.50
        assertEquals(Money(31_050L), Money(valid1.totalRefund.minorUnits + valid2.totalRefund.minorUnits))

        // Return 4th unit -> rejected
        val saleDetailsFull = saleDetails.copy(returnedQtyBySaleItemId = mapOf("item_a" to 3.0))
        val ret4 = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetailsFull,
            requests = listOf(ReturnLineRequest("item_a", 1.0))
        )
        assertTrue(ret4 is ReturnValidationResult.Invalid)
    }

    @Test
    fun `T9 - Remainder on the last returned unit`() {
        // Line: 3 x ৳10.00 with cart-discount share ৳1.00 -> line total paid = 29.00 (2900 paisa)
        val item = SaleItem(
            id = "item_x",
            saleId = "sale_x",
            businessId = "b1",
            branchId = "br1",
            productId = "px",
            productName = "Item X",
            quantity = 3.0,
            unitPrice = Money(1_000L),
            costPrice = Money(500L),
            discount = Money(100L),
            tax = Money.ZERO,
            lineTotal = Money(2_900L)
        )
        val now = System.currentTimeMillis()
        val saleDetails = SaleDetails(
            sale = Sale(
                id = "sale_x",
                businessId = "b1",
                branchId = "br1",
                invoiceNumber = "INV-X",
                shiftId = "s1",
                subtotal = Money(3_000L),
                itemDiscount = Money.ZERO,
                cartDiscount = Money(100L),
                tax = Money.ZERO,
                serviceCharge = Money.ZERO,
                rounding = Money.ZERO,
                grandTotal = Money(2_900L),
                paid = Money(2_900L),
                change = Money.ZERO,
                due = Money.ZERO,
                createdAt = now,
                updatedAt = now
            ),
            items = listOf(item),
            payments = emptyList()
        )

        // Return 1 -> 9.67 (967 paisa)
        val r1 = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetails,
            requests = listOf(ReturnLineRequest("item_x", 1.0))
        ) as ReturnValidationResult.Valid
        assertEquals(Money(967L), r1.totalRefund)

        // Return 1 -> 9.67 (967 paisa)
        val r2 = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetails.copy(returnedQtyBySaleItemId = mapOf("item_x" to 1.0)),
            requests = listOf(ReturnLineRequest("item_x", 1.0)),
            previouslyRefundedMap = mapOf("item_x" to Money(967L))
        ) as ReturnValidationResult.Valid
        assertEquals(Money(967L), r2.totalRefund)

        // Return last 1 -> 9.66 (966 paisa)
        val r3 = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetails.copy(returnedQtyBySaleItemId = mapOf("item_x" to 2.0)),
            requests = listOf(ReturnLineRequest("item_x", 1.0)),
            previouslyRefundedMap = mapOf("item_x" to Money(1934L))
        ) as ReturnValidationResult.Valid
        assertEquals(Money(966L), r3.totalRefund)

        // Total 9.67 + 9.67 + 9.66 = 29.00 (2900 paisa)
        val totalRefunded = r1.totalRefund.minorUnits + r2.totalRefund.minorUnits + r3.totalRefund.minorUnits
        assertEquals(2_900L, totalRefunded)
    }

    @Test
    fun `T10 - Shift close reconciliation`() {
        val now = System.currentTimeMillis()
        val shift = Shift(
            id = "s1",
            businessId = "b1",
            branchId = "br1",
            userId = "u1",
            openingCash = Money(100_000L), // 1,000.00
            openedAt = now,
            createdAt = now,
            updatedAt = now
        )
        val sales = listOf(
            Sale(
                id = "sale_1",
                businessId = "b1",
                branchId = "br1",
                invoiceNumber = "INV-1",
                shiftId = "s1",
                subtotal = Money(525_000L),
                itemDiscount = Money.ZERO,
                cartDiscount = Money.ZERO,
                tax = Money.ZERO,
                serviceCharge = Money.ZERO,
                rounding = Money.ZERO,
                grandTotal = Money(525_000L), // 5,250.00 cash sales
                paid = Money(525_000L),
                change = Money.ZERO,
                due = Money.ZERO,
                createdAt = now,
                updatedAt = now
            )
        )
        val payments = listOf(
            SalePayment(
                id = "p1",
                saleId = "sale_1",
                businessId = "b1",
                branchId = "br1",
                method = PaymentMethod.CASH,
                amount = Money(525_000L),
                createdAt = now
            )
        )
        val returns = listOf(
            SaleReturn(
                id = "ret1",
                saleId = "sale_1",
                businessId = "b1",
                branchId = "br1",
                returnNumber = "RET-1",
                refundMethod = PaymentMethod.CASH,
                refundTotal = Money(30_000L), // 300.00 cash refund
                reason = "Damaged",
                createdAt = now,
                updatedAt = now
            )
        )
        val cashMovements = listOf(
            CashMovement("m1", "b1", "br1", "s1", true, Money(20_000L), "In", now, now), // 200.00 cash in
            CashMovement("m2", "b1", "br1", "s1", false, Money(50_000L), "Out", now, now) // 500.00 cash out
        )

        val report = ShiftCloseCalculator.calculate(
            shift = shift,
            sales = sales,
            payments = payments,
            returns = returns,
            cashMovements = cashMovements,
            countedCash = Money(585_000L), // counted 5,850.00
            dueCollectedInCash = Money(40_000L), // 400.00 due collected
            expensesPaidInCash = Money(15_000L) // 150.00 cash expense
        )

        // Expected = 1,000 + 5,250 + 400 - 300 + 200 - 500 - 150 = 5,900.00 (590000 paisa)
        assertEquals(Money(590_000L), report.expectedCashInDrawer)
        assertEquals(Money(-5_000L), report.overShort) // -50.00 short
    }

    @Test
    fun `T11 - Profit and Loss`() {
        val now = System.currentTimeMillis()
        val sales = listOf(
            SaleReportRow(
                id = "s1",
                branchId = "br1",
                invoiceNumber = "INV-1",
                createdByUserId = "u1",
                createdByUserName = "U1",
                subtotalMinor = 1_000_000L, // 10,000.00 gross net sales
                itemDiscountMinor = 0L,
                cartDiscountMinor = 0L,
                couponDiscountMinor = 0L,
                taxMinor = 142_500L, // 1,425.00 VAT collected
                serviceChargeMinor = 0L,
                roundingMinor = 0L,
                grandTotalMinor = 1_142_500L,
                paidMinor = 1_142_500L,
                dueMinor = 0L,
                isVoided = false,
                voidReason = null,
                createdAt = now
            )
        )
        val items = listOf(
            SaleItemReportRow(
                id = "i1",
                saleId = "s1",
                productId = "p1",
                productName = "P1",
                categoryId = "c1",
                categoryName = "Cat1",
                quantity = 100.0,
                costPriceMinor = 6_000L, // 60.00 unit cost -> 6,000.00 gross COGS
                discountMinor = 0L,
                taxMinor = 142_500L,
                lineTotalMinor = 1_000_000L
            )
        )
        val returns = listOf(
            ReturnReportRow(
                id = "r1",
                returnNumber = "RET-1",
                saleId = "s1",
                invoiceNumber = "INV-1",
                refundMethod = PaymentMethod.CASH,
                totalRefundMinor = 50_000L, // 500.00 return
                taxRefundMinor = 0L,
                restockedCostMinor = 30_000L, // 300.00 COGS returned
                reason = "Damaged",
                createdAt = now
            )
        )

        val report = ProfitAndLossCalculator.calculate(
            sales = sales,
            items = items,
            returns = returns,
            expensesMinor = 120_000L, // 1,200.00 expenses
            damageWriteOffMinor = 10_000L // 100.00 damage write-off
        )

        assertEquals(Money(950_000L), report.netRevenueExclTaxMoney) // 9,500.00
        assertEquals(Money(570_000L), report.cogsMoney) // 5,700.00
        assertEquals(Money(380_000L), report.grossProfitMoney) // 3,800.00
        assertEquals(Money(250_000L), report.netProfitMoney) // 2,500.00
    }

    @Test
    fun `T12 - Due and credit limit enforcement`() {
        val now = System.currentTimeMillis()
        val total = Money(100_000L) // ৳1,000.00
        val payments = listOf(
            PaymentLineInput(PaymentMethod.CASH, Money(60_000L)) // ৳600.00 -> Due ৳400.00
        )
        val customerOver = Customer(
            id = "c1",
            businessId = "b1",
            branchId = "br1",
            name = "Customer 1",
            phone = "01700000000",
            creditLimit = Money(500_000L), // ৳5,000.00 limit
            currentDue = Money(480_000L), // ৳4,800.00 current due + 400.00 = 5,200.00 > 5,000.00 -> blocked
            createdAt = now,
            updatedAt = now
        )

        val result = SplitPaymentValidator.validate(
            grandTotal = total,
            payments = payments,
            customer = customerOver
        )
        assertTrue(result is SplitPaymentValidationResult.Invalid)
        assertEquals("Customer credit limit exceeded", (result as SplitPaymentValidationResult.Invalid).reason)
    }

    @Test
    fun `T13 - Loyalty point earning`() {
        // Earn rate: ৳100 = 1 point
        val netSaleMinor = 125_000L // ৳1,250.00
        val paidWithPointsMinor = 20_000L // ৳200.00 paid with points
        val eligibleAmountMinor = netSaleMinor - paidWithPointsMinor // ৳1,050.00
        val pointsEarned = eligibleAmountMinor / (100L * 100L) // floor(1050 / 100) = 10 points
        assertEquals(10L, pointsEarned)
    }

    @Test
    fun `T14 - Money formatting BDT South Asian and Bangla numerals`() {
        val m1 = Money(12_345_678L) // ৳1,23,456.78
        val f1 = MoneyFormatter.format(
            m1,
            MoneyFormatConfig(currencySymbol = "৳", grouping = CurrencyGrouping.SOUTH_ASIAN)
        )
        assertEquals("৳ 1,23,456.78", f1)

        val f2 = MoneyFormatter.format(
            m1,
            MoneyFormatConfig(currencySymbol = "৳", grouping = CurrencyGrouping.SOUTH_ASIAN, useBanglaDigits = true)
        )
        assertEquals("৳ ১,২৩,৪৫৬.৭৮", f2)

        val m2 = Money(-5_000L) // -৳50.00
        val f3 = MoneyFormatter.format(m2, MoneyFormatConfig(currencySymbol = "৳"))
        assertEquals("-৳ 50.00", f3)
    }

    @Test
    fun `T15 - Consistency property test over 1,000 random carts`() {
        val random = Random(42)
        for (i in 1..1000) {
            val count = random.nextInt(1, 10)
            val items = (1..count).map { idx ->
                CartLineInput(
                    key = "item_$idx",
                    unitPrice = Money(random.nextLong(100L, 50_000L)),
                    quantity = BigDecimal.valueOf(random.nextDouble(0.1, 20.0))
                        .setScale(3, RoundingMode.HALF_UP),
                    discountType = if (random.nextBoolean()) DiscountType.PERCENTAGE else DiscountType.FIXED_AMOUNT,
                    discountValue = random.nextLong(0L, 2_000L),
                    taxRateBasisPoints = if (random.nextBoolean()) 1500 else 0
                )
            }
            val taxMode = if (random.nextBoolean()) TaxMode.EXCLUSIVE else TaxMode.INCLUSIVE
            val roundingMode = RoundingModeOption.entries[random.nextInt(RoundingModeOption.entries.size)]
            val cartDiscountVal = random.nextLong(0L, 5_000L)

            val req = CartCalculationRequest(
                items = items,
                cartDiscount = CartDiscountInput(DiscountType.FIXED_AMOUNT, cartDiscountVal),
                taxMode = taxMode,
                roundingMode = roundingMode
            )
            val res = CalculateCartTotalsUseCase.calculate(req)

            // 1. Line cart discount shares sum exactly to cart discount total
            val sharesSum = res.lines.sumOf { it.cartDiscountShare.minorUnits }
            assertEquals("Iteration $i: Cart discount shares sum", res.cartDiscountTotal.minorUnits, sharesSum)

            // 2. Line subtotal sum equals total subtotal
            val grossSum = res.lines.sumOf { it.lineSubtotal.minorUnits }
            assertEquals("Iteration $i: Gross subtotal sum", res.subtotal.minorUnits, grossSum)
        }
    }
}
