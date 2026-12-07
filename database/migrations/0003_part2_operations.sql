-- OSKHETRI Migration 0003: Part 2 Kirana Business Operations Schema
-- Preserves all Part 1 tenant tables and adds normalized tables for Smart POS,
-- Digital Khata item-wise ledger, Product Variants, Batch/Expiry Inventory,
-- Traceable Stock Movements, Inter-Store Transfers, Suppliers, and Purchases.

ALTER TABLE products ADD COLUMN brand TEXT NOT NULL DEFAULT '';
ALTER TABLE products ADD COLUMN pack_size TEXT NOT NULL DEFAULT '';
ALTER TABLE products ADD COLUMN purchase_cost_paise INTEGER NOT NULL DEFAULT 0;
ALTER TABLE products ADD COLUMN hsn_code TEXT NOT NULL DEFAULT '';
ALTER TABLE products ADD COLUMN is_tax_inclusive INTEGER NOT NULL DEFAULT 1;
ALTER TABLE products ADD COLUMN image_uri TEXT NOT NULL DEFAULT '';
ALTER TABLE products ADD COLUMN is_quick_shortcut INTEGER NOT NULL DEFAULT 0;
ALTER TABLE products ADD COLUMN sold_units_milli INTEGER NOT NULL DEFAULT 0;
ALTER TABLE products ADD COLUMN last_sold_at INTEGER;

ALTER TABLE customers ADD COLUMN opening_balance_paise INTEGER NOT NULL DEFAULT 0;
ALTER TABLE customers ADD COLUMN due_date_millis INTEGER;
ALTER TABLE customers ADD COLUMN notes TEXT NOT NULL DEFAULT '';

ALTER TABLE transactions ADD COLUMN idempotency_key TEXT;
ALTER TABLE transactions ADD COLUMN linked_bill_id TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_shop_id_idempotency_key
  ON transactions(shop_id, idempotency_key);

ALTER TABLE sync_queue ADD COLUMN local_version INTEGER NOT NULL DEFAULT 1;
ALTER TABLE sync_queue ADD COLUMN remote_version INTEGER NOT NULL DEFAULT 1;
ALTER TABLE sync_queue ADD COLUMN conflict_json TEXT;

CREATE TABLE IF NOT EXISTS product_variants (
  id TEXT NOT NULL PRIMARY KEY,
  shop_id TEXT NOT NULL,
  product_id TEXT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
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
  updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS stock_batches (
  id TEXT NOT NULL PRIMARY KEY,
  shop_id TEXT NOT NULL,
  product_id TEXT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
  variant_id TEXT,
  batch_number TEXT NOT NULL,
  expiry_date_millis INTEGER,
  purchase_cost_paise INTEGER NOT NULL DEFAULT 0,
  qty_initial_milli INTEGER NOT NULL,
  qty_remaining_milli INTEGER NOT NULL,
  purchase_invoice_id TEXT,
  received_at INTEGER NOT NULL
);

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
);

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
  reference_number TEXT NOT NULL UNIQUE,
  status TEXT NOT NULL DEFAULT 'COMPLETED',
  notes TEXT NOT NULL DEFAULT '',
  actor_user_id TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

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
);

CREATE TABLE IF NOT EXISTS sale_bills (
  id TEXT NOT NULL PRIMARY KEY,
  shop_id TEXT NOT NULL,
  bill_number TEXT NOT NULL UNIQUE,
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
  created_at INTEGER NOT NULL,
  UNIQUE(shop_id, idempotency_key)
);

CREATE TABLE IF NOT EXISTS sale_bill_items (
  id TEXT NOT NULL PRIMARY KEY,
  shop_id TEXT NOT NULL,
  bill_id TEXT NOT NULL REFERENCES sale_bills(id) ON DELETE CASCADE,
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
  is_rupee_mode INTEGER NOT NULL DEFAULT 0
);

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
  created_at INTEGER NOT NULL,
  UNIQUE(shop_id, idempotency_key)
);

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
  updated_at INTEGER NOT NULL,
  UNIQUE(shop_id, phone)
);

CREATE TABLE IF NOT EXISTS purchase_orders (
  id TEXT NOT NULL PRIMARY KEY,
  shop_id TEXT NOT NULL,
  supplier_id TEXT NOT NULL,
  supplier_name TEXT NOT NULL,
  po_number TEXT NOT NULL UNIQUE,
  status TEXT NOT NULL DEFAULT 'ORDERED',
  expected_total_paise INTEGER NOT NULL,
  notes TEXT NOT NULL DEFAULT '',
  actor_user_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS purchase_order_items (
  id TEXT NOT NULL PRIMARY KEY,
  shop_id TEXT NOT NULL,
  po_id TEXT NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
  product_id TEXT NOT NULL,
  product_name TEXT NOT NULL,
  unit TEXT NOT NULL,
  ordered_qty_milli INTEGER NOT NULL,
  received_qty_milli INTEGER NOT NULL DEFAULT 0,
  unit_cost_paise INTEGER NOT NULL,
  gst_bps INTEGER NOT NULL DEFAULT 500
);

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
  created_at INTEGER NOT NULL,
  UNIQUE(shop_id, idempotency_key)
);

CREATE TABLE IF NOT EXISTS purchase_invoice_items (
  id TEXT NOT NULL PRIMARY KEY,
  shop_id TEXT NOT NULL,
  invoice_id TEXT NOT NULL REFERENCES purchase_invoices(id) ON DELETE CASCADE,
  product_id TEXT NOT NULL,
  product_name TEXT NOT NULL,
  batch_number TEXT NOT NULL DEFAULT '',
  expiry_date_millis INTEGER,
  qty_milli INTEGER NOT NULL,
  unit_cost_paise INTEGER NOT NULL,
  gst_bps INTEGER NOT NULL DEFAULT 500,
  line_total_paise INTEGER NOT NULL
);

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
  created_at INTEGER NOT NULL,
  UNIQUE(shop_id, idempotency_key)
);
