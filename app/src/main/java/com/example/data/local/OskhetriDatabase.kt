package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    UserEntity::class,
    SessionEntity::class,
    ShopEntity::class,
    RoleEntity::class,
    PermissionEntity::class,
    RolePermissionCrossRef::class,
    ShopMembershipEntity::class,
    ProductEntity::class,
    CustomerEntity::class,
    TransactionEntity::class,
    AuditEventEntity::class,
    SubscriptionRecordEntity::class,
    SyncQueueEntity::class,
    ProductVariantEntity::class,
    StockBatchEntity::class,
    StockMovementEntity::class,
    StockTransferEntity::class,
    HeldBillEntity::class,
    SaleBillEntity::class,
    SaleBillItemEntity::class,
    KhataLedgerEntryEntity::class,
    SupplierEntity::class,
    PurchaseOrderEntity::class,
    PurchaseOrderItemEntity::class,
    PurchaseInvoiceEntity::class,
    PurchaseInvoiceItemEntity::class,
    SupplierPaymentEntity::class,
    WhatsAppTemplateEntity::class,
    WhatsAppMessageLogEntity::class,
    CustomerRewardOfferEntity::class,
    CashDrawerSessionEntity::class,
    CashLedgerEntryEntity::class,
    SharedBarcodeCatalogEntity::class,
    NetworkMerchantProfileEntity::class,
    NetworkStockExchangeEntity::class,
    NetworkMessageEntity::class,
    GroupPurchasePoolEntity::class,
    GroupPurchasePledgeEntity::class,
    ApprovalRequestEntity::class,
    SubscriptionPaymentEntity::class,
  ],
  version = 5,
  exportSchema = false,
)
abstract class OskhetriDatabase : RoomDatabase() {
  abstract fun authDao(): AuthDao
  abstract fun rbacShopDao(): RbacShopDao
  abstract fun tenantOperationsDao(): TenantOperationsDao
  abstract fun catalogInventoryDao(): CatalogInventoryDao
  abstract fun posKhataDao(): PosKhataDao
  abstract fun purchaseSupplierDao(): PurchaseSupplierDao
  abstract fun growthCommsCashDao(): GrowthCommsCashDao
  abstract fun part4Dao(): Part4NetworkGovernanceDao

  companion object {
    const val DB_NAME = "oskhetri_kirana_os.db"

    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE shops ADD COLUMN upi_id TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE customers ADD COLUMN whatsapp_opt_in INTEGER NOT NULL DEFAULT 1")
      }
    }

    /**
     * Explicit schema migration v2 -> v3 (Part 2):
     * Extends products, customers, transactions, and sync_queue, and creates normalized tables for
     * POS bills, variants, batches, stock movements, transfers, Khata ledger, and Purchases.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE products ADD COLUMN brand TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE products ADD COLUMN pack_size TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE products ADD COLUMN purchase_cost_paise INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE products ADD COLUMN hsn_code TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE products ADD COLUMN is_tax_inclusive INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE products ADD COLUMN image_uri TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE products ADD COLUMN is_quick_shortcut INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE products ADD COLUMN sold_units_milli INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE products ADD COLUMN last_sold_at INTEGER")

        db.execSQL("ALTER TABLE customers ADD COLUMN opening_balance_paise INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE customers ADD COLUMN due_date_millis INTEGER")
        db.execSQL("ALTER TABLE customers ADD COLUMN notes TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE transactions ADD COLUMN idempotency_key TEXT")
        db.execSQL("ALTER TABLE transactions ADD COLUMN linked_bill_id TEXT")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_shop_id_idempotency_key ON transactions(shop_id, idempotency_key)")

        db.execSQL("ALTER TABLE sync_queue ADD COLUMN local_version INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE sync_queue ADD COLUMN remote_version INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE sync_queue ADD COLUMN conflict_json TEXT")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS product_variants (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            product_id TEXT NOT NULL,
            variant_name TEXT NOT NULL,
            pack_size TEXT NOT NULL,
            sku_suffix TEXT NOT NULL,
            barcode TEXT NOT NULL DEFAULT '',
            purchase_cost_paise INTEGER NOT NULL,
            mrp_paise INTEGER NOT NULL,
            selling_price_paise INTEGER NOT NULL,
            stock_milli INTEGER NOT NULL DEFAULT 0,
            is_default INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_product_variants_shop_id ON product_variants(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_product_variants_product_id ON product_variants(product_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_product_variants_barcode ON product_variants(barcode)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS stock_batches (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            product_id TEXT NOT NULL,
            variant_id TEXT,
            batch_number TEXT NOT NULL,
            expiry_date_millis INTEGER,
            purchase_cost_paise INTEGER NOT NULL DEFAULT 0,
            qty_initial_milli INTEGER NOT NULL,
            qty_remaining_milli INTEGER NOT NULL,
            purchase_invoice_id TEXT,
            received_at INTEGER NOT NULL,
            FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_batches_shop_id ON stock_batches(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_batches_product_id ON stock_batches(product_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_batches_expiry_date_millis ON stock_batches(expiry_date_millis)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS stock_movements (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            product_id TEXT NOT NULL,
            product_name TEXT NOT NULL,
            variant_id TEXT,
            batch_id TEXT,
            movement_type TEXT NOT NULL,
            delta_milli INTEGER NOT NULL,
            balance_after_milli INTEGER NOT NULL,
            reference_type TEXT NOT NULL,
            reference_id TEXT NOT NULL,
            reason TEXT NOT NULL,
            actor_user_id TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_shop_id ON stock_movements(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_product_id ON stock_movements(product_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_created_at ON stock_movements(created_at)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS stock_transfers (
            id TEXT NOT NULL PRIMARY KEY,
            from_shop_id TEXT NOT NULL,
            from_shop_name TEXT NOT NULL,
            to_shop_id TEXT NOT NULL,
            to_shop_name TEXT NOT NULL,
            product_id TEXT NOT NULL,
            product_name TEXT NOT NULL,
            qty_milli INTEGER NOT NULL,
            unit_cost_paise INTEGER NOT NULL,
            reference_number TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT 'COMPLETED',
            notes TEXT NOT NULL DEFAULT '',
            actor_user_id TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_transfers_from_shop_id ON stock_transfers(from_shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_transfers_to_shop_id ON stock_transfers(to_shop_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_stock_transfers_reference_number ON stock_transfers(reference_number)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS held_bills (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            label TEXT NOT NULL,
            customer_id TEXT,
            customer_name TEXT NOT NULL DEFAULT 'Walk-in Customer',
            discount_type TEXT NOT NULL DEFAULT 'FLAT_PAISE',
            discount_value INTEGER NOT NULL DEFAULT 0,
            tax_mode TEXT NOT NULL DEFAULT 'INCLUSIVE',
            cart_json TEXT NOT NULL,
            item_count INTEGER NOT NULL,
            total_paise INTEGER NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_held_bills_shop_id ON held_bills(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_held_bills_updated_at ON held_bills(updated_at)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS sale_bills (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            bill_number TEXT NOT NULL,
            idempotency_key TEXT NOT NULL,
            actor_user_id TEXT NOT NULL,
            customer_id TEXT,
            customer_name TEXT NOT NULL DEFAULT 'Walk-in Customer',
            subtotal_paise INTEGER NOT NULL,
            discount_paise INTEGER NOT NULL,
            taxable_paise INTEGER NOT NULL,
            cgst_paise INTEGER NOT NULL,
            sgst_paise INTEGER NOT NULL,
            total_gst_paise INTEGER NOT NULL,
            grand_total_paise INTEGER NOT NULL,
            payment_mode TEXT NOT NULL,
            cash_tendered_paise INTEGER NOT NULL DEFAULT 0,
            cash_change_paise INTEGER NOT NULL DEFAULT 0,
            paid_amount_paise INTEGER NOT NULL,
            khata_amount_paise INTEGER NOT NULL DEFAULT 0,
            tax_mode TEXT NOT NULL DEFAULT 'INCLUSIVE',
            status TEXT NOT NULL DEFAULT 'COMPLETED',
            returned_paise INTEGER NOT NULL DEFAULT 0,
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'PENDING',
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_bills_shop_id ON sale_bills(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_bills_customer_id ON sale_bills(customer_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sale_bills_bill_number ON sale_bills(bill_number)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sale_bills_shop_id_idempotency_key ON sale_bills(shop_id, idempotency_key)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS sale_bill_items (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            bill_id TEXT NOT NULL,
            product_id TEXT NOT NULL,
            variant_id TEXT,
            product_name TEXT NOT NULL,
            variant_label TEXT NOT NULL DEFAULT '',
            unit TEXT NOT NULL,
            qty_milli INTEGER NOT NULL,
            returned_qty_milli INTEGER NOT NULL DEFAULT 0,
            unit_price_paise INTEGER NOT NULL,
            purchase_cost_paise INTEGER NOT NULL DEFAULT 0,
            discount_paise INTEGER NOT NULL DEFAULT 0,
            gst_bps INTEGER NOT NULL DEFAULT 500,
            taxable_paise INTEGER NOT NULL,
            gst_paise INTEGER NOT NULL,
            line_total_paise INTEGER NOT NULL,
            is_loose_weight INTEGER NOT NULL DEFAULT 0,
            is_rupee_mode INTEGER NOT NULL DEFAULT 0,
            FOREIGN KEY(bill_id) REFERENCES sale_bills(id) ON DELETE CASCADE
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_bill_items_shop_id ON sale_bill_items(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_bill_items_bill_id ON sale_bill_items(bill_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_bill_items_product_id ON sale_bill_items(product_id)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS khata_ledger_entries (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            customer_id TEXT NOT NULL,
            entry_type TEXT NOT NULL,
            bill_id TEXT,
            bill_number TEXT,
            items_summary TEXT NOT NULL DEFAULT '',
            amount_paise INTEGER NOT NULL,
            balance_after_paise INTEGER NOT NULL,
            payment_mode TEXT NOT NULL DEFAULT 'KHATA',
            due_date_millis INTEGER,
            idempotency_key TEXT NOT NULL,
            notes TEXT NOT NULL DEFAULT '',
            actor_user_id TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_khata_ledger_entries_shop_id ON khata_ledger_entries(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_khata_ledger_entries_customer_id ON khata_ledger_entries(customer_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_khata_ledger_entries_bill_id ON khata_ledger_entries(bill_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_khata_ledger_entries_shop_id_idempotency_key ON khata_ledger_entries(shop_id, idempotency_key)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS suppliers (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            name TEXT NOT NULL,
            phone TEXT NOT NULL,
            gstin TEXT NOT NULL DEFAULT '',
            city TEXT NOT NULL DEFAULT '',
            payment_terms_days INTEGER NOT NULL DEFAULT 15,
            outstanding_due_paise INTEGER NOT NULL DEFAULT 0,
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'PENDING',
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_suppliers_shop_id ON suppliers(shop_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_suppliers_shop_id_phone ON suppliers(shop_id, phone)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS purchase_orders (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            supplier_id TEXT NOT NULL,
            supplier_name TEXT NOT NULL,
            po_number TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT 'ORDERED',
            expected_total_paise INTEGER NOT NULL,
            notes TEXT NOT NULL DEFAULT '',
            actor_user_id TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_orders_shop_id ON purchase_orders(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_orders_supplier_id ON purchase_orders(supplier_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_purchase_orders_po_number ON purchase_orders(po_number)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS purchase_order_items (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            po_id TEXT NOT NULL,
            product_id TEXT NOT NULL,
            product_name TEXT NOT NULL,
            unit TEXT NOT NULL,
            ordered_qty_milli INTEGER NOT NULL,
            received_qty_milli INTEGER NOT NULL DEFAULT 0,
            unit_cost_paise INTEGER NOT NULL,
            gst_bps INTEGER NOT NULL DEFAULT 500,
            FOREIGN KEY(po_id) REFERENCES purchase_orders(id) ON DELETE CASCADE
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_order_items_po_id ON purchase_order_items(po_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_order_items_product_id ON purchase_order_items(product_id)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS purchase_invoices (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            supplier_id TEXT NOT NULL,
            supplier_name TEXT NOT NULL,
            po_id TEXT,
            invoice_number TEXT NOT NULL,
            idempotency_key TEXT NOT NULL,
            is_return INTEGER NOT NULL DEFAULT 0,
            subtotal_paise INTEGER NOT NULL,
            gst_paise INTEGER NOT NULL,
            total_paise INTEGER NOT NULL,
            paid_paise INTEGER NOT NULL,
            payment_mode TEXT NOT NULL,
            due_date_millis INTEGER,
            notes TEXT NOT NULL DEFAULT '',
            actor_user_id TEXT NOT NULL,
            sync_status TEXT NOT NULL DEFAULT 'PENDING',
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_invoices_shop_id ON purchase_invoices(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_invoices_supplier_id ON purchase_invoices(supplier_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_invoices_invoice_number ON purchase_invoices(invoice_number)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_purchase_invoices_shop_id_idempotency_key ON purchase_invoices(shop_id, idempotency_key)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS purchase_invoice_items (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            invoice_id TEXT NOT NULL,
            product_id TEXT NOT NULL,
            product_name TEXT NOT NULL,
            batch_number TEXT NOT NULL DEFAULT '',
            expiry_date_millis INTEGER,
            qty_milli INTEGER NOT NULL,
            unit_cost_paise INTEGER NOT NULL,
            gst_bps INTEGER NOT NULL DEFAULT 500,
            line_total_paise INTEGER NOT NULL,
            FOREIGN KEY(invoice_id) REFERENCES purchase_invoices(id) ON DELETE CASCADE
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_invoice_items_invoice_id ON purchase_invoice_items(invoice_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_invoice_items_product_id ON purchase_invoice_items(product_id)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS supplier_payments (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            supplier_id TEXT NOT NULL,
            supplier_name TEXT NOT NULL,
            invoice_id TEXT,
            reference_number TEXT NOT NULL,
            idempotency_key TEXT NOT NULL,
            payment_mode TEXT NOT NULL,
            amount_paise INTEGER NOT NULL,
            notes TEXT NOT NULL DEFAULT '',
            actor_user_id TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_payments_shop_id ON supplier_payments(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_payments_supplier_id ON supplier_payments(supplier_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_supplier_payments_shop_id_idempotency_key ON supplier_payments(shop_id, idempotency_key)")
      }
    }

    /**
     * Explicit schema migration v3 -> v4 (Part 3):
     * Extends customers & purchase_orders and adds WhatsApp templates/logs, customer rewards/offers,
     * and daily cash drawer reconciliation & cash/withdrawal ledger tables.
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE customers ADD COLUMN loyalty_points INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE customers ADD COLUMN last_purchase_at INTEGER")

        db.execSQL("ALTER TABLE purchase_orders ADD COLUMN delivery_status TEXT NOT NULL DEFAULT 'PENDING_DISPATCH'")
        db.execSQL("ALTER TABLE purchase_orders ADD COLUMN expected_delivery_millis INTEGER")
        db.execSQL("ALTER TABLE purchase_orders ADD COLUMN delivered_at INTEGER")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS whatsapp_templates (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            category TEXT NOT NULL,
            title TEXT NOT NULL,
            body_template TEXT NOT NULL,
            is_quick_reply INTEGER NOT NULL DEFAULT 0,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_whatsapp_templates_shop_id ON whatsapp_templates(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_whatsapp_templates_category ON whatsapp_templates(category)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS whatsapp_message_logs (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            recipient_type TEXT NOT NULL,
            recipient_id TEXT,
            recipient_name TEXT NOT NULL,
            recipient_phone TEXT NOT NULL,
            category TEXT NOT NULL,
            message_body TEXT NOT NULL,
            attachment_label TEXT NOT NULL DEFAULT '',
            channel TEXT NOT NULL,
            delivery_status TEXT NOT NULL,
            consent_verified INTEGER NOT NULL,
            merchant_approved INTEGER NOT NULL DEFAULT 1,
            provider_message_id TEXT,
            actor_user_id TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_whatsapp_message_logs_shop_id ON whatsapp_message_logs(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_whatsapp_message_logs_recipient_id ON whatsapp_message_logs(recipient_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_whatsapp_message_logs_created_at ON whatsapp_message_logs(created_at)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS customer_reward_offers (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            customer_id TEXT NOT NULL,
            customer_name TEXT NOT NULL,
            entry_kind TEXT NOT NULL,
            points_delta INTEGER NOT NULL DEFAULT 0,
            title TEXT NOT NULL,
            offer_code TEXT NOT NULL DEFAULT '',
            discount_percent_bps INTEGER NOT NULL DEFAULT 0,
            min_spend_paise INTEGER NOT NULL DEFAULT 0,
            is_redeemed INTEGER NOT NULL DEFAULT 0,
            expires_at INTEGER,
            actor_user_id TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_customer_reward_offers_shop_id ON customer_reward_offers(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_customer_reward_offers_customer_id ON customer_reward_offers(customer_id)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS cash_drawer_sessions (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            business_date TEXT NOT NULL,
            opening_cash_paise INTEGER NOT NULL,
            expected_closing_cash_paise INTEGER NOT NULL DEFAULT 0,
            counted_closing_cash_paise INTEGER,
            discrepancy_paise INTEGER NOT NULL DEFAULT 0,
            status TEXT NOT NULL DEFAULT 'OPEN',
            notes TEXT NOT NULL DEFAULT '',
            opened_by_user_id TEXT NOT NULL,
            closed_by_user_id TEXT,
            opened_at INTEGER NOT NULL,
            closed_at INTEGER
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_cash_drawer_sessions_shop_id ON cash_drawer_sessions(shop_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_cash_drawer_sessions_shop_id_business_date ON cash_drawer_sessions(shop_id, business_date)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS cash_ledger_entries (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            drawer_session_id TEXT,
            kind TEXT NOT NULL,
            category TEXT NOT NULL,
            payment_mode TEXT NOT NULL DEFAULT 'CASH',
            amount_paise INTEGER NOT NULL,
            reference_number TEXT NOT NULL,
            idempotency_key TEXT NOT NULL,
            notes TEXT NOT NULL DEFAULT '',
            actor_user_id TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_cash_ledger_entries_shop_id ON cash_ledger_entries(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_cash_ledger_entries_drawer_session_id ON cash_ledger_entries(drawer_session_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_cash_ledger_entries_shop_id_idempotency_key ON cash_ledger_entries(shop_id, idempotency_key)")
      }
    }

    /**
     * Explicit schema migration v4 -> v5 (Part 4):
     * Extends users, shops, customers, subscription_records and adds tables for Shared Barcode Catalog,
     * Kirana Network directory, Dual-Approval Stock Exchanges, Merchant Messaging, Group Purchasing,
     * Multi-Store Approvals, and Verified ₹299 Subscription Payments.
     */
    val MIGRATION_4_5 = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE users ADD COLUMN preferred_language TEXT NOT NULL DEFAULT 'en'")
        db.execSQL("ALTER TABLE customers ADD COLUMN preferred_receipt_language TEXT NOT NULL DEFAULT 'en'")

        db.execSQL("ALTER TABLE shops ADD COLUMN network_discoverable INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE shops ADD COLUMN share_stock_availability INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE shops ADD COLUMN service_radius_km INTEGER NOT NULL DEFAULT 5")
        db.execSQL("ALTER TABLE shops ADD COLUMN delivery_available INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE subscription_records ADD COLUMN trial_started_at INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE subscription_records ADD COLUMN trial_ends_at INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE subscription_records ADD COLUMN last_reminder_day INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE subscription_records ADD COLUMN activated_at INTEGER")
        db.execSQL("ALTER TABLE subscription_records ADD COLUMN auto_renew INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE subscription_records ADD COLUMN read_only_since INTEGER")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS shared_barcode_catalog (
            id TEXT NOT NULL PRIMARY KEY,
            barcode TEXT NOT NULL,
            product_name TEXT NOT NULL,
            brand TEXT NOT NULL,
            category TEXT NOT NULL,
            pack_size TEXT NOT NULL,
            variant_label TEXT NOT NULL,
            unit TEXT NOT NULL DEFAULT 'pcs',
            image_uri TEXT NOT NULL DEFAULT '',
            mrp_paise INTEGER NOT NULL,
            regional_names_json TEXT NOT NULL DEFAULT '{}',
            normalized_dedup_key TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT 'PENDING_MODERATION',
            catalog_version INTEGER NOT NULL DEFAULT 1,
            contributed_by_shop_id TEXT NOT NULL,
            contributed_by_user_id TEXT NOT NULL,
            verified_by_user_id TEXT,
            moderation_notes TEXT NOT NULL DEFAULT '',
            duplicate_of_id TEXT,
            cached_offline INTEGER NOT NULL DEFAULT 1,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_shared_barcode_catalog_barcode ON shared_barcode_catalog(barcode)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_shared_barcode_catalog_status ON shared_barcode_catalog(status)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_shared_barcode_catalog_normalized_dedup_key ON shared_barcode_catalog(normalized_dedup_key)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS network_merchant_profiles (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT,
            shop_code TEXT NOT NULL,
            business_name TEXT NOT NULL,
            node_type TEXT NOT NULL DEFAULT 'KIRANA',
            city TEXT NOT NULL,
            state TEXT NOT NULL,
            pincode TEXT NOT NULL DEFAULT '',
            distance_km REAL,
            opt_in_stock_visible INTEGER NOT NULL DEFAULT 0,
            opt_in_stock_summary TEXT NOT NULL DEFAULT '',
            delivery_supported INTEGER NOT NULL DEFAULT 0,
            reputation_score_bps INTEGER NOT NULL DEFAULT 0,
            verified_tx_count INTEGER NOT NULL DEFAULT 0,
            source_mode TEXT NOT NULL DEFAULT 'SERVER_SYNCED',
            last_synced_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_network_merchant_profiles_shop_code ON network_merchant_profiles(shop_code)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_network_merchant_profiles_node_type ON network_merchant_profiles(node_type)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_network_merchant_profiles_city ON network_merchant_profiles(city)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS network_stock_exchanges (
            id TEXT NOT NULL PRIMARY KEY,
            requester_shop_id TEXT NOT NULL,
            requester_shop_name TEXT NOT NULL,
            provider_shop_id TEXT NOT NULL,
            provider_shop_name TEXT NOT NULL,
            barcode TEXT NOT NULL DEFAULT '',
            product_name TEXT NOT NULL,
            unit TEXT NOT NULL DEFAULT 'pcs',
            qty_milli INTEGER NOT NULL,
            agreed_unit_cost_paise INTEGER NOT NULL,
            requester_approved INTEGER NOT NULL DEFAULT 1,
            provider_approved INTEGER NOT NULL DEFAULT 0,
            status TEXT NOT NULL DEFAULT 'REQUESTED',
            delivery_mode TEXT NOT NULL DEFAULT 'SELF_PICKUP',
            delivery_eta_notes TEXT NOT NULL DEFAULT '',
            delivery_status TEXT NOT NULL DEFAULT 'PENDING',
            reference_number TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_network_stock_exchanges_requester_shop_id ON network_stock_exchanges(requester_shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_network_stock_exchanges_provider_shop_id ON network_stock_exchanges(provider_shop_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_network_stock_exchanges_reference_number ON network_stock_exchanges(reference_number)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS network_messages (
            id TEXT NOT NULL PRIMARY KEY,
            sender_shop_id TEXT NOT NULL,
            sender_name TEXT NOT NULL,
            recipient_shop_id TEXT NOT NULL,
            recipient_name TEXT NOT NULL,
            exchange_id TEXT,
            message_body TEXT NOT NULL,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_network_messages_sender_shop_id ON network_messages(sender_shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_network_messages_recipient_shop_id ON network_messages(recipient_shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_network_messages_created_at ON network_messages(created_at)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS group_purchase_pools (
            id TEXT NOT NULL PRIMARY KEY,
            pool_code TEXT NOT NULL,
            lead_shop_id TEXT NOT NULL,
            lead_shop_name TEXT NOT NULL,
            distributor_name TEXT NOT NULL,
            product_name TEXT NOT NULL,
            barcode TEXT NOT NULL DEFAULT '',
            unit TEXT NOT NULL DEFAULT 'pcs',
            target_qty_milli INTEGER NOT NULL,
            pledged_qty_milli INTEGER NOT NULL,
            pool_unit_price_paise INTEGER NOT NULL,
            city TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT 'OPEN',
            closes_at INTEGER NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_group_purchase_pools_pool_code ON group_purchase_pools(pool_code)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_group_purchase_pools_city ON group_purchase_pools(city)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_group_purchase_pools_status ON group_purchase_pools(status)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS group_purchase_pledges (
            id TEXT NOT NULL PRIMARY KEY,
            pool_id TEXT NOT NULL,
            shop_id TEXT NOT NULL,
            shop_name TEXT NOT NULL,
            qty_milli INTEGER NOT NULL,
            approved INTEGER NOT NULL DEFAULT 1,
            created_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_group_purchase_pledges_pool_id ON group_purchase_pledges(pool_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_group_purchase_pledges_shop_id ON group_purchase_pledges(shop_id)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS approval_requests (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            requested_by_user_id TEXT NOT NULL,
            requested_by_name TEXT NOT NULL,
            action_type TEXT NOT NULL,
            entity_id TEXT,
            summary TEXT NOT NULL,
            amount_paise INTEGER NOT NULL DEFAULT 0,
            status TEXT NOT NULL DEFAULT 'PENDING',
            reviewed_by_user_id TEXT,
            review_notes TEXT NOT NULL DEFAULT '',
            created_at INTEGER NOT NULL,
            reviewed_at INTEGER
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_approval_requests_shop_id ON approval_requests(shop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_approval_requests_status ON approval_requests(status)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS subscription_payments (
            id TEXT NOT NULL PRIMARY KEY,
            shop_id TEXT NOT NULL,
            actor_user_id TEXT NOT NULL,
            order_id TEXT NOT NULL,
            payment_id TEXT,
            provider_name TEXT NOT NULL,
            payment_method TEXT NOT NULL DEFAULT 'UPI',
            amount_paise INTEGER NOT NULL,
            currency TEXT NOT NULL DEFAULT 'INR',
            status TEXT NOT NULL DEFAULT 'CREATED',
            receipt_number TEXT NOT NULL DEFAULT '',
            webhook_signature_verified INTEGER NOT NULL DEFAULT 0,
            webhook_event_id TEXT,
            refund_id TEXT,
            refund_amount_paise INTEGER NOT NULL DEFAULT 0,
            refund_reason TEXT NOT NULL DEFAULT '',
            reconciled INTEGER NOT NULL DEFAULT 0,
            failure_reason TEXT NOT NULL DEFAULT '',
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_subscription_payments_shop_id ON subscription_payments(shop_id)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_subscription_payments_order_id ON subscription_payments(order_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_subscription_payments_webhook_event_id ON subscription_payments(webhook_event_id)")
      }
    }

    @Volatile
    private var INSTANCE: OskhetriDatabase? = null

    fun getInstance(context: Context): OskhetriDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          OskhetriDatabase::class.java,
          DB_NAME,
        )
          .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
          .build()
          .also { INSTANCE = it }
      }
    }

    suspend fun seedRbacMetadata(rbacDao: RbacShopDao) {
      val roles = listOf(
        RoleEntity(
          id = "role_owner",
          code = RoleCode.OWNER.name,
          name = "Owner",
          description = "Full store ownership, staff RBAC, billing, ledger, subscription, and exports.",
        ),
        RoleEntity(
          id = "role_manager",
          code = RoleCode.MANAGER.name,
          name = "Manager",
          description = "Operations lead for billing, khata, inventory, purchases, analytics, and exports.",
        ),
        RoleEntity(
          id = "role_cashier",
          code = RoleCode.CASHIER.name,
          name = "Cashier",
          description = "Front-counter POS billing and khata collection access.",
        ),
      )
      rbacDao.insertRoles(roles)

      val permissions = PermissionKey.entries.map { perm ->
        PermissionEntity(
          id = "perm_${perm.name.lowercase()}",
          permKey = perm.key,
          description = perm.description,
        )
      }
      rbacDao.insertPermissions(permissions)

      val ownerMappings = PermissionKey.entries.map { perm ->
        RolePermissionCrossRef("role_owner", "perm_${perm.name.lowercase()}")
      }
      val managerPerms = listOf(
        PermissionKey.BILLING_CREATE,
        PermissionKey.KHATA_WRITE,
        PermissionKey.INVENTORY_WRITE,
        PermissionKey.PURCHASES_WRITE,
        PermissionKey.EXPENSES_WRITE,
        PermissionKey.ANALYTICS_READ,
        PermissionKey.AUDIT_READ,
        PermissionKey.BACKUP_EXPORT,
      ).map { RolePermissionCrossRef("role_manager", "perm_${it.name.lowercase()}") }

      val cashierPerms = listOf(
        PermissionKey.BILLING_CREATE,
        PermissionKey.KHATA_WRITE,
      ).map { RolePermissionCrossRef("role_cashier", "perm_${it.name.lowercase()}") }

      rbacDao.insertRolePermissions(ownerMappings + managerPerms + cashierPerms)
    }
  }
}
