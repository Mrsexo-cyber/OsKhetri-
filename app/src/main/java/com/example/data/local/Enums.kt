package com.example.data.local

enum class RoleCode(val displayName: String) {
  OWNER("Owner"),
  MANAGER("Manager"),
  CASHIER("Cashier"),
}

enum class PermissionKey(val key: String, val description: String) {
  SHOP_MANAGE("shop:manage", "Create, edit, and configure store details"),
  STAFF_MANAGE("staff:manage", "Invite staff, assign roles, and revoke access"),
  BILLING_CREATE("billing:create", "Create GST/non-GST bills and POS receipts"),
  KHATA_WRITE("khata:write", "Record customer credit and payment entries"),
  INVENTORY_WRITE("inventory:write", "Update stock levels and product catalog"),
  PURCHASES_WRITE("purchases:write", "Create supplier purchase entries"),
  EXPENSES_WRITE("expenses:write", "Record cash drawer & expense entries"),
  ANALYTICS_READ("analytics:read", "View store profit, sales, and margin metrics"),
  AUDIT_READ("audit:read", "Inspect security and operational audit logs"),
  SUBSCRIPTION_MANAGE("subscription:manage", "Manage billing plan and renewals"),
  BACKUP_EXPORT("backup:export", "Export local database snapshots and sync queue"),
}

enum class SyncStatus {
  LOCAL_ONLY,
  PENDING,
  SYNCING,
  SYNCED,
  CONFLICT,
  FAILED,
}

enum class TransactionType(val label: String) {
  SALE("Sale Bill"),
  SALE_RETURN("Sale Return"),
  KHATA_CREDIT("Khata Credit"),
  KHATA_PAYMENT("Khata Payment"),
  PURCHASE("Purchase"),
  PURCHASE_RETURN("Purchase Return"),
  SUPPLIER_PAYMENT("Supplier Payment"),
  EXPENSE("Cash & Expense"),
}

enum class StockMovementType(val label: String, val isInbound: Boolean) {
  OPENING("Opening Stock", true),
  SALE_OUT("POS Sale", false),
  SALE_RETURN_IN("Customer Return", true),
  PURCHASE_IN("Purchase Receive", true),
  PURCHASE_RETURN_OUT("Purchase Return", false),
  ADJUSTMENT_IN("Stock Audit (+)", true),
  ADJUSTMENT_OUT("Stock Audit (-)", false),
  DAMAGED_OUT("Damaged Write-Off", false),
  EXPIRED_OUT("Expired Write-Off", false),
  TRANSFER_IN("Store Transfer In", true),
  TRANSFER_OUT("Store Transfer Out", false),
}

enum class KhataEntryType(val label: String, val increasesDue: Boolean) {
  OPENING_BALANCE("Opening Balance", true),
  CREDIT("Udhaar Credit", true),
  PAYMENT("Payment Received", false),
  RETURN_ADJUSTMENT("Bill Return Credit", false),
}

enum class BillStatus(val label: String) {
  COMPLETED("Completed"),
  PARTIALLY_RETURNED("Partially Returned"),
  RETURNED("Returned"),
}

enum class PurchaseOrderStatus(val label: String) {
  DRAFT("Draft"),
  ORDERED("Ordered"),
  PARTIALLY_RECEIVED("Partial"),
  RECEIVED("Received"),
  CANCELLED("Cancelled"),
}

enum class ConflictResolutionStrategy {
  KEEP_LOCAL,
  ACCEPT_REMOTE,
  RETRY_SYNC,
}

enum class SubscriptionPlan(val label: String, val monthlyInr: Long) {
  TRIAL_30D("30-Day Full-Feature Trial", 0L),
  ANNUAL_299("OSKHETRI Annual (₹299/year)", 299L),
  STARTER("Starter", 0L),
  KIRANA_PRO("Kirana Pro", 299L),
  ENTERPRISE("Multi-Store Enterprise", 299L),
}

enum class SubscriptionStatus {
  TRIALING,
  ACTIVE,
  EXPIRED_READ_ONLY,
  PAST_DUE,
  CANCELLED,
}

enum class WhatsAppMessageCategory(val label: String, val isCustomerTarget: Boolean = true) {
  DIGITAL_BILL("Digital Bill", true),
  PDF_INVOICE("PDF Invoice", true),
  KHATA_STATEMENT("Khata Statement", true),
  PAYMENT_REMINDER("Payment Reminder", true),
  PAYMENT_ACKNOWLEDGEMENT("Payment Acknowledgement", true),
  OUTSTANDING_BALANCE("Outstanding Balance", true),
  REORDER_REQUEST("Customer Reorder Request", true),
  REPEAT_PURCHASE("Repeat-Purchase Reminder", true),
  INACTIVE_FOLLOWUP("Inactive Customer Follow-up", true),
  PROMOTION("Promotional Draft", true),
  FESTIVAL_GREETING("Festival Greeting", true),
  PRODUCT_ANNOUNCEMENT("Product Announcement", true),
  SUPPLIER_PO("Supplier Purchase Order", false),
  SUPPLIER_PAYMENT("Supplier Payment Confirmation", false),
  QUICK_REPLY("Quick Reply", true),
}

enum class WhatsAppDispatchChannel(val label: String) {
  WHATSAPP_DEEP_LINK("WhatsApp Deep Link (wa.me)"),
  ANDROID_SHARE_SHEET("Android Share Sheet"),
  WHATSAPP_BUSINESS_API("WhatsApp Business API Adapter"),
}

enum class WhatsAppDeliveryStatus(val label: String) {
  DRAFTED("Draft — Awaiting Merchant Approval"),
  HANDED_OFF_UNVERIFIED("Sent to App — Delivery Unverified"),
  BLOCKED_OPT_OUT("Blocked — Recipient Opted Out"),
  PROVIDER_CONFIRMED("Delivered (Provider Verified)"),
}

enum class CustomerSegment(val label: String) {
  VIP("VIP Repeat"),
  REGULAR("Regular"),
  REPEAT("Repeat Buyer"),
  AT_RISK("At Risk"),
  INACTIVE("Inactive (30d+)"),
  NEW("New Account"),
}

enum class CashMovementKind(val label: String, val isInflow: Boolean) {
  CASH_RECEIVED("Cash Received", true),
  CASH_PAID("Cash Paid", false),
  EXPENSE("Store Expense", false),
  OWNER_WITHDRAWAL("Owner Withdrawal", false),
}

enum class SupplierDeliveryStatus(val label: String) {
  PENDING_DISPATCH("Pending Dispatch"),
  IN_TRANSIT("In Transit"),
  DELIVERED("Delivered"),
  PARTIAL("Partially Delivered"),
  DELAYED("Delayed"),
}

enum class SharedCatalogStatus(val label: String) {
  PENDING_MODERATION("Pending Moderation"),
  VERIFIED("Verified"),
  REJECTED("Rejected"),
  MERGED_DUPLICATE("Duplicate Merged"),
}

enum class NetworkNodeType(val label: String) {
  KIRANA("Kirana Store"),
  WHOLESALER("Wholesaler"),
  DISTRIBUTOR("Distributor"),
}

enum class StockExchangeStatus(val label: String) {
  REQUESTED("Requested — Awaiting Partner Approval"),
  PROVIDER_APPROVED("Partner Approved — Awaiting Requester Confirmation"),
  REQUESTER_APPROVED("Requester Confirmed — Awaiting Partner Approval"),
  BOTH_APPROVED_COMPLETED("Both Approved & Settled"),
  REJECTED("Rejected"),
  CANCELLED("Cancelled"),
}

enum class GroupPoolStatus(val label: String) {
  OPEN("Open for Pledges"),
  LOCKED_ORDERED("Locked & Ordered"),
  DELIVERED("Delivered"),
  CANCELLED("Cancelled"),
}

enum class ApprovalActionType(val label: String) {
  STOCK_TRANSFER("Inter-Store Stock Transfer"),
  LARGE_DISCOUNT("High POS Discount"),
  EXPENSE_PAYOUT("Store Expense / Cash Payout"),
  CREDIT_LIMIT_OVERRIDE("Khata Credit Limit Override"),
  REFUND_APPROVAL("Bill Return / Refund"),
}

enum class ApprovalStatus(val label: String) {
  PENDING("Pending Approval"),
  APPROVED("Approved"),
  REJECTED("Rejected"),
}

enum class SubscriptionPaymentStatus(val label: String) {
  CREATED("Order Created"),
  PENDING_WEBHOOK("Awaiting Verified Webhook"),
  VERIFIED_CAPTURED("Verified & Captured"),
  FAILED("Failed"),
  REFUNDED("Refunded"),
  CLIENT_UNVERIFIED_REJECTED("Rejected (Unverified Client Claim)"),
}

