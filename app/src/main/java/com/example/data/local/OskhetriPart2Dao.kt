package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogInventoryDao {
  @Query("SELECT * FROM product_variants WHERE shop_id = :shopId ORDER BY created_at ASC")
  fun observeVariants(shopId: String): Flow<List<ProductVariantEntity>>

  @Query("SELECT * FROM product_variants WHERE shop_id = :shopId AND product_id = :productId ORDER BY created_at ASC")
  suspend fun getVariantsForProduct(shopId: String, productId: String): List<ProductVariantEntity>

  @Query("SELECT * FROM product_variants WHERE shop_id = :shopId AND id = :variantId LIMIT 1")
  suspend fun findVariant(shopId: String, variantId: String): ProductVariantEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertVariant(variant: ProductVariantEntity)

  @Query("DELETE FROM product_variants WHERE shop_id = :shopId AND id = :variantId")
  suspend fun deleteVariant(shopId: String, variantId: String)

  @Query("SELECT * FROM stock_batches WHERE shop_id = :shopId ORDER BY CASE WHEN expiry_date_millis IS NULL THEN 1 ELSE 0 END, expiry_date_millis ASC, received_at ASC")
  fun observeBatches(shopId: String): Flow<List<StockBatchEntity>>

  @Query("SELECT * FROM stock_batches WHERE shop_id = :shopId AND product_id = :productId AND qty_remaining_milli > 0 ORDER BY CASE WHEN expiry_date_millis IS NULL THEN 1 ELSE 0 END, expiry_date_millis ASC, received_at ASC")
  suspend fun getAvailableBatches(shopId: String, productId: String): List<StockBatchEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBatch(batch: StockBatchEntity)

  @Query("SELECT * FROM stock_movements WHERE shop_id = :shopId ORDER BY created_at DESC LIMIT 250")
  fun observeMovements(shopId: String): Flow<List<StockMovementEntity>>

  @Query("SELECT * FROM stock_movements WHERE shop_id = :shopId ORDER BY created_at DESC")
  suspend fun getMovementsSnapshot(shopId: String): List<StockMovementEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertMovement(movement: StockMovementEntity)

  @Query("SELECT * FROM stock_transfers WHERE from_shop_id = :shopId OR to_shop_id = :shopId ORDER BY created_at DESC")
  fun observeTransfers(shopId: String): Flow<List<StockTransferEntity>>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTransfer(transfer: StockTransferEntity)

  @Query("SELECT * FROM products WHERE shop_id = :shopId AND id = :productId LIMIT 1")
  suspend fun findProduct(shopId: String, productId: String): ProductEntity?

  @Query("SELECT * FROM products WHERE shop_id = :shopId AND sku = :sku LIMIT 1")
  suspend fun findProductBySku(shopId: String, sku: String): ProductEntity?
}

@Dao
interface PosKhataDao {
  @Query("SELECT * FROM held_bills WHERE shop_id = :shopId ORDER BY updated_at DESC")
  fun observeHeldBills(shopId: String): Flow<List<HeldBillEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertHeldBill(heldBill: HeldBillEntity)

  @Query("DELETE FROM held_bills WHERE shop_id = :shopId AND id = :heldId")
  suspend fun deleteHeldBill(shopId: String, heldId: String)

  @Query("SELECT * FROM sale_bills WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observeSaleBills(shopId: String): Flow<List<SaleBillEntity>>

  @Query("SELECT * FROM sale_bills WHERE shop_id = :shopId ORDER BY created_at DESC")
  suspend fun getSaleBillsSnapshot(shopId: String): List<SaleBillEntity>

  @Query("SELECT * FROM sale_bills WHERE shop_id = :shopId AND id = :billId LIMIT 1")
  suspend fun findSaleBill(shopId: String, billId: String): SaleBillEntity?

  @Query("SELECT * FROM sale_bills WHERE shop_id = :shopId AND idempotency_key = :key LIMIT 1")
  suspend fun findSaleBillByIdempotencyKey(shopId: String, key: String): SaleBillEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSaleBill(bill: SaleBillEntity)

  @Update
  suspend fun updateSaleBill(bill: SaleBillEntity)

  @Query("SELECT * FROM sale_bill_items WHERE shop_id = :shopId")
  fun observeAllSaleBillItems(shopId: String): Flow<List<SaleBillItemEntity>>

  @Query("SELECT * FROM sale_bill_items WHERE shop_id = :shopId AND bill_id = :billId")
  suspend fun getBillItems(shopId: String, billId: String): List<SaleBillItemEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSaleBillItems(items: List<SaleBillItemEntity>)

  @Update
  suspend fun updateSaleBillItem(item: SaleBillItemEntity)

  @Query("SELECT * FROM khata_ledger_entries WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observeKhataEntries(shopId: String): Flow<List<KhataLedgerEntryEntity>>

  @Query("SELECT * FROM khata_ledger_entries WHERE shop_id = :shopId AND customer_id = :customerId ORDER BY created_at ASC")
  suspend fun getCustomerLedger(shopId: String, customerId: String): List<KhataLedgerEntryEntity>

  @Query("SELECT * FROM khata_ledger_entries WHERE shop_id = :shopId AND idempotency_key = :key LIMIT 1")
  suspend fun findKhataByIdempotencyKey(shopId: String, key: String): KhataLedgerEntryEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertKhataEntry(entry: KhataLedgerEntryEntity)
}

@Dao
interface PurchaseSupplierDao {
  @Query("SELECT * FROM suppliers WHERE shop_id = :shopId ORDER BY name ASC")
  fun observeSuppliers(shopId: String): Flow<List<SupplierEntity>>

  @Query("SELECT * FROM suppliers WHERE shop_id = :shopId ORDER BY name ASC")
  suspend fun getSuppliersSnapshot(shopId: String): List<SupplierEntity>

  @Query("SELECT * FROM suppliers WHERE shop_id = :shopId AND id = :supplierId LIMIT 1")
  suspend fun findSupplier(shopId: String, supplierId: String): SupplierEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSupplier(supplier: SupplierEntity)

  @Query("SELECT * FROM purchase_orders WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observePurchaseOrders(shopId: String): Flow<List<PurchaseOrderEntity>>

  @Query("SELECT * FROM purchase_orders WHERE shop_id = :shopId AND id = :poId LIMIT 1")
  suspend fun findPurchaseOrder(shopId: String, poId: String): PurchaseOrderEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPurchaseOrder(po: PurchaseOrderEntity)

  @Query("SELECT * FROM purchase_order_items WHERE shop_id = :shopId AND po_id = :poId")
  suspend fun getPurchaseOrderItems(shopId: String, poId: String): List<PurchaseOrderItemEntity>

  @Query("SELECT * FROM purchase_order_items WHERE shop_id = :shopId")
  fun observeAllPurchaseOrderItems(shopId: String): Flow<List<PurchaseOrderItemEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPurchaseOrderItems(items: List<PurchaseOrderItemEntity>)

  @Query("SELECT * FROM purchase_invoices WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observePurchaseInvoices(shopId: String): Flow<List<PurchaseInvoiceEntity>>

  @Query("SELECT * FROM purchase_invoices WHERE shop_id = :shopId AND id = :invoiceId LIMIT 1")
  suspend fun findPurchaseInvoice(shopId: String, invoiceId: String): PurchaseInvoiceEntity?

  @Query("SELECT * FROM purchase_invoices WHERE shop_id = :shopId AND idempotency_key = :key LIMIT 1")
  suspend fun findPurchaseInvoiceByIdempotencyKey(shopId: String, key: String): PurchaseInvoiceEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPurchaseInvoice(invoice: PurchaseInvoiceEntity)

  @Update
  suspend fun updatePurchaseInvoice(invoice: PurchaseInvoiceEntity)

  @Query("SELECT * FROM purchase_invoice_items WHERE shop_id = :shopId AND invoice_id = :invoiceId")
  suspend fun getPurchaseInvoiceItems(shopId: String, invoiceId: String): List<PurchaseInvoiceItemEntity>

  @Query("SELECT * FROM purchase_invoice_items WHERE shop_id = :shopId")
  fun observeAllPurchaseInvoiceItems(shopId: String): Flow<List<PurchaseInvoiceItemEntity>>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPurchaseInvoiceItems(items: List<PurchaseInvoiceItemEntity>)

  @Query("SELECT * FROM supplier_payments WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observeSupplierPayments(shopId: String): Flow<List<SupplierPaymentEntity>>

  @Query("SELECT * FROM supplier_payments WHERE shop_id = :shopId AND idempotency_key = :key LIMIT 1")
  suspend fun findSupplierPaymentByIdempotencyKey(shopId: String, key: String): SupplierPaymentEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSupplierPayment(payment: SupplierPaymentEntity)
}
