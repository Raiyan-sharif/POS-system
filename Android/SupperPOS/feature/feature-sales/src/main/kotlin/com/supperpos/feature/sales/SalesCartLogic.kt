package com.supperpos.feature.sales

import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.Coupon
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.HeldCartItem
import com.supperpos.core.model.Product
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.usecase.CalculateCartTotalsUseCase
import com.supperpos.core.model.usecase.CartCalculationRequest
import com.supperpos.core.model.usecase.CartDiscountInput
import com.supperpos.core.model.usecase.CartLineInput
import com.supperpos.core.model.usecase.CartTotalsResult
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object SalesCartLogic {

    private const val BASIS_POINTS_PER_PERCENT = 100L

    fun filterProducts(allProducts: List<Product>, query: String, categoryId: String?): List<Product> {
        val trimmed = query.trim()
        return allProducts.filter { p ->
            p.isActive &&
                (categoryId == null || p.categoryId == categoryId) &&
                (trimmed.isEmpty() || matchesQuery(p, trimmed))
        }
    }

    private fun matchesQuery(product: Product, query: String): Boolean = listOf(
        product.nameEn,
        product.nameBn,
        product.sku,
        product.primaryBarcode
    ).any { it.contains(query, ignoreCase = true) }

    fun addOrIncrementProduct(
        lines: List<SalesCartLine>,
        product: Product,
        taxRates: List<TaxRate>,
        quantityToAdd: Double = 1.0,
        overrideUnitPrice: Money? = null,
        allowDecimal: Boolean = false
    ): List<SalesCartLine> {
        val taxBps = taxRates.firstOrNull { it.id == product.taxRateId }?.rateBasisPoints ?: 0
        val existingIdx = lines.indexOfFirst { it.productId == product.id && it.variantId == null }
        return if (existingIdx >= 0 && overrideUnitPrice == null) {
            lines.mapIndexed { idx, line ->
                if (idx == existingIdx) {
                    line.copy(quantity = line.quantity + quantityToAdd)
                } else {
                    line
                }
            }
        } else {
            val effectivePrice = overrideUnitPrice ?: product.sellingPrice
            val newLine = SalesCartLine(
                key = if (overrideUnitPrice != null) "${product.id}_${System.nanoTime()}" else product.id,
                productId = product.id,
                name = product.nameEn,
                quantity = quantityToAdd,
                allowDecimal = allowDecimal,
                baseUnitPrice = product.sellingPrice,
                unitPrice = effectivePrice,
                costPrice = product.costPrice,
                taxRateBasisPoints = taxBps,
                trackStock = product.trackStock,
                trackBatchExpiry = product.trackBatchExpiry
            )
            lines + newLine
        }
    }

    fun incrementLine(lines: List<SalesCartLine>, key: String, delta: Double): List<SalesCartLine> =
        lines.mapNotNull { line ->
            if (line.key != key) {
                line
            } else {
                val nextQty = (line.quantity + delta)
                if (nextQty <= 0.0001) null else line.copy(quantity = nextQty)
            }
        }

    fun recalculate(state: SalesUiState): CartTotalsResult {
        val discountInput = parseDiscountInput(state.cartDiscountType, state.cartDiscountText)
        val couponInput = resolveCouponDiscount(state.appliedCoupon, state.cartLines)
        val serviceFixed = Money.parseMajorOrNull(state.serviceChargeText) ?: Money.ZERO
        return CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = state.cartLines.map { line ->
                    CartLineInput(
                        key = line.key,
                        unitPrice = line.unitPrice,
                        quantity = BigDecimal.valueOf(line.quantity),
                        discountType = line.discountType,
                        discountValue = line.discountValue,
                        taxRateBasisPoints = line.taxRateBasisPoints
                    )
                },
                cartDiscount = discountInput,
                couponDiscount = couponInput,
                taxMode = state.taxMode,
                serviceChargeFixed = serviceFixed,
                roundingMode = state.roundingOption
            )
        )
    }

    fun parseDiscountInput(type: DiscountType, text: String): CartDiscountInput {
        val raw = text.trim()
        if (raw.isEmpty()) return CartDiscountInput()
        return when (type) {
            DiscountType.PERCENTAGE -> {
                val pct = raw.toBigDecimalOrNull() ?: BigDecimal.ZERO
                val bps = pct.multiply(BigDecimal.valueOf(BASIS_POINTS_PER_PERCENT))
                    .setScale(0, RoundingMode.HALF_UP)
                    .toLong()
                    .coerceIn(0L, 10_000L)
                CartDiscountInput(DiscountType.PERCENTAGE, bps)
            }
            DiscountType.FIXED_AMOUNT -> {
                val money = Money.parseMajorOrNull(raw) ?: Money.ZERO
                CartDiscountInput(DiscountType.FIXED_AMOUNT, money.minorUnits.coerceAtLeast(0L))
            }
        }
    }

    private fun resolveCouponDiscount(coupon: Coupon?, lines: List<SalesCartLine>): CartDiscountInput {
        if (coupon == null || lines.isEmpty()) return CartDiscountInput()
        val lineSubMinor = lines.sumOf { (it.unitPrice * BigDecimal.valueOf(it.quantity)).minorUnits }
        return if (lineSubMinor < coupon.minSpend.minorUnits) {
            CartDiscountInput()
        } else {
            CartDiscountInput(coupon.discountType, coupon.discountValue)
        }
    }

    fun toCalculationRequest(state: SalesUiState): CartCalculationRequest {
        val serviceFixed = Money.parseMajorOrNull(state.serviceChargeText) ?: Money.ZERO
        return CartCalculationRequest(
            items = state.cartLines.map {
                CartLineInput(
                    key = it.key,
                    unitPrice = it.unitPrice,
                    quantity = BigDecimal.valueOf(it.quantity),
                    discountType = it.discountType,
                    discountValue = it.discountValue,
                    taxRateBasisPoints = it.taxRateBasisPoints
                )
            },
            cartDiscount = parseDiscountInput(state.cartDiscountType, state.cartDiscountText),
            couponDiscount = resolveCouponDiscount(state.appliedCoupon, state.cartLines),
            taxMode = state.taxMode,
            serviceChargeFixed = serviceFixed,
            roundingMode = state.roundingOption
        )
    }

    fun toHeldCartItems(lines: List<SalesCartLine>, heldCartId: String): List<HeldCartItem> =
        lines.mapIndexed { idx, line ->
            HeldCartItem(
                id = "${heldCartId}_$idx",
                heldCartId = heldCartId,
                productId = line.productId,
                variantId = line.variantId,
                quantity = line.quantity,
                overridePrice = if (line.unitPrice != line.baseUnitPrice) line.unitPrice else null,
                discount = Money(
                    if (line.discountType == DiscountType.FIXED_AMOUNT) line.discountValue else 0L
                ),
                note = line.note
            )
        }

    fun formatReceiptShareText(details: SaleDetails, shopName: String, config: MoneyFormatConfig): String =
        buildString {
            val s = details.sale
            val dateStr = SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.getDefault()).format(Date(s.createdAt))
            appendLine("=== $shopName ===")
            appendLine("Invoice: ${s.invoiceNumber}")
            appendLine("Date: $dateStr")
            details.customer?.let { appendLine("Customer: ${it.name} (${it.phone})") }
            appendLine("--------------------------------")
            details.items.forEach { item ->
                appendLine("${item.productName} x${item.quantity} = ${MoneyFormatter.format(item.lineTotal, config)}")
            }
            appendLine("--------------------------------")
            if (s.tax.minorUnits > 0L) appendLine("VAT/Tax: ${MoneyFormatter.format(s.tax, config)}")
            if (s.cartDiscount.minorUnits + s.itemDiscount.minorUnits > 0L) {
                val disc = Money(s.cartDiscount.minorUnits + s.itemDiscount.minorUnits)
                appendLine("Discount: -${MoneyFormatter.format(disc, config)}")
            }
            appendLine("TOTAL: ${MoneyFormatter.format(s.grandTotal, config)}")
            appendLine("Paid: ${MoneyFormatter.format(s.paid, config)}")
            if (s.change.minorUnits > 0L) appendLine("Change: ${MoneyFormatter.format(s.change, config)}")
            if (s.due.minorUnits > 0L) appendLine("Due (Baki): ${MoneyFormatter.format(s.due, config)}")
            appendLine("Thank you for shopping!")
        }

    fun computeEffectiveDiscountPercent(
        lines: List<SalesCartLine>,
        cartDiscountText: String,
        cartDiscountType: DiscountType
    ): Int {
        val baseTotal = lines.sumOf { (it.unitPrice * BigDecimal.valueOf(it.quantity)).minorUnits }
        if (baseTotal <= 0L) return 0
        val disc = parseDiscountInput(cartDiscountType, cartDiscountText)
        val cartDiscMinor = when (disc.type) {
            DiscountType.PERCENTAGE -> Money(baseTotal).percentageOf(disc.value.toInt()).minorUnits
            DiscountType.FIXED_AMOUNT -> disc.value
        }
        val lineDiscMinor = lines.sumOf { line ->
            val sub = line.unitPrice * BigDecimal.valueOf(line.quantity)
            if (line.discountType == DiscountType.PERCENTAGE) {
                sub.percentageOf(line.discountValue.toInt()).minorUnits
            } else {
                line.discountValue
            }
        }
        return (((cartDiscMinor + lineDiscMinor) * 100L) / baseTotal).toInt().coerceIn(0, 100)
    }
}
