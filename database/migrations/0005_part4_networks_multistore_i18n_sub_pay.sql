-- OSKHETRI Migration 0005: Part 4 Shared Barcode Network, Kirana Network, Multi-Store Governance, Languages & Subscription Payments

ALTER TABLE users ADD COLUMN IF NOT EXISTS preferred_language TEXT NOT NULL DEFAULT 'en';
ALTER TABLE customers ADD COLUMN IF NOT EXISTS preferred_receipt_language TEXT NOT NULL DEFAULT 'en';

ALTER TABLE shops ADD COLUMN IF NOT EXISTS network_discoverable BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE shops ADD COLUMN IF NOT EXISTS share_stock_availability BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE shops ADD COLUMN IF NOT EXISTS service_radius_km INTEGER NOT NULL DEFAULT 5;
ALTER TABLE shops ADD COLUMN IF NOT EXISTS delivery_available BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE subscription_records ADD COLUMN IF NOT EXISTS trial_started_at BIGINT NOT NULL DEFAULT 0;
ALTER TABLE subscription_records ADD COLUMN IF NOT EXISTS trial_ends_at BIGINT NOT NULL DEFAULT 0;
ALTER TABLE subscription_records ADD COLUMN IF NOT EXISTS last_reminder_day INTEGER NOT NULL DEFAULT 0;
ALTER TABLE subscription_records ADD COLUMN IF NOT EXISTS activated_at BIGINT;
ALTER TABLE subscription_records ADD COLUMN IF NOT EXISTS auto_renew BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE subscription_records ADD COLUMN IF NOT EXISTS read_only_since BIGINT;

CREATE TABLE IF NOT EXISTS shared_barcode_catalog (
  id UUID PRIMARY KEY,
  barcode TEXT NOT NULL,
  product_name TEXT NOT NULL,
  brand TEXT NOT NULL,
  category TEXT NOT NULL,
  pack_size TEXT NOT NULL,
  variant_label TEXT NOT NULL,
  unit TEXT NOT NULL DEFAULT 'pcs',
  image_uri TEXT NOT NULL DEFAULT '',
  mrp_paise BIGINT NOT NULL,
  regional_names_json JSONB NOT NULL DEFAULT '{}'::jsonb,
  normalized_dedup_key TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'PENDING_MODERATION',
  catalog_version INTEGER NOT NULL DEFAULT 1,
  contributed_by_shop_id UUID NOT NULL,
  contributed_by_user_id UUID NOT NULL,
  verified_by_user_id UUID,
  moderation_notes TEXT NOT NULL DEFAULT '',
  duplicate_of_id UUID,
  cached_offline BOOLEAN NOT NULL DEFAULT TRUE,
  created_at BIGINT NOT NULL,
  updated_at BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_shared_catalog_barcode ON shared_barcode_catalog(barcode);
CREATE INDEX IF NOT EXISTS idx_shared_catalog_status ON shared_barcode_catalog(status);
CREATE INDEX IF NOT EXISTS idx_shared_catalog_dedup ON shared_barcode_catalog(normalized_dedup_key);

CREATE TABLE IF NOT EXISTS network_merchant_profiles (
  id UUID PRIMARY KEY,
  shop_id UUID,
  shop_code TEXT NOT NULL UNIQUE,
  business_name TEXT NOT NULL,
  node_type TEXT NOT NULL DEFAULT 'KIRANA',
  city TEXT NOT NULL,
  state TEXT NOT NULL,
  pincode TEXT NOT NULL DEFAULT '',
  distance_km DOUBLE PRECISION,
  opt_in_stock_visible BOOLEAN NOT NULL DEFAULT FALSE,
  opt_in_stock_summary TEXT NOT NULL DEFAULT '',
  delivery_supported BOOLEAN NOT NULL DEFAULT FALSE,
  reputation_score_bps INTEGER NOT NULL DEFAULT 0,
  verified_tx_count INTEGER NOT NULL DEFAULT 0,
  source_mode TEXT NOT NULL DEFAULT 'SERVER_SYNCED',
  last_synced_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS network_stock_exchanges (
  id UUID PRIMARY KEY,
  requester_shop_id UUID NOT NULL,
  requester_shop_name TEXT NOT NULL,
  provider_shop_id UUID NOT NULL,
  provider_shop_name TEXT NOT NULL,
  barcode TEXT NOT NULL DEFAULT '',
  product_name TEXT NOT NULL,
  unit TEXT NOT NULL DEFAULT 'pcs',
  qty_milli BIGINT NOT NULL,
  agreed_unit_cost_paise BIGINT NOT NULL,
  requester_approved BOOLEAN NOT NULL DEFAULT TRUE,
  provider_approved BOOLEAN NOT NULL DEFAULT FALSE,
  status TEXT NOT NULL DEFAULT 'REQUESTED',
  delivery_mode TEXT NOT NULL DEFAULT 'SELF_PICKUP',
  delivery_eta_notes TEXT NOT NULL DEFAULT '',
  delivery_status TEXT NOT NULL DEFAULT 'PENDING',
  reference_number TEXT NOT NULL UNIQUE,
  created_at BIGINT NOT NULL,
  updated_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS network_messages (
  id UUID PRIMARY KEY,
  sender_shop_id UUID NOT NULL,
  sender_name TEXT NOT NULL,
  recipient_shop_id UUID NOT NULL,
  recipient_name TEXT NOT NULL,
  exchange_id UUID,
  message_body TEXT NOT NULL,
  created_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS group_purchase_pools (
  id UUID PRIMARY KEY,
  pool_code TEXT NOT NULL UNIQUE,
  lead_shop_id UUID NOT NULL,
  lead_shop_name TEXT NOT NULL,
  distributor_name TEXT NOT NULL,
  product_name TEXT NOT NULL,
  barcode TEXT NOT NULL DEFAULT '',
  unit TEXT NOT NULL DEFAULT 'pcs',
  target_qty_milli BIGINT NOT NULL,
  pledged_qty_milli BIGINT NOT NULL,
  pool_unit_price_paise BIGINT NOT NULL,
  city TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'OPEN',
  closes_at BIGINT NOT NULL,
  created_at BIGINT NOT NULL,
  updated_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS group_purchase_pledges (
  id UUID PRIMARY KEY,
  pool_id UUID NOT NULL,
  shop_id UUID NOT NULL,
  shop_name TEXT NOT NULL,
  qty_milli BIGINT NOT NULL,
  approved BOOLEAN NOT NULL DEFAULT TRUE,
  created_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS approval_requests (
  id UUID PRIMARY KEY,
  shop_id UUID NOT NULL,
  requested_by_user_id UUID NOT NULL,
  requested_by_name TEXT NOT NULL,
  action_type TEXT NOT NULL,
  entity_id UUID,
  summary TEXT NOT NULL,
  amount_paise BIGINT NOT NULL DEFAULT 0,
  status TEXT NOT NULL DEFAULT 'PENDING',
  reviewed_by_user_id UUID,
  review_notes TEXT NOT NULL DEFAULT '',
  created_at BIGINT NOT NULL,
  reviewed_at BIGINT
);

CREATE TABLE IF NOT EXISTS subscription_payments (
  id UUID PRIMARY KEY,
  shop_id UUID NOT NULL,
  actor_user_id UUID NOT NULL,
  order_id TEXT NOT NULL UNIQUE,
  payment_id TEXT,
  provider_name TEXT NOT NULL,
  payment_method TEXT NOT NULL DEFAULT 'UPI',
  amount_paise BIGINT NOT NULL,
  currency TEXT NOT NULL DEFAULT 'INR',
  status TEXT NOT NULL DEFAULT 'CREATED',
  receipt_number TEXT NOT NULL DEFAULT '',
  webhook_signature_verified BOOLEAN NOT NULL DEFAULT FALSE,
  webhook_event_id TEXT,
  refund_id TEXT,
  refund_amount_paise BIGINT NOT NULL DEFAULT 0,
  refund_reason TEXT NOT NULL DEFAULT '',
  reconciled BOOLEAN NOT NULL DEFAULT FALSE,
  failure_reason TEXT NOT NULL DEFAULT '',
  created_at BIGINT NOT NULL,
  updated_at BIGINT NOT NULL
);
