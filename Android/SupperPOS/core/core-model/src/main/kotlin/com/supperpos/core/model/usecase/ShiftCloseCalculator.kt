package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.CashMovement
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SalePayment
import com.supperpos.core.model.SaleReturn
import com.supperpos.core.model.Shift

data class ShiftSummaryReport(
    val shiftId: String,
    val openingCash: Money,
    val totalSalesCount: Int,
    val voidedSalesCount: Int,
    val grossSales: Money,
    val totalReturns: Money,
    val netSales: Money,
    val paymentTotals: Map<PaymentMethod, Money>,
    val cashIn: Money,
    val cashOut: Money,
    val cashRefunds: Money,
    val expectedCashInDrawer: Money,
    val countedCash: Money?,
    val overShort: Money?
)

/**
 * Pure Kotlin calculator for X-reports (mid-shift) and Z-reports (shift close reconciliation).
 */
object ShiftCloseCalculator {

    fun calculate(
        shift: Shift,
        sales: List<Sale>,
        payments: List<SalePayment>,
        returns: List<SaleReturn>,
        cashMovements: List<CashMovement>,
        countedCash: Money? = shift.countedCash
    ): ShiftSummaryReport {
        val activeSales = sales.filterNot { it.isVoided }
        val activeSaleById = activeSales.associateBy { it.id }
        val voidedCount = sales.count { it.isVoided }

        val methodMinor = PaymentMethod.entries.associateWith { 0L }.toMutableMap()
        payments.forEach { payment ->
            if (payment.saleId in activeSaleById) {
                methodMinor[payment.method] = (methodMinor[payment.method] ?: 0L) + payment.amount.minorUnits
            }
        }
        // Adjust CASH tender down by cash change returned to customers so method total reflects net cash kept.
        val totalChangeMinor = activeSales.sumOf { it.change.minorUnits }
        methodMinor[PaymentMethod.CASH] = ((methodMinor[PaymentMethod.CASH] ?: 0L) - totalChangeMinor)
            .coerceAtLeast(0L)

        val cashInMinor = cashMovements.filter { it.isCashIn }.sumOf { it.amount.minorUnits }
        val cashOutMinor = cashMovements.filterNot { it.isCashIn }.sumOf { it.amount.minorUnits }
        val cashRefundsMinor = returns
            .filter { it.refundMethod == PaymentMethod.CASH }
            .sumOf { it.refundTotal.minorUnits }

        val netCashSalesMinor = methodMinor[PaymentMethod.CASH] ?: 0L
        val expectedCashMinor = shift.openingCash.minorUnits +
            netCashSalesMinor +
            cashInMinor -
            cashOutMinor -
            cashRefundsMinor

        val grossSalesMinor = activeSales.sumOf { it.grandTotal.minorUnits }
        val returnsMinor = returns.sumOf { it.refundTotal.minorUnits }
        val overShort = countedCash?.let { Money(it.minorUnits - expectedCashMinor) }

        return ShiftSummaryReport(
            shiftId = shift.id,
            openingCash = shift.openingCash,
            totalSalesCount = activeSales.size,
            voidedSalesCount = voidedCount,
            grossSales = Money(grossSalesMinor),
            totalReturns = Money(returnsMinor),
            netSales = Money((grossSalesMinor - returnsMinor).coerceAtLeast(0L)),
            paymentTotals = methodMinor.mapValues { Money(it.value) },
            cashIn = Money(cashInMinor),
            cashOut = Money(cashOutMinor),
            cashRefunds = Money(cashRefundsMinor),
            expectedCashInDrawer = Money(expectedCashMinor),
            countedCash = countedCash,
            overShort = overShort
        )
    }
}
