# OSKHETRI Database Schema & Migrations (v5)

## Engine & Strategy
- **Client Offline Store**: Room SQLite (`oskhetri_kirana_os.db`, schema version `5`) with foreign-key constraints and tenant-scoped indexes.
- **Server Reference DDL**: Normalized SQL migrations under `database/migrations/` (`0001_initial_schema.sql`, `0002_upi_and_whatsapp_opt_in.sql`, `0003_part2_operations.sql`, `0004_part3_growth_comms_cash_ai.sql`, `0005_part4_networks_multistore_i18n_sub_pay.sql`).
- **Primary Keys**: UUID v4 strings (`IdGenerator.newUuid()`) generated offline-safe on creation.

## Normalized Tables (40 Entities)
### Part 1 Core Auth, Tenant & Ledger Tables (13)
1. `users`: Owner/staff identity, PBKDF2 hash & salt, verification, password reset, optional TOTP 2FA, plus Part 4 `preferred_language` (11-language support).
2. `sessions`: Device sessions storing SHA-256 `token_hash`, `active_shop_id`, revocation state, and expiry.
3. `shops`: Tenant stores (`shop_code`, `name`, `city`, `state`, `gstin`, `upi_id`, `network_discoverable`, `share_stock_availability`, `service_radius_km`, `delivery_available`, `sync_status`).
4. `roles`: Normalized RBAC roles (`OWNER`, `MANAGER`, `CASHIER`).
5. `permissions`: Granular RBAC keys (`shop:manage`, `staff:manage`, `billing:create`, `khata:write`, `inventory:write`, `purchases:write`, `expenses:write`, `analytics:read`, `audit:read`, `subscription:manage`, `backup:export`).
6. `role_permissions`: Many-to-many join mapping roles to permissions.
7. `shop_memberships`: Unique `(shop_id, user_id)` binding users to stores.
8. `products`: Tenant-isolated SKUs with `brand`, `pack_size`, `purchase_cost_paise`, `mrp_paise`, `selling_price_paise`, `gst_bps`, `hsn_code`, `is_tax_inclusive`, `image_uri`, `is_quick_shortcut`, `sold_units_milli`, `last_sold_at`.
9. `customers`: Tenant-isolated Khata accounts with `opening_balance_paise`, `khata_balance_paise`, `credit_limit_paise`, `due_date_millis`, `notes`, `whatsapp_opt_in`, `preferred_receipt_language`, `loyalty_points`, `last_purchase_at`.
10. `transactions`: Financial ledger (`SALE`, `SALE_RETURN`, `KHATA_CREDIT`, `KHATA_PAYMENT`, `PURCHASE`, `PURCHASE_RETURN`, `SUPPLIER_PAYMENT`, `EXPENSE`) with `(shop_id, idempotency_key)` deduplication.
11. `audit_events`: Append-only operational and security audit trail.
12. `subscription_records`: Per-store plan (`FREE_TRIAL_30` / `ANNUAL_299`), billing cycle, `amount_paise`, `trial_started_at`, `trial_ends_at`, `last_reminder_day`, `activated_at`, `auto_renew` (`false`), `read_only_since`, and `status` (`TRIALING`, `ACTIVE`, `EXPIRED_READ_ONLY`, ...).
13. `sync_queue`: Offline mutation outbox with `idempotency_key`, `local_version`, `remote_version`, `conflict_json`, and status.

### Part 2 Operations Tables (14)
14. `product_variants`
15. `stock_batches`
16. `stock_movements`
17. `stock_transfers`
18. `held_bills`
19. `sale_bills`
20. `sale_bill_items`
21. `khata_ledger_entries`
22. `suppliers`
23. `purchase_orders`
24. `purchase_order_items`
25. `purchase_invoices`
26. `purchase_invoice_items`
27. `supplier_payments`

### Part 3 Growth, Communications & Cash Drawer Tables (5)
28. `whatsapp_templates`
29. `whatsapp_message_logs`
30. `customer_reward_offers`
31. `cash_drawer_sessions`
32. `cash_ledger_entries`

### Part 4 Networks, Governance & Payments Tables (8)
33. `shared_barcode_catalog`: Public-only shared catalog (`barcode`, `product_name`, `brand`, `category`, `pack_size`, `variant_label`, `unit`, `image_uri`, `mrp_paise`, `regional_names_json`, `normalized_dedup_key`, `status`, `catalog_version`, `duplicate_of_id`, `cached_offline`).
34. `network_merchant_profiles`: Server-synced Kirana/Distributor/Wholesaler nodes (`shop_id`, `shop_code`, `business_name`, `node_type`, `city`, `state`, `distance_km`, `opt_in_stock_summary`, `delivery_available`, `reputation_score_bps`, `verified_tx_count`).
35. `network_stock_exchanges`: Shop-to-shop stock exchanges enforcing dual approval (`requester_approved`, `provider_approved`, `status`, `delivery_mode`, `delivery_eta_notes`, `delivery_status`, `reference_number`).
36. `network_messages`: Inter-merchant coordination thread scoped by sender/recipient store and optional `exchange_id`.
37. `group_purchase_pools`: Joint bulk buying pools (`pool_code`, `lead_shop_id`, `distributor_name`, `product_name`, `target_qty_milli`, `pledged_qty_milli`, `pool_unit_price_paise`, `status`).
38. `group_purchase_pledges`: Individual participating shop commitments linked to `group_purchase_pools`.
39. `approval_requests`: Multi-store governance workflow approvals (`action_type`, `requested_by_user_id`, `reviewed_by_user_id`, `status`: `PENDING`/`APPROVED`/`REJECTED`).
40. `subscription_payments`: Verified payment & refund ledger (`order_id`, `payment_id`, `provider_name`, `payment_method`, `amount_paise`, `currency`, `status`, `receipt_number`, `webhook_signature_verified`, `webhook_event_id`, `reconciled`, `refund_id`, `refund_amount_paise`).
