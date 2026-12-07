# OSKHETRI — Kirana Business Operating System (Part 4/5)

India-first offline-first Kirana Business Operating System built with Kotlin, Jetpack Compose, Material 3, Room SQLite (`v5`), DataStore Preferences, CameraX, ML Kit Barcode Scanning, ZXing, and Coil.

## Part 1–4 Capabilities
- **Strict 6-Color Design System & 11-Language Typography**: Graphite (`#202522`), Warm White (`#F7F7F4`), Emerald (`#287A57`), Charcoal (`#252A27`), Neutral Grey (`#777F79`), Border (`#E5E8E4`) paired with bundled **Inter** and **Noto Sans** Unicode `.ttf` fonts for English, Hindi, Odia, Bengali, Marathi, Gujarati, Punjabi, Tamil, Telugu, Kannada, and Malayalam.
- **Smart POS, Digital Khata & Inventory**: CameraX + ML Kit barcode scanning, loose-weight & ₹-value billing, variants, GST CGST+SGST split, FEFO batches, inter-store transfers, UPI QR codes, localized thermal ESC/POS & A4 PDF receipts, Khata settlements/reconciliation, and WhatsApp Business deep links (`WhatsAppBusinessPlatformAdapter`).
- **Customer Growth, Suppliers, Cash Drawer & Verified Analytics/AI**: 6-tier customer segmentation, loyalty & offers, supplier price comparison & PO delivery tracking, daily cash drawer reconciliation, and verified rule-based Kirana AI querying live SQLite data.
- **Universal Shared Barcode Intelligence Network**: Public-only shared verified product catalog with barcode/variant validation, duplicate detection, moderation & versioning, offline caching, regional product names, and cross-script transliterated search — keeping each store's costs, selling prices, margins, stock, and customer records private.
- **Kirana-to-Kirana Network**: Adapter-backed discovery and opt-in stock lookup (`KiranaNetworkBackendAdapter`, zero fabricated merchants/stock), SSRF-safe HTTPS validator, strict dual-shop approved stock exchange, merchant messaging, group purchasing pools, distributor discovery, reputation tracking, and aggregated demand.
- **Multi-Store & Staff Governance**: Consolidated owner dashboard, individual store reports, staff-wise sales, role permissions, approval workflows (`PENDING`/`APPROVED`/`REJECTED`), and staff language preferences.
- **Trial, Read-Only Mode & Verified ₹299 Payments**: 30-day full trial with Day 23/27/29/30 reminders, single ₹299/year (365-day, zero auto-pay) plan, read-only expiry protection with full JSON data export, and HMAC-SHA256 webhook + server confirmation payment verification (`AuthorizedPaymentGatewayAdapter`).

## Documentation
- [Architecture Overview](docs/ARCHITECTURE.md)
- [Database Schema & Migrations](docs/DATABASE.md)
- [Dependency License Register](docs/DEPENDENCY_LICENSES.md)

## Running Tests
```bash
gradle :app:testDebugUnitTest --tests "com.example.Part4OperationsTest" --tests "com.example.Part3OperationsTest" --tests "com.example.KiranaOperationsTest" --tests "com.example.RepositoryIntegrationTest" --tests "com.example.SecurityAndAuthUnitTest" --tests "com.example.ExampleUnitTest"
```
