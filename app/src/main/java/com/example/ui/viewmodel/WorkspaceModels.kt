package com.example.ui.viewmodel

import com.example.data.ai.AiAssistantReply
import com.example.data.local.ApprovalRequestEntity
import com.example.data.local.AuditEventEntity
import com.example.data.local.CashDrawerSessionEntity
import com.example.data.local.CashLedgerEntryEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.CustomerRewardOfferEntity
import com.example.data.local.GroupPurchasePledgeEntity
import com.example.data.local.GroupPurchasePoolEntity
import com.example.data.local.HeldBillEntity
import com.example.data.local.KhataLedgerEntryEntity
import com.example.data.local.NetworkMerchantProfileEntity
import com.example.data.local.NetworkMessageEntity
import com.example.data.local.NetworkStockExchangeEntity
import com.example.data.local.ProductEntity
import com.example.data.local.ProductVariantEntity
import com.example.data.local.PurchaseInvoiceEntity
import com.example.data.local.PurchaseInvoiceItemEntity
import com.example.data.local.PurchaseOrderEntity
import com.example.data.local.PurchaseOrderItemEntity
import com.example.data.local.SaleBillEntity
import com.example.data.local.SaleBillItemEntity
import com.example.data.local.SessionEntity
import com.example.data.local.SharedBarcodeCatalogEntity
import com.example.data.local.ShopEntity
import com.example.data.local.ShopMembershipView
import com.example.data.local.StockBatchEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockTransferEntity
import com.example.data.local.SubscriptionPaymentEntity
import com.example.data.local.SubscriptionRecordEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.UserEntity
import com.example.data.local.WhatsAppMessageLogEntity
import com.example.data.local.WhatsAppTemplateEntity
import com.example.data.repository.ConsolidatedOwnerDashboard
import com.example.data.repository.SubscriptionEvaluation
import com.example.ui.components.NoticeTone

sealed interface AuthUiState {
  data object Loading : AuthUiState
  data class Unauthenticated(
    val twoFactorChallengeEmail: String? = null,
    val twoFactorHintCode: String? = null,
    val resetCodePreview: String? = null,
  ) : AuthUiState

  data class Authenticated(
    val user: UserEntity,
    val session: SessionEntity,
  ) : AuthUiState
}

data class BannerNotice(
  val message: String,
  val tone: NoticeTone = NoticeTone.INFO,
)

sealed interface AiScreenState {
  data object Idle : AiScreenState
  data object Loading : AiScreenState
  data class Success(val reply: AiAssistantReply) : AiScreenState
  data class Error(val message: String) : AiScreenState
}

data class TenantWorkspaceData(
  val activeShop: ShopEntity? = null,
  val activeMembership: ShopMembershipView? = null,
  val memberships: List<ShopMembershipView> = emptyList(),
  val sessions: List<SessionEntity> = emptyList(),
  val products: List<ProductEntity> = emptyList(),
  val variants: List<ProductVariantEntity> = emptyList(),
  val batches: List<StockBatchEntity> = emptyList(),
  val movements: List<StockMovementEntity> = emptyList(),
  val transfers: List<StockTransferEntity> = emptyList(),
  val customers: List<CustomerEntity> = emptyList(),
  val heldBills: List<HeldBillEntity> = emptyList(),
  val saleBills: List<SaleBillEntity> = emptyList(),
  val saleBillItems: List<SaleBillItemEntity> = emptyList(),
  val khataEntries: List<KhataLedgerEntryEntity> = emptyList(),
  val suppliers: List<SupplierEntity> = emptyList(),
  val purchaseOrders: List<PurchaseOrderEntity> = emptyList(),
  val purchaseOrderItems: List<PurchaseOrderItemEntity> = emptyList(),
  val purchaseInvoices: List<PurchaseInvoiceEntity> = emptyList(),
  val purchaseInvoiceItems: List<PurchaseInvoiceItemEntity> = emptyList(),
  val supplierPayments: List<SupplierPaymentEntity> = emptyList(),
  val transactions: List<TransactionEntity> = emptyList(),
  val auditEvents: List<AuditEventEntity> = emptyList(),
  val syncQueue: List<SyncQueueEntity> = emptyList(),
  val staff: List<ShopMembershipView> = emptyList(),
  val subscription: SubscriptionRecordEntity? = null,
  val whatsappTemplates: List<WhatsAppTemplateEntity> = emptyList(),
  val whatsappLogs: List<WhatsAppMessageLogEntity> = emptyList(),
  val customerRewards: List<CustomerRewardOfferEntity> = emptyList(),
  val cashDrawerSessions: List<CashDrawerSessionEntity> = emptyList(),
  val cashLedgerEntries: List<CashLedgerEntryEntity> = emptyList(),
  val sharedCatalog: List<SharedBarcodeCatalogEntity> = emptyList(),
  val networkMerchants: List<NetworkMerchantProfileEntity> = emptyList(),
  val stockExchanges: List<NetworkStockExchangeEntity> = emptyList(),
  val networkMessages: List<NetworkMessageEntity> = emptyList(),
  val groupPools: List<GroupPurchasePoolEntity> = emptyList(),
  val groupPledges: List<GroupPurchasePledgeEntity> = emptyList(),
  val approvals: List<ApprovalRequestEntity> = emptyList(),
  val subscriptionPayments: List<SubscriptionPaymentEntity> = emptyList(),
  val subscriptionEvaluation: SubscriptionEvaluation? = null,
  val consolidatedDashboard: ConsolidatedOwnerDashboard? = null,
)
