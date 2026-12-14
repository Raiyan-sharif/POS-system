package com.supperpos.core.data

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.repository.AdjustStockRequest
import com.supperpos.core.data.repository.CreatePurchaseRequest
import com.supperpos.core.data.repository.OfflineFirstCustomerRepository
import com.supperpos.core.data.repository.OfflineFirstExpenseRepository
import com.supperpos.core.data.repository.OfflineFirstInventoryRepository
import com.supperpos.core.data.repository.OfflineFirstPurchaseRepository
import com.supperpos.core.data.repository.PostStockCountRequest
import com.supperpos.core.data.repository.PurchaseLineSpec
import com.supperpos.core.data.repository.PurchaseReturnLineSpec
import com.supperpos.core.data.repository.PurchaseReturnRequest
import com.supperpos.core.data.repository.SendTransferRequest
import com.supperpos.core.data.repository.StockCountLineInput
import com.supperpos.core.data.repository.SupplierPaymentRequest
import com.supperpos.core.data.repository.TransferLineInput
import com.supperpos.core.database.dao.AuditLogDao
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.CustomerWithDueRow
import com.supperpos.core.database.dao.ExpenseDao
import com.supperpos.core.database.dao.InventoryOpsDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.ProductWithStockRow
import com.supperpos.core.database.dao.PurchaseAndSupplierDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.dao.SupplierWithBalanceRow
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.CustomerEntity
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.ExpenseEntity
import com.supperpos.core.database.entity.LoyaltyTransactionEntity
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.PurchaseEntity
import com.supperpos.core.database.entity.PurchaseItemEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.database.entity.StockTransferEntity
import com.supperpos.core.database.entity.StockTransferItemEntity
import com.supperpos.core.database.entity.SupplierEntity
import com.supperpos.core.database.entity.SupplierLedgerEntryEntity
import com.supperpos.core.model.CostingMethod
import com.supperpos.core.model.Expense
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.Supplier
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase7RepositoriesTest {

    private var clock = 1_797_206_400_000L
    private val txRunner = object : TransactionRunner {
        override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
    }
    private val timeProvider = object : TimeProvider {
        override fun nowMillis(): Long = clock++
    }

    @Test
    fun `inventory adjustments stock counts and branch transfers keep stock equal to sum of movements`() = runTest {
        val movements = mutableListOf<StockMovementEntity>()
        val summaries = mutableMapOf<String, StockSummaryEntity>()
        val transfers = mutableMapOf<String, StockTransferEntity>()
        val transferItems = mutableMapOf<String, List<StockTransferItemEntity>>()
        val stockLedgerDao = createStatefulStockDao(movements, summaries)
        val inventoryOpsDao = createStatefulInventoryOpsDao(transfers, transferItems)
        val productDao: ProductDao = mockk(relaxed = true)
        val outboxDao: OutboxDao = mockk(relaxed = true)
        val auditDao: AuditLogDao = mockk(relaxed = true)
        coEvery { productDao.getProduct("p1") } returns ProductWithStockRow(
            ProductEntity(
                id = "p1",
                businessId = "b1",
                branchId = "br1",
                nameEn = "Rice",
                sku = "R1",
                costPriceMinor = 5000L,
                sellingPriceMinor = 7000L,
                wholesalePriceMinor = 6500L,
                mrpMinor = 7000L,
                createdAt = 1L,
                updatedAt = 1L
            ),
            currentStock = 0.0
        )

        val repo = OfflineFirstInventoryRepository(
            stockLedgerDao,
            inventoryOpsDao,
            productDao,
            outboxDao,
            auditDao,
            txRunner,
            timeProvider
        )

        repo.recordAdjustment(
            AdjustStockRequest(
                "b1", "br1", "p1", null, StockMovementType.ADJUSTMENT_IN, 20.0,
                Money.fromMajor(
                    50
                ),
                "Initial", "d1", "u1"
            )
        )
        repo.postStockCount(
            PostStockCountRequest(
                "b1",
                "br1",
                "Count",
                listOf(StockCountLineInput("p1", countedQuantity = 17.0)),
                "d1",
                "u1"
            )
        )
        val sent = repo.sendStockTransfer(
            SendTransferRequest(
                "b1",
                "br1",
                "br2",
                "Restock br2",
                listOf(TransferLineInput("p1", quantity = 5.0)),
                "d1",
                "u1"
            )
        )
        val transfer = (sent as AppResult.Success).data
        repo.receiveStockTransfer(transfer.id, "d2", "u1")

        assertEquals(12.0, summaries["br1_p1_base"]?.currentStock ?: -1.0, 0.0001)
        assertEquals(5.0, summaries["br2_p1_base"]?.currentStock ?: -1.0, 0.0001)
        assertEquals(12.0, movements.filter { it.branchId == "br1" }.sumOf { it.quantityDelta }, 0.0001)
        assertEquals(5.0, movements.filter { it.branchId == "br2" }.sumOf { it.quantityDelta }, 0.0001)
    }

    @Test
    fun `purchase GRN updates stock weighted average cost batch and supplier payable balance`() = runTest {
        val env = buildPurchaseTestEnv()
        val sup = Supplier(
            "sup1",
            "b1",
            "br1",
            "Meghna Traders",
            openingBalance = Money.fromMajor(200),
            createdAt = 1L,
            updatedAt = 1L
        )
        env.repo.saveSupplier(sup, "d1", "u1")

        // 10 existing @ 100 + 10 incoming @ 120 = avg 110; total 1200, paid 500 -> due +700 => balance 900
        val created = env.repo.createOrReceivePurchase(
            CreatePurchaseRequest(
                businessId = "b1",
                branchId = "br1",
                supplierId = "sup1",
                referenceNumber = "GRN-01",
                items = listOf(
                    PurchaseLineSpec(
                        "p1",
                        quantity = 10.0,
                        unitCost = Money.fromMajor(120),
                        batchNumber = "B101",
                        expiryDateMillis = 9_999_999_999L
                    )
                ),
                receiveImmediately = true,
                paidAmount = Money.fromMajor(500),
                paymentMethod = PaymentMethod.CASH,
                costingMethod = CostingMethod.WEIGHTED_AVERAGE,
                deviceId = "d1",
                userId = "u1"
            )
        ) as AppResult.Success

        assertEquals(Money.fromMajor(110), Money(env.getProductCostMinor()))
        assertEquals(20.0, env.summaries["br1_p1_base"]?.currentStock ?: 0.0, 0.0001)
        assertEquals(1, env.batches.size)
        assertEquals(Money.fromMajor(900), env.repo.getSupplier("sup1")?.payableBalance)

        // Pay 300 -> balance 600, then return 2 units @ 120 = 240 -> balance 360 & stock 18
        env.repo.recordSupplierPayment(
            SupplierPaymentRequest(
                "sup1", created.data.id, "b1", "br1", PaymentMethod.BANK_TRANSFER,
                Money.fromMajor(300), "", "d1", "u1"
            )
        )
        val itemId = created.data.items.first().id
        env.repo.recordPurchaseReturn(
            PurchaseReturnRequest(created.data.id, listOf(PurchaseReturnLineSpec(itemId, 2.0)), "Damaged", "d1", "u1")
        )

        assertEquals(Money.fromMajor(360), env.repo.getSupplier("sup1")?.payableBalance)
        assertEquals(18.0, env.summaries["br1_p1_base"]?.currentStock ?: 0.0, 0.0001)
    }

    private fun buildPurchaseTestEnv(): PurchaseTestEnv {
        val movements = mutableListOf(
            StockMovementEntity(
                id = "m0",
                businessId = "b1",
                branchId = "br1",
                productId = "p1",
                type = StockMovementType.OPENING,
                quantityDelta = 10.0,
                unitCostMinor = 10_000L,
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        val summaries = mutableMapOf<String, StockSummaryEntity>()
        val batches = mutableMapOf<String, BatchEntity>()
        val stockLedgerDao = createStatefulStockDao(movements, summaries, batches)

        var currentProduct = ProductEntity(
            id = "p1",
            businessId = "b1",
            branchId = "br1",
            nameEn = "Oil",
            sku = "OIL",
            costPriceMinor = 10_000L,
            sellingPriceMinor = 13_000L,
            wholesalePriceMinor = 12_000L,
            mrpMinor = 13_000L,
            createdAt = 1L,
            updatedAt = 1L
        )
        val productDao: ProductDao = mockk(relaxed = true)
        coEvery { productDao.getProduct("p1") } answers
            { ProductWithStockRow(currentProduct, summaries["br1_p1_base"]?.currentStock ?: 10.0) }
        coEvery { productDao.upsertProduct(any()) } answers { currentProduct = firstArg() }

        val suppliers = mutableMapOf<String, SupplierEntity>()
        val ledger = mutableListOf<SupplierLedgerEntryEntity>()
        val purchases = mutableMapOf<String, PurchaseEntity>()
        val purchaseItems = mutableMapOf<String, List<PurchaseItemEntity>>()
        val dao = createStatefulPurchaseDao(suppliers, ledger, purchases, purchaseItems)
        val outboxDao: OutboxDao = mockk(relaxed = true)
        val repo = OfflineFirstPurchaseRepository(dao, productDao, stockLedgerDao, outboxDao, txRunner, timeProvider)
        return PurchaseTestEnv(repo, summaries, batches) { currentProduct.costPriceMinor }
    }

    @Test
    fun `customer Baki payment and loyalty adjustment plus expense soft delete enqueue outbox`() = runTest {
        val customers = mutableMapOf<String, CustomerEntity>()
        val custLedger = mutableListOf<CustomerLedgerEntryEntity>()
        val loyaltyTxs = mutableListOf<LoyaltyTransactionEntity>()
        val outbox = mutableListOf<OutboxEntity>()
        val customerDao: CustomerDao = mockk(relaxed = true)
        coEvery { customerDao.upsertCustomer(any()) } answers {
            val c = firstArg<CustomerEntity>()
            customers[c.id] = c
        }
        coEvery { customerDao.insertLedgerEntry(any()) } answers { custLedger += firstArg<CustomerLedgerEntryEntity>() }
        coEvery { customerDao.insertLoyaltyTransaction(any()) } answers
            { loyaltyTxs += firstArg<LoyaltyTransactionEntity>() }
        coEvery { customerDao.adjustCustomerLoyaltyPoints(any(), any(), any()) } answers {
            val id = firstArg<String>()
            val delta = secondArg<Long>()
            customers[id]?.let { c ->
                customers[id] =
                    c.copy(loyaltyPoints = (c.loyaltyPoints + delta).coerceAtLeast(0L))
            }
        }
        coEvery { customerDao.getCustomerWithDue(any()) } answers {
            val c = customers[firstArg<String>()] ?: return@answers null
            val due = c.openingDueMinor + custLedger.filter { it.customerId == c.id }.sumOf { it.amountMinor }
            CustomerWithDueRow(c, due)
        }

        val outboxDao: OutboxDao = mockk(relaxed = true)
        coEvery { outboxDao.enqueue(any()) } answers { outbox += firstArg<OutboxEntity>() }

        val custRepo = OfflineFirstCustomerRepository(customerDao, outboxDao, txRunner, timeProvider)
        custRepo.saveCustomer(
            com.supperpos.core.model.Customer(
                "c1",
                "b1",
                "br1",
                "Tariq",
                openingDue = Money.fromMajor(500),
                createdAt = 1L,
                updatedAt = 1L
            ),
            "d1",
            "u1"
        )
        custRepo.recordPayment("c1", "b1", "br1", Money.fromMajor(200), PaymentMethod.BKASH, "Partial", "d1", "u1")
        custRepo.adjustLoyaltyPoints("c1", "b1", "br1", 25L, note = "Bonus", deviceId = "d1", userId = "u1")

        val updatedCust = custRepo.getCustomer("c1")
        assertEquals(Money.fromMajor(300), updatedCust?.currentDue)
        assertEquals(25L, updatedCust?.loyaltyPoints)

        val expenses = mutableMapOf<String, ExpenseEntity>()
        val expenseDao: ExpenseDao = mockk(relaxed = true)
        coEvery { expenseDao.upsertExpense(any()) } answers {
            val e = firstArg<ExpenseEntity>()
            expenses[e.id] = e
        }
        coEvery { expenseDao.getExpense(any()) } answers { expenses[firstArg<String>()] }
        val auditDao: AuditLogDao = mockk(relaxed = true)
        val expRepo = OfflineFirstExpenseRepository(expenseDao, outboxDao, auditDao, txRunner, timeProvider)
        expRepo.saveExpense(
            Expense(
                "e1", "b1", "br1", "cat1",
                amount = Money.fromMajor(
                    1500
                ),
                method = PaymentMethod.CASH, note = "Shop rent", createdAt = 1L, updatedAt = 1L
            ),
            "d1",
            "u1"
        )
        expRepo.softDeleteExpense("e1", "d1", "u1")

        assertTrue(expenses["e1"]?.isDeleted == true)
        assertTrue(outbox.any { it.entityType == "expenses" && it.operation.name == "DELETE" })
    }

    private fun createStatefulStockDao(
        movements: MutableList<StockMovementEntity>,
        summaries: MutableMap<String, StockSummaryEntity>,
        batches: MutableMap<String, BatchEntity> = mutableMapOf()
    ): StockLedgerDao {
        val dao: StockLedgerDao = mockk(relaxed = true)
        coEvery { dao.insertMovement(any()) } answers { movements += firstArg<StockMovementEntity>() }
        coEvery { dao.calculateStockFromLedger(any(), any(), any()) } answers {
            val br = firstArg<String>()
            val prod = secondArg<String>()
            val variant = thirdArg<String?>()
            movements.filter { it.branchId == br && it.productId == prod && it.variantId == variant }
                .sumOf { it.quantityDelta }
        }
        coEvery { dao.upsertSummary(any()) } answers {
            val s = firstArg<StockSummaryEntity>()
            summaries[s.compositeKey] = s
        }
        coEvery { dao.upsertBatches(any()) } answers {
            firstArg<List<BatchEntity>>().forEach { batches[it.id] = it }
        }
        return dao
    }

    private fun createStatefulInventoryOpsDao(
        transfers: MutableMap<String, StockTransferEntity>,
        transferItems: MutableMap<String, List<StockTransferItemEntity>>
    ): InventoryOpsDao {
        val dao: InventoryOpsDao = mockk(relaxed = true)
        coEvery { dao.upsertStockTransfer(any()) } answers {
            val t = firstArg<StockTransferEntity>()
            transfers[t.id] = t
        }
        coEvery { dao.upsertStockTransferItems(any()) } answers {
            val list = firstArg<List<StockTransferItemEntity>>()
            list.firstOrNull()?.let { transferItems[it.stockTransferId] = list }
        }
        coEvery { dao.getStockTransfer(any()) } answers { transfers[firstArg<String>()] }
        coEvery { dao.getStockTransferItems(any()) } answers { transferItems[firstArg<String>()].orEmpty() }
        return dao
    }

    private data class PurchaseTestEnv(
        val repo: OfflineFirstPurchaseRepository,
        val summaries: Map<String, StockSummaryEntity>,
        val batches: Map<String, BatchEntity>,
        val getProductCostMinor: () -> Long
    )

    private fun createStatefulPurchaseDao(
        suppliers: MutableMap<String, SupplierEntity>,
        ledger: MutableList<SupplierLedgerEntryEntity>,
        purchases: MutableMap<String, PurchaseEntity>,
        purchaseItems: MutableMap<String, List<PurchaseItemEntity>>
    ): PurchaseAndSupplierDao {
        val dao: PurchaseAndSupplierDao = mockk(relaxed = true)
        coEvery { dao.upsertSupplier(any()) } answers {
            val s = firstArg<SupplierEntity>()
            suppliers[s.id] = s
        }
        coEvery { dao.getSupplierWithBalance(any()) } answers {
            val s = suppliers[firstArg<String>()] ?: return@answers null
            val bal = s.openingBalanceMinor + ledger.filter { it.supplierId == s.id }.sumOf { it.amountMinor }
            SupplierWithBalanceRow(s, bal)
        }
        coEvery { dao.insertSupplierLedgerEntry(any()) } answers { ledger += firstArg<SupplierLedgerEntryEntity>() }
        coEvery { dao.upsertPurchase(any()) } answers {
            val p = firstArg<PurchaseEntity>()
            purchases[p.id] = p
        }
        coEvery { dao.upsertPurchaseItems(any()) } answers {
            val list = firstArg<List<PurchaseItemEntity>>()
            list.firstOrNull()?.let { purchaseItems[it.purchaseId] = list }
        }
        coEvery { dao.getPurchase(any()) } answers { purchases[firstArg<String>()] }
        coEvery { dao.getPurchaseItems(any()) } answers { purchaseItems[firstArg<String>()].orEmpty() }
        return dao
    }
}
