package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.Customer
import com.supperpos.core.model.PaymentMethod

data class PaymentLineInput(val method: PaymentMethod, val amount: Money, val transactionRef: String = "")

sealed interface SplitPaymentValidationResult {
    data class Valid(
        val settledPayments: List<PaymentLineInput>,
        val totalPaid: Money,
        val change: Money,
        val due: Money
    ) : SplitPaymentValidationResult

    data class Invalid(val reason: String) : SplitPaymentValidationResult
}

/**
 * Validates split payments, change due for cash tenders, partial payment to customer due (Baki),
 * and customer credit limit enforcement.
 * Enforces Section 2.3: Change can only come from cash. Non-cash payments exceeding total are rejected.
 */
object SplitPaymentValidator {

    fun validate(
        grandTotal: Money,
        payments: List<PaymentLineInput>,
        customer: Customer?,
        allowPartialAsDue: Boolean = true
    ): SplitPaymentValidationResult {
        if (grandTotal.minorUnits == 0L) {
            return SplitPaymentValidationResult.Valid(
                settledPayments = listOf(PaymentLineInput(PaymentMethod.CASH, Money.ZERO)),
                totalPaid = Money.ZERO,
                change = Money.ZERO,
                due = Money.ZERO
            )
        }
        val lineError = validateLines(grandTotal, payments)
        return if (lineError != null) {
            SplitPaymentValidationResult.Invalid(lineError)
        } else {
            validatePositiveGrandTotal(grandTotal, payments, customer, allowPartialAsDue)
        }
    }

    private fun validatePositiveGrandTotal(
        grandTotal: Money,
        payments: List<PaymentLineInput>,
        customer: Customer?,
        allowPartialAsDue: Boolean
    ): SplitPaymentValidationResult {
        val nonDuePayments = payments.filter { it.method != PaymentMethod.DUE && it.amount.minorUnits > 0L }
        val explicitDueMinor = payments.filter { it.method == PaymentMethod.DUE }.sumOf { it.amount.minorUnits }
        val cashTenderedMinor = nonDuePayments.filter { it.method == PaymentMethod.CASH }
            .sumOf { it.amount.minorUnits }
        val digitalPaidMinor = nonDuePayments.filter { it.method != PaymentMethod.CASH }
            .sumOf { it.amount.minorUnits }

        val nonCashTotal = digitalPaidMinor + explicitDueMinor
        val immediateTenderMinor = cashTenderedMinor + digitalPaidMinor
        val remainingBeforeExplicitDue = (grandTotal.minorUnits - immediateTenderMinor).coerceAtLeast(0L)
        val effectiveDueMinor = if (allowPartialAsDue) {
            maxOf(explicitDueMinor, remainingBeforeExplicitDue)
        } else {
            explicitDueMinor
        }
        val changeMinor = (immediateTenderMinor + explicitDueMinor - grandTotal.minorUnits).coerceAtLeast(0L)

        val balanceError = if (nonCashTotal > grandTotal.minorUnits) {
            "Non-cash payments exceed grand total"
        } else {
            validateBalanceAndCreditLimit(
                grandTotal = grandTotal,
                immediateTenderMinor = immediateTenderMinor,
                effectiveDueMinor = effectiveDueMinor,
                customer = customer,
                allowPartialAsDue = allowPartialAsDue
            )
        }
        return if (balanceError != null) {
            SplitPaymentValidationResult.Invalid(balanceError)
        } else {
            val netCashMinor = (cashTenderedMinor - changeMinor).coerceAtLeast(0L)
            val adjustedPayments = nonDuePayments.map { line ->
                if (line.method == PaymentMethod.CASH) {
                    line.copy(amount = Money(netCashMinor))
                } else {
                    line
                }
            }
            val normalized = if (effectiveDueMinor > 0L) {
                adjustedPayments + PaymentLineInput(PaymentMethod.DUE, Money(effectiveDueMinor))
            } else {
                adjustedPayments
            }
            SplitPaymentValidationResult.Valid(
                settledPayments = normalized,
                totalPaid = Money(immediateTenderMinor),
                change = Money(changeMinor),
                due = Money(effectiveDueMinor)
            )
        }
    }

    private fun validateLines(grandTotal: Money, payments: List<PaymentLineInput>): String? = when {
        payments.isEmpty() -> "Add at least one payment method"
        payments.any { it.amount.minorUnits < 0L } -> "Payment amount cannot be negative"
        payments.all { it.amount.minorUnits == 0L } -> "Payment total must be greater than zero"
        grandTotal.minorUnits < 0L -> "Invalid grand total"
        else -> null
    }

    private fun validateBalanceAndCreditLimit(
        grandTotal: Money,
        immediateTenderMinor: Long,
        effectiveDueMinor: Long,
        customer: Customer?,
        allowPartialAsDue: Boolean
    ): String? {
        val creditExceeded = effectiveDueMinor > 0L &&
            customer != null &&
            customer.creditLimit.minorUnits > 0L &&
            (customer.currentDue.minorUnits + effectiveDueMinor) > customer.creditLimit.minorUnits
        return when {
            !allowPartialAsDue && immediateTenderMinor + effectiveDueMinor < grandTotal.minorUnits ->
                "Payment total is less than grand total"
            effectiveDueMinor > 0L && customer == null -> "Attach a customer to sell on due (Baki)"
            creditExceeded -> "Customer credit limit exceeded"
            else -> null
        }
    }
}
