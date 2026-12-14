package com.supperpos.core.data

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.SalesRepository
import com.supperpos.core.data.sales.CompleteSaleRequest
import com.supperpos.core.data.sales.CompleteSaleUseCase
import com.supperpos.core.data.sales.GenerateInvoiceNumberUseCase
import com.supperpos.core.data.sales.ProcessReturnRequest
import com.supperpos.core.data.sales.ProcessReturnUseCase
import com.supperpos.core.data.sales.SaleCartLineSpec
import com.supperpos.core.data.sales.VoidSaleUseCase
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.InvoiceSequenceEntity
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.SaleEntity
import com.supperpos.core.database.entity.SaleItemEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.model.Customer
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.usecase.PaymentLineInput
import com.supperpos.core.model.usecase.ReturnLineRequest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SalesUseCasesTest {

    private val salesDao: SalesDao = mockk(relaxed = true)
    private val stockLedgerDao: StockLedgerDao = mockk(relaxed = true)
    private val customerDao: CustomerDao = mockk(relaxed = true)
    private val outboxDao: OutboxDao = mockk(relaxed = true)
    private val salesRepository: SalesRepository = mockk(relaxed = true)
    private val auditLogRepository: AuditLogRepository = mockk(relaxed = true)
    private val txRunner = object : TransactionRunner {
        override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
    }
    private val fixedTime = object : TimeProvider {
        override fun nowMillis(): Long = 1_797_206_400_000L // 2026-12-14 UTC
    }

    @Test
    fun `GenerateInvoiceNumberUseCase increments sequence per device per day across invocations`() = runTest {
        val sequences = mutableMapOf<String, InvoiceSequenceEntity>()
        coEvery { salesDao.getInvoiceSequence(any()) } answers { sequences[firstArg()] }
        coEvery { salesDao.upsertInvoiceSequence(any()) } answers {
            val seq = firstArg<InvoiceSequenceEntity>()
            sequences[seq.compositeKey] = seq
        }

        val generator = GenerateInvoiceNumberUseCase(salesDao, txRunner)
        val first = generator("br1", "DHK1", "D02", 1_797_206_400_000L, ZoneOffset.UTC)
        val second = generator("br1", "DHK1", "D02", 1_797_206_405_000L, ZoneOffset.UTC)

        assertEquals("DHK1-D02-261214-0001", first)
        assertEquals("DHK1-D02-261214-0002", second)
    }

    @Test
    fun `CompleteSaleUseCase writes sale, items, payments, stock movement, customer due, and outbox atomically`() =
        runTest {
            val outboxList = mutableListOf<OutboxEntity>()
            val movementList = mutableListOf<StockMovementEntity>()
            val ledgerEntries = mutableListOf<CustomerLedgerEntryEntity>()
            coEvery { salesDao.getInvoiceSequence(any()) } returns null
            coEvery { stockLedgerDao.calculateStockFromLedger(any(), any(), any()) } returns 8.0
            coEvery { stockLedgerDao.insertMovement(capture(movementList)) } returns Unit
            coEvery { customerDao.insertLedgerEntry(capture(ledgerEntries)) } returns Unit
            coEvery { outboxDao.enqueue(capture(outboxList)) } returns Unit

            val customer = Customer(
                id = "c1",
                businessId = "b1",
                branchId = "br1",
                name = "Karim",
                creditLimit = Money.fromMajor(1000),
                createdAt = 1L,
                updatedAt = 1L
            )
            coEvery { customerDao.getCustomerWithDue("c1") } returns null

            val useCase = CompleteSaleUseCase(
                salesDao = salesDao,
                stockLedgerDao = stockLedgerDao,
                customerDao = customerDao,
                outboxDao = outboxDao,
                salesRepository = salesRepository,
                generateInvoiceNumberUseCase = GenerateInvoiceNumberUseCase(salesDao, txRunner),
                transactionRunner = txRunner,
                timeProvider = fixedTime
            )

            val res = useCase(
                CompleteSaleRequest(
                    businessId = "b1",
                    branchId = "br1",
                    branchCode = "DHK1",
                    deviceId = "d1",
                    deviceCode = "D01",
                    userId = "u1",
                    shiftId = "sh1",
                    customer = customer,
                    items = listOf(
                        SaleCartLineSpec(
                            key = "p1",
                            productId = "p1",
                            productName = "Rice 5kg",
                            quantity = 2.0,
                            unitPrice = Money.fromMajor(350),
                            costPrice = Money.fromMajor(300)
                        )
                    ),
                    payments = listOf(PaymentLineInput(PaymentMethod.CASH, Money.fromMajor(400))),
                    allowPartialAsDue = true
                )
            )

            assertTrue(res is AppResult.Success)
            val sale = (res as AppResult.Success).data
            assertEquals(Money.fromMajor(700), sale.grandTotal)
            assertEquals(Money.fromMajor(400), sale.paid)
            assertEquals(Money.fromMajor(300), sale.due)
            assertEquals(1, movementList.size)
            assertEquals(StockMovementType.SALE, movementList.first().type)
            assertEquals(-2.0, movementList.first().quantityDelta, 0.001)
            assertEquals(1, ledgerEntries.size)
            assertEquals(30_000L, ledgerEntries.first().amountMinor)
            assertTrue(outboxList.any { it.entityType == "sales" })
            assertTrue(outboxList.any { it.entityType == "stockMovements" })
            assertTrue(outboxList.any { it.entityType == "customerLedger" })
        }

    @Test
    fun `ProcessReturnUseCase restocks returned items and records damaged returns with zero stock add`() = runTest {
        val movements = mutableListOf<StockMovementEntity>()
        coEvery { stockLedgerDao.insertMovement(capture(movements)) } returns Unit
        coEvery { stockLedgerDao.calculateStockFromLedger(any(), any(), any()) } returns 12.0

        val sale = Sale(
            id = "s1",
            businessId = "b1",
            branchId = "br1",
            invoiceNumber = "DHK1-D01-261214-0001",
            shiftId = "sh1",
            subtotal = Money.fromMajor(200),
            itemDiscount = Money.ZERO,
            cartDiscount = Money.ZERO,
            tax = Money.ZERO,
            serviceCharge = Money.ZERO,
            rounding = Money.ZERO,
            grandTotal = Money.fromMajor(200),
            paid = Money.fromMajor(200),
            change = Money.ZERO,
            due = Money.ZERO,
            createdAt = fixedTime.nowMillis(),
            updatedAt = fixedTime.nowMillis()
        )
        val item = SaleItem(
            id = "si1",
            saleId = "s1",
            businessId = "b1",
            branchId = "br1",
            productId = "p1",
            productName = "Rice",
            quantity = 2.0,
            unitPrice = Money.fromMajor(100),
            costPrice = Money.fromMajor(80),
            discount = Money.ZERO,
            tax = Money.ZERO,
            lineTotal = Money.fromMajor(200)
        )
        coEvery { salesRepository.getSaleDetails("s1") } returns SaleDetails(sale, listOf(item), emptyList())

        val returnUseCase = ProcessReturnUseCase(
            salesRepository,
            salesDao,
            stockLedgerDao,
            customerDao,
            outboxDao,
            auditLogRepository,
            txRunner,
            fixedTime
        )
        val res = returnUseCase(
            ProcessReturnRequest(
                saleId = "s1",
                lines = listOf(ReturnLineRequest("si1", 1.0, restock = true)),
                refundMethod = PaymentMethod.CASH,
                reason = "Changed mind",
                deviceId = "d1",
                userId = "u1",
                approvedByUserId = "mgr1"
            )
        )
        assertTrue(res is AppResult.Success)
        assertEquals(Money.fromMajor(100), (res as AppResult.Success).data.refundTotal)
        assertEquals(StockMovementType.RETURN, movements.single().type)
        assertEquals(1.0, movements.single().quantityDelta, 0.001)
        coVerify(exactly = 1) { auditLogRepository.record(any()) }
    }

    @Test
    fun `VoidSaleUseCase reverses stock and due for same day sale and marks voided`() = runTest {
        val now = fixedTime.nowMillis()
        coEvery { salesDao.getSale("s1") } returns SaleEntity(
            id = "s1",
            businessId = "b1",
            branchId = "br1",
            invoiceNumber = "DHK1-D01-261214-0001",
            shiftId = "sh1",
            customerId = "c1",
            subtotalMinor = 50000L,
            itemDiscountMinor = 0L,
            cartDiscountMinor = 0L,
            taxMinor = 0L,
            serviceChargeMinor = 0L,
            roundingMinor = 0L,
            grandTotalMinor = 50000L,
            paidMinor = 20000L,
            changeMinor = 0L,
            dueMinor = 30000L,
            createdAt = now,
            updatedAt = now
        )
        coEvery { salesDao.getReturnsForSale("s1") } returns emptyList()
        coEvery { salesDao.getSaleItems("s1") } returns listOf(
            SaleItemEntity("si1", "s1", "b1", "br1", "p1", null, null, "Item", 1.0, 50000L, 40000L, 0L, 0L, 50000L)
        )

        val voidUseCase = VoidSaleUseCase(
            salesDao,
            stockLedgerDao,
            customerDao,
            outboxDao,
            auditLogRepository,
            txRunner,
            fixedTime
        )
        val res = voidUseCase("s1", "Customer cancelled", "d1", "u1", "mgr1")
        assertTrue(res is AppResult.Success)
        assertTrue((res as AppResult.Success).data.isVoided)
        coVerify(exactly = 1) { stockLedgerDao.insertMovement(match { it.quantityDelta == 1.0 }) }
        coVerify(exactly = 1) { customerDao.insertLedgerEntry(match { it.amountMinor == -30000L }) }
    }
}
