package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReturnEligibilityCalculatorTest {

    private fun saleDetails(alreadyReturned: Double = 0.0, isVoided: Boolean = false): SaleDetails {
        val sale = Sale(
            id = "s1",
            businessId = "b1",
            branchId = "br1",
            invoiceNumber = "DHK1-D01-261214-0001",
            shiftId = "sh1",
            subtotal = Money.fromMajor(400),
            itemDiscount = Money.ZERO,
            cartDiscount = Money.ZERO,
            tax = Money.ZERO,
            serviceCharge = Money.ZERO,
            rounding = Money.ZERO,
            grandTotal = Money.fromMajor(400),
            paid = Money.fromMajor(400),
            change = Money.ZERO,
            due = Money.ZERO,
            isVoided = isVoided,
            createdAt = 1L,
            updatedAt = 1L
        )
        val item = SaleItem(
            id = "si-1",
            saleId = "s1",
            businessId = "b1",
            branchId = "br1",
            productId = "p1",
            productName = "Rice",
            quantity = 4.0,
            unitPrice = Money.fromMajor(100),
            costPrice = Money.fromMajor(80),
            discount = Money.ZERO,
            tax = Money.ZERO,
            lineTotal = Money.fromMajor(400)
        )
        return SaleDetails(
            sale = sale,
            items = listOf(item),
            payments = emptyList(),
            returnedQtyBySaleItemId = if (alreadyReturned > 0.0) mapOf("si-1" to alreadyReturned) else emptyMap()
        )
    }

    @Test
    fun `allows partial return up to remaining quantity and blocks over-return`() {
        val valid = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetails(alreadyReturned = 1.0),
            requests = listOf(ReturnLineRequest("si-1", quantity = 2.0, restock = true))
        )
        assertTrue(valid is ReturnValidationResult.Valid)
        assertEquals(Money.fromMajor(200), (valid as ReturnValidationResult.Valid).totalRefund)

        val exceeded = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetails(alreadyReturned = 3.0),
            requests = listOf(ReturnLineRequest("si-1", quantity = 1.5, restock = true))
        )
        assertTrue(exceeded is ReturnValidationResult.Invalid)
    }

    @Test
    fun `rejects returns on voided sale`() {
        val res = ReturnEligibilityCalculator.validateAndCalculate(
            saleDetails = saleDetails(isVoided = true),
            requests = listOf(ReturnLineRequest("si-1", quantity = 1.0))
        )
        assertTrue(res is ReturnValidationResult.Invalid)
    }
}
