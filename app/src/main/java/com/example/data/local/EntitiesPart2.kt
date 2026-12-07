package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "product_variants",
  foreignKeys = [
    ForeignKey(
      entity = ProductEntity::class,
      parentColumns = ["id"],
      childColumns = ["product_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["product_id"]),
    Index(value = ["barcode"]),
  ],
)
data class ProductVariantEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "product_id") val productId: String,
  @ColumnInfo(name = "variant_name") val variantName: String,
  @ColumnInfo(name = "pack_size") val packSize: String,
  @ColumnInfo(name = "sku_suffix") val skuSuffix: String,
  val barcode: String = "",
  @ColumnInfo(name = "purchase_cost_paise") val purchaseCostPaise: Long,
  @ColumnInfo(name = "mrp_paise") val mrpPaise: Long,
  @ColumnInfo(name = "selling_price_paise") val sellingPricePaise: Long,
  @ColumnInfo(name = "stock_milli") val stockMilli: Long = 0L,
  @ColumnInfo(name = "is_default") val isDefault: Boolean = false,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "stock_batches",
  foreignKeys = [
    ForeignKey(
      entity = ProductEntity::class,
      parentColumns = ["id"],
      childColumns = ["product_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["product_id"]),
    Index(value = ["expiry_date_millis"]),
  ],
)
data class StockBatchEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "product_id") val productId: String,
  @ColumnInfo(name = "variant_id") val variantId: String? = null,
  @ColumnInfo(name = "batch_number") val batchNumber: String,
  @ColumnInfo(name = "expiry_date_millis") val expiryDateMillis: Long? = null,
  @ColumnInfo(name = "purchase_cost_paise") val purchaseCostPaise: Long = 0L,
  @ColumnInfo(name = "qty_initial_milli") val qtyInitialMilli: Long,
  @ColumnInfo(name = "qty_remaining_milli") val qtyRemainingMilli: Long,
  @ColumnInfo(name = "purchase_invoice_id") val purchaseInvoiceId: String? = null,
  @ColumnInfo(name = "received_at") val receivedAt: Long,
)

@Entity(
  tableName = "stock_movements",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["product_id"]),
    Index(value = ["created_at"]),
  ],
)
data class StockMovementEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "product_id") val productId: String,
  @ColumnInfo(name = "product_name") val productName: String,
  @ColumnInfo(name = "variant_id") val variantId: String? = null,
  @ColumnInfo(name = "batch_id") val batchId: String? = null,
  @ColumnInfo(name = "movement_type") val movementType: String,
  @ColumnInfo(name = "delta_milli") val deltaMilli: Long,
  @ColumnInfo(name = "balance_after_milli") val balanceAfterMilli: Long,
  @ColumnInfo(name = "reference_type") val referenceType: String,
  @ColumnInfo(name = "reference_id") val referenceId: String,
  val reason: String,
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "stock_transfers",
  indices = [
    Index(value = ["from_shop_id"]),
    Index(value = ["to_shop_id"]),
    Index(value = ["reference_number"], unique = true),
  ],
)
data class StockTransferEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "from_shop_id") val fromShopId: String,
  @ColumnInfo(name = "from_shop_name") val fromShopName: String,
  @ColumnInfo(name = "to_shop_id") val toShopId: String,
  @ColumnInfo(name = "to_shop_name") val toShopName: String,
  @ColumnInfo(name = "product_id") val productId: String,
  @ColumnInfo(name = "product_name") val productName: String,
  @ColumnInfo(name = "qty_milli") val qtyMilli: Long,
  @ColumnInfo(name = "unit_cost_paise") val unitCostPaise: Long,
  @ColumnInfo(name = "reference_number") val referenceNumber: String,
  @ColumnInfo(name = "status") val status: String = "COMPLETED",
  val notes: String = "",
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "held_bills",
  indices = [Index(value = ["shop_id"]), Index(value = ["updated_at"])],
)
data class HeldBillEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  val label: String,
  @ColumnInfo(name = "customer_id") val customerId: String? = null,
  @ColumnInfo(name = "customer_name") val customerName: String = "Walk-in Customer",
  @ColumnInfo(name = "discount_type") val discountType: String = "FLAT_PAISE",
  @ColumnInfo(name = "discount_value") val discountValue: Long = 0L,
  @ColumnInfo(name = "tax_mode") val taxMode: String = "INCLUSIVE",
  @ColumnInfo(name = "cart_json") val cartJson: String,
  @ColumnInfo(name = "item_count") val itemCount: Int,
  @ColumnInfo(name = "total_paise") val totalPaise: Long,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "sale_bills",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["customer_id"]),
    Index(value = ["bill_number"], unique = true),
    Index(value = ["shop_id", "idempotency_key"], unique = true),
  ],
)
data class SaleBillEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "bill_number") val billNumber: String,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "customer_id") val customerId: String? = null,
  @ColumnInfo(name = "customer_name") val customerName: String = "Walk-in Customer",
  @ColumnInfo(name = "subtotal_paise") val subtotalPaise: Long,
  @ColumnInfo(name = "discount_paise") val discountPaise: Long,
  @ColumnInfo(name = "taxable_paise") val taxablePaise: Long,
  @ColumnInfo(name = "cgst_paise") val cgstPaise: Long,
  @ColumnInfo(name = "sgst_paise") val sgstPaise: Long,
  @ColumnInfo(name = "total_gst_paise") val totalGstPaise: Long,
  @ColumnInfo(name = "grand_total_paise") val grandTotalPaise: Long,
  @ColumnInfo(name = "payment_mode") val paymentMode: String,
  @ColumnInfo(name = "cash_tendered_paise") val cashTenderedPaise: Long = 0L,
  @ColumnInfo(name = "cash_change_paise") val cashChangePaise: Long = 0L,
  @ColumnInfo(name = "paid_amount_paise") val paidAmountPaise: Long,
  @ColumnInfo(name = "khata_amount_paise") val khataAmountPaise: Long = 0L,
  @ColumnInfo(name = "tax_mode") val taxMode: String = "INCLUSIVE",
  val status: String = BillStatus.COMPLETED.name,
  @ColumnInfo(name = "returned_paise") val returnedPaise: Long = 0L,
  val notes: String = "",
  @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "sale_bill_items",
  foreignKeys = [
    ForeignKey(
      entity = SaleBillEntity::class,
      parentColumns = ["id"],
      childColumns = ["bill_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["bill_id"]),
    Index(value = ["product_id"]),
  ],
)
data class SaleBillItemEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "bill_id") val billId: String,
  @ColumnInfo(name = "product_id") val productId: String,
  @ColumnInfo(name = "variant_id") val variantId: String? = null,
  @ColumnInfo(name = "product_name") val productName: String,
  @ColumnInfo(name = "variant_label") val variantLabel: String = "",
  val unit: String,
  @ColumnInfo(name = "qty_milli") val qtyMilli: Long,
  @ColumnInfo(name = "returned_qty_milli") val returnedQtyMilli: Long = 0L,
  @ColumnInfo(name = "unit_price_paise") val unitPricePaise: Long,
  @ColumnInfo(name = "purchase_cost_paise") val purchaseCostPaise: Long = 0L,
  @ColumnInfo(name = "discount_paise") val discountPaise: Long = 0L,
  @ColumnInfo(name = "gst_bps") val gstBps: Int = 500,
  @ColumnInfo(name = "taxable_paise") val taxablePaise: Long,
  @ColumnInfo(name = "gst_paise") val gstPaise: Long,
  @ColumnInfo(name = "line_total_paise") val lineTotalPaise: Long,
  @ColumnInfo(name = "is_loose_weight") val isLooseWeight: Boolean = false,
  @ColumnInfo(name = "is_rupee_mode") val isRupeeMode: Boolean = false,
)

@Entity(
  tableName = "khata_ledger_entries",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["customer_id"]),
    Index(value = ["bill_id"]),
    Index(value = ["shop_id", "idempotency_key"], unique = true),
  ],
)
data class KhataLedgerEntryEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "customer_id") val customerId: String,
  @ColumnInfo(name = "entry_type") val entryType: String,
  @ColumnInfo(name = "bill_id") val billId: String? = null,
  @ColumnInfo(name = "bill_number") val billNumber: String? = null,
  @ColumnInfo(name = "items_summary") val itemsSummary: String = "",
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "balance_after_paise") val balanceAfterPaise: Long,
  @ColumnInfo(name = "payment_mode") val paymentMode: String = "KHATA",
  @ColumnInfo(name = "due_date_millis") val dueDateMillis: Long? = null,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
  val notes: String = "",
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "suppliers",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["shop_id", "phone"], unique = true),
  ],
)
data class SupplierEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  val name: String,
  val phone: String,
  val gstin: String = "",
  val city: String = "",
  @ColumnInfo(name = "payment_terms_days") val paymentTermsDays: Int = 15,
  @ColumnInfo(name = "outstanding_due_paise") val outstandingDuePaise: Long = 0L,
  val notes: String = "",
  @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "purchase_orders",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["supplier_id"]),
    Index(value = ["po_number"], unique = true),
  ],
)
data class PurchaseOrderEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "supplier_id") val supplierId: String,
  @ColumnInfo(name = "supplier_name") val supplierName: String,
  @ColumnInfo(name = "po_number") val poNumber: String,
  val status: String = PurchaseOrderStatus.ORDERED.name,
  @ColumnInfo(name = "delivery_status") val deliveryStatus: String = SupplierDeliveryStatus.PENDING_DISPATCH.name,
  @ColumnInfo(name = "expected_delivery_millis") val expectedDeliveryMillis: Long? = null,
  @ColumnInfo(name = "delivered_at") val deliveredAt: Long? = null,
  @ColumnInfo(name = "expected_total_paise") val expectedTotalPaise: Long,
  val notes: String = "",
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "purchase_order_items",
  foreignKeys = [
    ForeignKey(
      entity = PurchaseOrderEntity::class,
      parentColumns = ["id"],
      childColumns = ["po_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["po_id"]), Index(value = ["product_id"])],
)
data class PurchaseOrderItemEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "po_id") val poId: String,
  @ColumnInfo(name = "product_id") val productId: String,
  @ColumnInfo(name = "product_name") val productName: String,
  val unit: String,
  @ColumnInfo(name = "ordered_qty_milli") val orderedQtyMilli: Long,
  @ColumnInfo(name = "received_qty_milli") val receivedQtyMilli: Long = 0L,
  @ColumnInfo(name = "unit_cost_paise") val unitCostPaise: Long,
  @ColumnInfo(name = "gst_bps") val gstBps: Int = 500,
)

@Entity(
  tableName = "purchase_invoices",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["supplier_id"]),
    Index(value = ["invoice_number"]),
    Index(value = ["shop_id", "idempotency_key"], unique = true),
  ],
)
data class PurchaseInvoiceEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "supplier_id") val supplierId: String,
  @ColumnInfo(name = "supplier_name") val supplierName: String,
  @ColumnInfo(name = "po_id") val poId: String? = null,
  @ColumnInfo(name = "invoice_number") val invoiceNumber: String,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
  @ColumnInfo(name = "is_return") val isReturn: Boolean = false,
  @ColumnInfo(name = "subtotal_paise") val subtotalPaise: Long,
  @ColumnInfo(name = "gst_paise") val gstPaise: Long,
  @ColumnInfo(name = "total_paise") val totalPaise: Long,
  @ColumnInfo(name = "paid_paise") val paidPaise: Long,
  @ColumnInfo(name = "payment_mode") val paymentMode: String,
  @ColumnInfo(name = "due_date_millis") val dueDateMillis: Long? = null,
  val notes: String = "",
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "purchase_invoice_items",
  foreignKeys = [
    ForeignKey(
      entity = PurchaseInvoiceEntity::class,
      parentColumns = ["id"],
      childColumns = ["invoice_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["invoice_id"]), Index(value = ["product_id"])],
)
data class PurchaseInvoiceItemEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "invoice_id") val invoiceId: String,
  @ColumnInfo(name = "product_id") val productId: String,
  @ColumnInfo(name = "product_name") val productName: String,
  @ColumnInfo(name = "batch_number") val batchNumber: String = "",
  @ColumnInfo(name = "expiry_date_millis") val expiryDateMillis: Long? = null,
  @ColumnInfo(name = "qty_milli") val qtyMilli: Long,
  @ColumnInfo(name = "unit_cost_paise") val unitCostPaise: Long,
  @ColumnInfo(name = "gst_bps") val gstBps: Int = 500,
  @ColumnInfo(name = "line_total_paise") val lineTotalPaise: Long,
)

@Entity(
  tableName = "supplier_payments",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["supplier_id"]),
    Index(value = ["shop_id", "idempotency_key"], unique = true),
  ],
)
data class SupplierPaymentEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "supplier_id") val supplierId: String,
  @ColumnInfo(name = "supplier_name") val supplierName: String,
  @ColumnInfo(name = "invoice_id") val invoiceId: String? = null,
  @ColumnInfo(name = "reference_number") val referenceNumber: String,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
  @ColumnInfo(name = "payment_mode") val paymentMode: String,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  val notes: String = "",
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)
