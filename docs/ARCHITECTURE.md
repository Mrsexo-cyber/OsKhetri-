# OSKHETRI Architecture Documentation (Part 4/5)

## 1. Architectural Overview
OSKHETRI extends its offline-first MVVM + Repository architecture across Part 4 ("Shared Barcode Network, Kirana Network, Multi-Store, Languages and Subscription") while preserving every Part 1–3 workflow.

```
MainActivity (Edge-to-Edge DI Boundary)
  └── OskhetriApp (Responsive BoxWithConstraints + Auth Gate + 18-Route NavHost + CompositionLocal i18n)
        ├── AuthScreen (Signup, Login, 2FA Challenge, Forgot/Reset Password)
        └── WorkspaceShell (Desktop Sidebar | Tablet Rail | Mobile BottomNav + More Drawer + 11-Language Switcher + Read-Only Expiry Banner)
              ├── OskhetriViewModel (StateFlow + reactive tenant-scoped streams + Read-Only expiry guard)
              ├── AuthRepository (PBKDF2-HMAC-SHA256, SHA-256 Sessions, TOTP 2FA, 30-Day Trial Seed)
              ├── PosRepository & KhataRepository (POS, FEFO Stock, Holds, Returns, UPI QR, Customer Receipt Language, Khata)
              ├── InventoryPurchaseRepository, WhatsAppCommandRepository, CustomerGrowthRepository, CashExpenseRepository
              ├── SharedBarcodeNetworkRepository (Public-Only Shared Catalog, Validation, Dedup, Moderation, Regional Names, Versioning)
              ├── KiranaNetworkRepository & KiranaNetworkBackendAdapter (SSRF-Safe HTTPS Validation, No Fake Stores, Dual-Approved Stock Exchange, Group Pools)
              ├── MultiStoreGovernanceRepository (Consolidated Dashboard, Staff Sales, Approval Workflows, Staff Language Preferences)
              ├── SubscriptionPaymentRepository & AuthorizedPaymentGatewayAdapter (30-Day Trial, Day 23/27/29/30 Reminders, ₹299 No-Auto-Pay, HMAC-SHA256 Webhook + Server Confirmation, Refunds, Tax Receipts)
              ├── AnalyticsAndGrowthEngine & VerifiedRuleBasedAiRepository
              ├── KiranaRepository (RBAC, Sync Queue, Conflict Resolution, JSON Backup v5/Restore)
              └── OskhetriDatabase (Room SQLite v5 + MIGRATION_4_5 + DataStore Preferences)
```

## 2. Part 4 Core Modules & Security Safeguards
- **Universal Shared Barcode Intelligence Network (`SharedBarcodeNetworkRepository`)**: Maintains a public-only catalog (`barcode`, `productName`, `brand`, `category`, `packSize`, `variantLabel`, `imageUri`, `mrpPaise`, `regionalNamesJson`, `catalogVersion`) cached offline in Room. Validates pack sizes/variants, detects duplicate barcodes and normalized variant keys, enforces moderation before adoption, and keeps each shop's purchase cost, selling price, margin, stock, and customer records private.
- **Kirana-to-Kirana Network (`KiranaNetworkRepository`, `KiranaNetworkBackendAdapter`)**: Separates discovery and live opt-in stock lookups behind `KiranaNetworkBackendAdapter` (`UnconfiguredKiranaNetworkAdapter` by default — zero fabricated nearby stores or stock). `NetworkUrlSecurityValidator` enforces HTTPS and blocks loopback/RFC1918/link-local SSRF targets. Stock exchanges strictly require explicit approval from both participating stores (`BOTH_APPROVED_COMPLETED`), block non-participant tampering, coordinate local delivery only after dual approval, and include merchant messaging, group purchasing pools, and aggregated demand.
- **Multi-Store & Staff Governance (`MultiStoreGovernanceRepository`)**: Aggregates consolidated metrics across owner-linked stores while preserving per-shop tenant isolation, computes staff-wise sales and receipt/UI languages, manages role permissions, and runs `PENDING`/`APPROVED`/`REJECTED` operational approvals (`CASHIER` blocked from self-approving).
- **11-Language Engine & Typography (`OskhetriI18n`, `KiranaTransliterator`, `ThermalAndPdfExporter`)**: Supports English, Hindi, Odia, Bengali, Marathi, Gujarati, Punjabi, Tamil, Telugu, Kannada, and Malayalam using bundled Inter + Noto Sans Unicode `.ttf` fonts, localized UI copy, staff language settings, customer receipt/thermal/PDF translation, and offline cross-script commodity search.
- **Subscription & Verified Payments (`SubscriptionPaymentRepository`, `PaymentGatewayAdapter`)**: Grants a 30-day full trial (`autoRenew = false`) with Day 23, 27, 29, and 30 reminders. Expiry switches the store to `EXPIRED_READ_ONLY` (blocking operational writes while keeping full JSON export and account reactivation open). Activation requires ₹299/year (`29,900` paise, 365 days, zero auto-pay), cryptographic HMAC-SHA256 webhook signature verification (`SignedWebhookVerifier`), authoritative server-side order confirmation, replay event deduplication, and explicitly rejects unverified client/screenshot activation claims.
