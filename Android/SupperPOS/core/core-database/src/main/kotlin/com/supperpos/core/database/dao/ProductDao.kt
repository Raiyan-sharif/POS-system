package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.ProductBarcodeEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.ProductVariantEntity
import kotlinx.coroutines.flow.Flow

data class ProductWithStockRow(@Embedded val product: ProductEntity, val currentStock: Double?)

data class VariantWithStockRow(@Embedded val variant: ProductVariantEntity, val currentStock: Double?)

@Dao
interface ProductDao {
    @Upsert
    suspend fun upsertProduct(product: ProductEntity)

    @Upsert
    suspend fun upsertProducts(products: List<ProductEntity>)

    @Query(
        """
        SELECT p.*, s.currentStock AS currentStock
        FROM products p
        LEFT JOIN stock_summaries s
            ON s.productId = p.id AND s.branchId = p.branchId AND s.variantId IS NULL
        WHERE p.branchId = :branchId AND p.isDeleted = 0
        ORDER BY p.nameEn ASC
        """
    )
    fun observeProducts(branchId: String): Flow<List<ProductWithStockRow>>

    @Query(
        """
        SELECT p.*, s.currentStock AS currentStock
        FROM products p
        JOIN products_fts fts ON p.rowid = fts.rowid
        LEFT JOIN stock_summaries s
            ON s.productId = p.id AND s.branchId = p.branchId AND s.variantId IS NULL
        WHERE products_fts MATCH :ftsQuery
          AND p.branchId = :branchId
          AND p.isDeleted = 0
        ORDER BY p.nameEn ASC
        LIMIT :limit
        """
    )
    suspend fun searchProductsFts(branchId: String, ftsQuery: String, limit: Int = 100): List<ProductWithStockRow>

    @Query(
        """
        SELECT p.*, s.currentStock AS currentStock
        FROM products p
        LEFT JOIN stock_summaries s
            ON s.productId = p.id AND s.branchId = p.branchId AND s.variantId IS NULL
        WHERE p.id = :productId AND p.isDeleted = 0
        """
    )
    suspend fun getProduct(productId: String): ProductWithStockRow?

    @Query(
        """
        SELECT p.*, s.currentStock AS currentStock
        FROM products p
        LEFT JOIN stock_summaries s
            ON s.productId = p.id AND s.branchId = p.branchId AND s.variantId IS NULL
        LEFT JOIN product_barcodes pb ON pb.productId = p.id AND pb.isDeleted = 0
        WHERE p.branchId = :branchId
          AND p.isDeleted = 0
          AND (p.primaryBarcode = :barcode OR pb.barcode = :barcode)
        LIMIT 1
        """
    )
    suspend fun findByBarcode(branchId: String, barcode: String): ProductWithStockRow?

    @Upsert
    suspend fun upsertVariant(variant: ProductVariantEntity)

    @Upsert
    suspend fun upsertVariants(variants: List<ProductVariantEntity>)

    @Query("SELECT * FROM product_variants WHERE productId = :productId AND isDeleted = 0 ORDER BY name ASC")
    fun observeVariants(productId: String): Flow<List<ProductVariantEntity>>

    @Query(
        """
        SELECT v.*, s.currentStock AS currentStock
        FROM product_variants v
        LEFT JOIN stock_summaries s
            ON s.productId = v.productId AND s.branchId = v.branchId AND s.variantId = v.id
        WHERE v.productId = :productId AND v.isDeleted = 0
        ORDER BY v.name ASC
        """
    )
    fun observeVariantsWithStock(productId: String): Flow<List<VariantWithStockRow>>

    @Query(
        """
        SELECT v.*, s.currentStock AS currentStock
        FROM product_variants v
        LEFT JOIN stock_summaries s
            ON s.productId = v.productId AND s.branchId = v.branchId AND s.variantId = v.id
        WHERE v.id = :variantId AND v.isDeleted = 0
        """
    )
    suspend fun getVariant(variantId: String): VariantWithStockRow?

    @Query("SELECT * FROM product_variants WHERE productId = :productId AND isDeleted = 0 ORDER BY name ASC")
    suspend fun getVariantsForProduct(productId: String): List<ProductVariantEntity>

    @Upsert
    suspend fun upsertBarcode(barcode: ProductBarcodeEntity)

    @Upsert
    suspend fun upsertBarcodes(barcodes: List<ProductBarcodeEntity>)

    @Query("SELECT * FROM product_barcodes WHERE productId = :productId AND isDeleted = 0 ORDER BY createdAt ASC")
    fun observeBarcodes(productId: String): Flow<List<ProductBarcodeEntity>>

    @Query("SELECT * FROM product_barcodes WHERE productId = :productId AND isDeleted = 0 ORDER BY createdAt ASC")
    suspend fun getBarcodesForProduct(productId: String): List<ProductBarcodeEntity>

    @Query("SELECT * FROM product_barcodes WHERE id = :id AND isDeleted = 0")
    suspend fun getBarcode(id: String): ProductBarcodeEntity?

    @Query("SELECT COUNT(*) FROM products WHERE branchId = :branchId AND isDeleted = 0")
    suspend fun countActiveProducts(branchId: String): Int
}
