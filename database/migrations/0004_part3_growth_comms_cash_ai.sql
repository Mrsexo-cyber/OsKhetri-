-- OSKHETRI Migration 0004 (Part 3: WhatsApp Command Center, Customer Growth, Supplier Delivery, Cash Drawer & Expenses)

ALTER TABLE customers ADD COLUMN loyalty_points INTEGER NOT NULL DEFAULT 0;
ALTER TABLE customers ADD COLUMN last_purchase_at INTEGER;

ALTER TABLE purchase_orders ADD COLUMN delivery_status TEXT NOT NULL DEFAULT 'PENDING_DISPATCH';
ALTER TABLE purchase_orders ADD COLUMN expected_delivery_millis INTEGER;
ALTER TABLE purchase_orders ADD COLUMN delivered_at INTEGER;

CREATE TABLE IF NOT EXISTS whatsapp_templates (
  id TEXT NOT NULL PRIMARY KEY,
  shop_id TEXT NOT NULL,
  category TEXT NOT NULL,
  title TEXT NOT NULL,
  body_template TEXT NOT NULL,
  is_quick_reply INTEGER NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS index_whatsapp_templates_shop_id ON whatsapp_templates(shop_id);
CREATE INDEX IF NOT EXISTS index_whatsapp_templates_category ON whatsapp_templates(category);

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
);
CREATE INDEX IF NOT EXISTS index_whatsapp_message_logs_shop_id ON whatsapp_message_logs(shop_id);
CREATE INDEX IF NOT EXISTS index_whatsapp_message_logs_recipient_id ON whatsapp_message_logs(recipient_id);
CREATE INDEX IF NOT EXISTS index_whatsapp_message_logs_created_at ON whatsapp_message_logs(created_at);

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
);
CREATE INDEX IF NOT EXISTS index_customer_reward_offers_shop_id ON customer_reward_offers(shop_id);
CREATE INDEX IF NOT EXISTS index_customer_reward_offers_customer_id ON customer_reward_offers(customer_id);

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
);
CREATE INDEX IF NOT EXISTS index_cash_drawer_sessions_shop_id ON cash_drawer_sessions(shop_id);
CREATE UNIQUE INDEX IF NOT EXISTS index_cash_drawer_sessions_shop_id_business_date ON cash_drawer_sessions(shop_id, business_date);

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
);
CREATE INDEX IF NOT EXISTS index_cash_ledger_entries_shop_id ON cash_ledger_entries(shop_id);
CREATE INDEX IF NOT EXISTS index_cash_ledger_entries_drawer_session_id ON cash_ledger_entries(drawer_session_id);
CREATE UNIQUE INDEX IF NOT EXISTS index_cash_ledger_entries_shop_id_idempotency_key ON cash_ledger_entries(shop_id, idempotency_key);
