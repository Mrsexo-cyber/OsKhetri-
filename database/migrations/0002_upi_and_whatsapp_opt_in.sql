-- OSKHETRI Migration 0002: UPI handle on shops & WhatsApp opt-in on customers
ALTER TABLE shops ADD COLUMN upi_id TEXT NOT NULL DEFAULT '';
ALTER TABLE customers ADD COLUMN whatsapp_opt_in INTEGER NOT NULL DEFAULT 1;
