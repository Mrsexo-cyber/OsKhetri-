package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.i18n.AppLanguage
import com.example.core.money.DiscountType
import com.example.core.money.KiranaMoney
import com.example.core.money.TaxMode
import com.example.core.network.BackendSyncResult
import com.example.core.network.NetworkStockQuote
import com.example.core.security.IdGenerator
import com.example.data.ai.AiRepository
import com.example.data.ai.VerifiedShopAiContext
import com.example.data.local.ApprovalActionType
import com.example.data.local.CashDrawerSessionEntity
import com.example.data.local.CashLedgerEntryEntity
import com.example.data.local.CashMovementKind
import com.example.data.local.ConflictResolutionStrategy
import com.example.data.local.CustomerRewardOfferEntity
import com.example.data.local.GroupPurchasePledgeEntity
import com.example.data.local.GroupPurchasePoolEntity
import com.example.data.local.HeldBillEntity
import com.example.data.local.KhataEntryType
import com.example.data.local.NetworkMerchantProfileEntity
import com.example.data.local.NetworkMessageEntity
import com.example.data.local.NetworkStockExchangeEntity
import com.example.data.local.PermissionKey
import com.example.data.local.PurchaseOrderEntity
import com.example.data.local.RoleCode
import com.example.data.local.SaleBillEntity
import com.example.data.local.SaleBillItemEntity
import com.example.data.local.SharedBarcodeCatalogEntity
import com.example.data.local.ShopEntity
import com.example.data.local.StockMovementType
import com.example.data.local.SubscriptionPaymentEntity
import com.example.data.local.SubscriptionPlan
import com.example.data.local.SupplierDeliveryStatus
import com.example.data.local.TransactionType
import com.example.data.local.WhatsAppDispatchChannel
import com.example.data.local.WhatsAppMessageCategory
import com.example.data.local.WhatsAppMessageLogEntity
import com.example.data.local.WhatsAppTemplateEntity
import com.example.data.offline.ConnectivityObserver
import com.example.data.preferences.AppPreferencesState
import com.example.data.preferences.SessionPreferences
import com.example.data.repository.AggregatedDemandItem
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.CashExpenseRepository
import com.example.data.repository.CompletedBillResult
import com.example.data.repository.CustomerGrowthRepository
import com.example.data.repository.DailyCashSummary
import com.example.data.repository.InventoryInsightsSummary
import com.example.data.repository.InventoryPurchaseRepository
import com.example.data.repository.KhataReconciliationReport
import com.example.data.repository.KhataRepository
import com.example.data.repository.KiranaNetworkRepository
import com.example.data.repository.KiranaRepository
import com.example.data.repository.MultiStoreGovernanceRepository
import com.example.data.repository.PosCartLineInput
import com.example.data.repository.PosCheckoutRequest
import com.example.data.repository.PosRepository
import com.example.data.repository.PurchaseLineInput
import com.example.data.repository.SharedBarcodeNetworkRepository
import com.example.data.repository.SharedCatalogContributionInput
import com.example.data.repository.StaffSalesRow
import com.example.data.repository.SubscriptionPaymentRepository
import com.example.data.repository.SubscriptionReadOnlyException
import com.example.data.repository.TwoFactorSetupChallenge
import com.example.data.repository.WhatsAppCommandRepository
import com.example.ui.components.NoticeTone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class OskhetriViewModel(
  private val authRepository: AuthRepository,
  private val kiranaRepository: KiranaRepository,
  private val posRepository: PosRepository,
  private val khataRepository: KhataRepository,
  private val inventoryPurchaseRepository: InventoryPurchaseRepository,
  private val whatsappCommandRepository: WhatsAppCommandRepository,
  private val customerGrowthRepository: CustomerGrowthRepository,
  private val cashExpenseRepository: CashExpenseRepository,
  private val sharedBarcodeNetworkRepository: SharedBarcodeNetworkRepository,
  private val kiranaNetworkRepository: KiranaNetworkRepository,
  private val multiStoreGovernanceRepository: MultiStoreGovernanceRepository,
  private val subscriptionPaymentRepository: SubscriptionPaymentRepository,
  private val aiRepository: AiRepository,
  private val sessionPreferences: SessionPreferences,
  connectivityObserver: ConnectivityObserver,
) : ViewModel() {

  private val _authState = MutableStateFlow<AuthUiState>(AuthUiState.Loading)
  val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _notice = MutableStateFlow<BannerNotice?>(null)
  val notice: StateFlow<BannerNotice?> = _notice.asStateFlow()

  private val _twoFactorChallenge = MutableStateFlow<TwoFactorSetupChallenge?>(null)
  val twoFactorChallenge: StateFlow<TwoFactorSetupChallenge?> = _twoFactorChallenge.asStateFlow()

  private val _aiState = MutableStateFlow<AiScreenState>(AiScreenState.Idle)
  val aiState: StateFlow<AiScreenState> = _aiState.asStateFlow()

  private val _latestCompletedBill = MutableStateFlow<CompletedBillResult?>(null)
  val latestCompletedBill: StateFlow<CompletedBillResult?> = _latestCompletedBill.asStateFlow()

  private val _whatsappTargetCustomerId = MutableStateFlow<String?>(null)
  val whatsappTargetCustomerId: StateFlow<String?> = _whatsappTargetCustomerId.asStateFlow()

  private val _whatsappTargetSupplierId = MutableStateFlow<String?>(null)
  val whatsappTargetSupplierId: StateFlow<String?> = _whatsappTargetSupplierId.asStateFlow()

  private val _latestUpiPaymentUri = MutableStateFlow<String?>(null)
  val latestUpiPaymentUri: StateFlow<String?> = _latestUpiPaymentUri.asStateFlow()

  val preferences: StateFlow<AppPreferencesState> = sessionPreferences.preferencesFlow
    .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferencesState())

  val isEffectiveOnline: StateFlow<Boolean> = combine(
    connectivityObserver.isNetworkAvailable,
    preferences,
  ) { networkUp, prefs ->
    networkUp && !prefs.simulateOffline
  }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

  private val _activeSessionKey = MutableStateFlow<Pair<String, String?>?>(null)

  val workspaceData: StateFlow<TenantWorkspaceData> = _activeSessionKey
    .flatMapLatest { pair ->
      if (pair == null) {
        flowOf(TenantWorkspaceData())
      } else {
        val (userId, shopId) = pair
        val userFlows = combine(
          authRepository.observeUserMemberships(userId),
          authRepository.observeSessions(userId),
        ) { memberships, sessions -> memberships to sessions }

        if (shopId.isNullOrBlank()) {
          userFlows.flatMapLatest { (memberships, sessions) ->
            flowOf(TenantWorkspaceData(memberships = memberships, sessions = sessions))
          }
        } else {
          val catalogFlows = combine(
            kiranaRepository.observeProducts(shopId),
            inventoryPurchaseRepository.observeVariants(shopId),
            inventoryPurchaseRepository.observeBatches(shopId),
            inventoryPurchaseRepository.observeMovements(shopId),
            inventoryPurchaseRepository.observeTransfers(shopId),
          ) { prods, vars, batches, moves, xfers ->
            CatalogBundle(prods, vars, batches, moves, xfers)
          }

          val salesKhataFlows = combine(
            kiranaRepository.observeCustomers(shopId),
            posRepository.observeHeldBills(shopId),
            posRepository.observeSaleBills(shopId),
            posRepository.observeAllBillItems(shopId),
            khataRepository.observeKhataEntries(shopId),
          ) { custs, held, bills, items, khata ->
            SalesKhataBundle(custs, held, bills, items, khata)
          }

          val purchaseFlows = combine(
            inventoryPurchaseRepository.observeSuppliers(shopId),
            inventoryPurchaseRepository.observePurchaseOrders(shopId),
            inventoryPurchaseRepository.observeAllPurchaseOrderItems(shopId),
            inventoryPurchaseRepository.observePurchaseInvoices(shopId),
            inventoryPurchaseRepository.observeAllPurchaseInvoiceItems(shopId),
          ) { sups, pos, poItems, invs, invItems ->
            PurchaseBundle(sups, pos, poItems, invs, invItems)
          }

          val metaFlows = combine(
            kiranaRepository.observeAuditEvents(shopId),
            kiranaRepository.observeSyncQueue(shopId),
            kiranaRepository.observeStaff(shopId),
            kiranaRepository.observeSubscription(shopId),
          ) { audits, queue, staff, sub ->
            MetaBundle(audits, queue, staff, sub)
          }

          val opsFlows = combine(
            inventoryPurchaseRepository.observeSupplierPayments(shopId),
            kiranaRepository.observeTransactions(shopId),
            metaFlows,
          ) { spays, txs, meta ->
            OpsBundle(spays, txs, meta.auditEvents, meta.syncQueue, meta.staff, meta.subscription)
          }

          val growthFlows = combine(
            whatsappCommandRepository.observeTemplates(shopId),
            whatsappCommandRepository.observeMessageLogs(shopId),
            customerGrowthRepository.observeRewardsAndOffers(shopId),
            cashExpenseRepository.observeDrawerSessions(shopId),
            cashExpenseRepository.observeCashLedgerEntries(shopId),
          ) { tpls, logs, rewards, drawers, cashEntries ->
            GrowthCommsBundle(tpls, logs, rewards, drawers, cashEntries)
          }

          val part4NetworkFlows = combine(
            sharedBarcodeNetworkRepository.observeSharedCatalog(),
            kiranaNetworkRepository.observeNetworkMerchants(),
            kiranaNetworkRepository.observeExchangesForShop(shopId),
            kiranaNetworkRepository.observeMessagesForShop(shopId),
            kiranaNetworkRepository.observeGroupPools(),
          ) { sharedCat, netMerchants, exchanges, netMsgs, pools ->
            Part4NetworkBundle(sharedCat, netMerchants, exchanges, netMsgs, pools)
          }

          val part4GovFlows = combine(
            kiranaNetworkRepository.observeGroupPledges(),
            multiStoreGovernanceRepository.observeApprovals(shopId),
            subscriptionPaymentRepository.observePayments(shopId),
          ) { pledges, approvals, subPayments ->
            Part4GovBundle(pledges, approvals, subPayments)
          }

          val opsAndGrowthFlows = combine(opsFlows, growthFlows, part4NetworkFlows, part4GovFlows) { ops, growth, p4Net, p4Gov ->
            Part3And4Meta(ops, growth, p4Net, p4Gov)
          }

          combine(userFlows, catalogFlows, salesKhataFlows, purchaseFlows, opsAndGrowthFlows) {
            (memberships, sessions), catalog, salesKhata, purchases, meta ->
            val ops = meta.ops
            val growth = meta.growth
            val p4Net = meta.network
            val p4Gov = meta.gov
            val activeMembership = memberships.firstOrNull { it.shopId == shopId }
            val shop = kiranaRepository.getShop(shopId)
            val dashboard = multiStoreGovernanceRepository.buildConsolidatedDashboard(memberships)
            val subEval = SubscriptionPaymentRepository.evaluate(ops.subscription)
            TenantWorkspaceData(
              activeShop = shop,
              activeMembership = activeMembership,
              memberships = memberships,
              sessions = sessions,
              products = catalog.products,
              variants = catalog.variants,
              batches = catalog.batches,
              movements = catalog.movements,
              transfers = catalog.transfers,
              customers = salesKhata.customers,
              heldBills = salesKhata.heldBills,
              saleBills = salesKhata.saleBills,
              saleBillItems = salesKhata.saleBillItems,
              khataEntries = salesKhata.khataEntries,
              suppliers = purchases.suppliers,
              purchaseOrders = purchases.purchaseOrders,
              purchaseOrderItems = purchases.purchaseOrderItems,
              purchaseInvoices = purchases.purchaseInvoices,
              purchaseInvoiceItems = purchases.purchaseInvoiceItems,
              supplierPayments = ops.supplierPayments,
              transactions = ops.transactions,
              auditEvents = ops.auditEvents,
              syncQueue = ops.syncQueue,
              staff = ops.staff,
              subscription = ops.subscription,
              whatsappTemplates = growth.templates,
              whatsappLogs = growth.logs,
              customerRewards = growth.rewards,
              cashDrawerSessions = growth.drawerSessions,
              cashLedgerEntries = growth.cashEntries,
              sharedCatalog = p4Net.sharedCatalog,
              networkMerchants = p4Net.networkMerchants,
              stockExchanges = p4Net.stockExchanges,
              networkMessages = p4Net.networkMessages,
              groupPools = p4Net.groupPools,
              groupPledges = p4Gov.groupPledges,
              approvals = p4Gov.approvals,
              subscriptionPayments = p4Gov.subscriptionPayments,
              subscriptionEvaluation = subEval,
              consolidatedDashboard = dashboard,
            )
          }
        }
      }
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TenantWorkspaceData())

  init {
    restoreExistingSession()
    viewModelScope.launch {
      _activeSessionKey.collect { pair ->
        val shopId = pair?.second
        if (!shopId.isNullOrBlank()) {
          whatsappCommandRepository.ensureDefaultTemplates(shopId)
          subscriptionPaymentRepository.syncTrialExpiryAndReminders(shopId)
        }
      }
    }
  }

  private fun restoreExistingSession() {
    viewModelScope.launch {
      authRepository.ensureSeeded()
      val initialToken = sessionPreferences.preferencesFlow.firstOrNull()?.sessionToken
      val restored = authRepository.restoreSession(initialToken)
      if (restored != null) {
        val (user, session) = restored
        _authState.value = AuthUiState.Authenticated(user, session)
        _activeSessionKey.value = user.id to session.activeShopId
      } else {
        sessionPreferences.saveSessionToken(null)
        _authState.value = AuthUiState.Unauthenticated()
        _activeSessionKey.value = null
      }
    }
  }

  fun dismissNotice() { _notice.value = null }
  fun showNotice(message: String, tone: NoticeTone = NoticeTone.INFO) { _notice.value = BannerNotice(message, tone) }
  fun clearLatestCompletedBill() { _latestCompletedBill.value = null }

  private suspend fun ensureWritable(shopId: String): Boolean {
    return try {
      subscriptionPaymentRepository.assertWritableSubscription(shopId)
      true
    } catch (e: SubscriptionReadOnlyException) {
      showNotice(e.message ?: "Subscription expired — Read-only mode active.", NoticeTone.WARNING)
      false
    }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch {
      sessionPreferences.setLanguage(language)
      val current = _authState.value as? AuthUiState.Authenticated
      val shopId = current?.session?.activeShopId
      if (current != null && !shopId.isNullOrBlank()) {
        multiStoreGovernanceRepository.updateStaffLanguagePreference(current.user.id, shopId, current.user.id, language)
      }
    }
  }
  fun setDarkTheme(enabled: Boolean) { viewModelScope.launch { sessionPreferences.setDarkTheme(enabled) } }

  fun setSimulateOffline(enabled: Boolean) {
    viewModelScope.launch {
      sessionPreferences.setSimulateOffline(enabled)
      showNotice(
        if (enabled) "Airplane/Offline mode simulated. Billing & Khata remain fully operational offline."
        else "Online mode restored. Pending operations ready to sync.",
        NoticeTone.INFO,
      )
    }
  }

  // --- Auth & Store Workspace (Part 1 preserved) ---
  fun signup(fullName: String, email: String, phone: String, password: String, shopName: String, city: String, state: String) {
    viewModelScope.launch {
      _isBusy.value = true
      when (val result = authRepository.signup(fullName, email, phone, password, shopName, city, state)) {
        is AuthResult.Authenticated -> {
          sessionPreferences.saveSessionToken(result.rawSessionToken)
          _authState.value = AuthUiState.Authenticated(result.user, result.session)
          _activeSessionKey.value = result.user.id to result.session.activeShopId
          result.verificationNotice?.let { showNotice(it, NoticeTone.SUCCESS) }
        }
        is AuthResult.Error -> showNotice(result.message, NoticeTone.ERROR)
        is AuthResult.TwoFactorRequired -> Unit
      }
      _isBusy.value = false
    }
  }

  fun login(email: String, password: String, twoFactorCode: String? = null) {
    viewModelScope.launch {
      _isBusy.value = true
      when (val result = authRepository.login(email, password, twoFactorCode)) {
        is AuthResult.Authenticated -> {
          sessionPreferences.saveSessionToken(result.rawSessionToken)
          _authState.value = AuthUiState.Authenticated(result.user, result.session)
          _activeSessionKey.value = result.user.id to result.session.activeShopId
          showNotice("Signed in as ${result.user.fullName}.", NoticeTone.SUCCESS)
        }
        is AuthResult.TwoFactorRequired -> {
          _authState.value = AuthUiState.Unauthenticated(twoFactorChallengeEmail = result.email, twoFactorHintCode = result.hintCode)
          showNotice("Enter your 6-digit 2FA authenticator code to finish signing in.", NoticeTone.INFO)
        }
        is AuthResult.Error -> showNotice(result.message, NoticeTone.ERROR)
      }
      _isBusy.value = false
    }
  }

  fun logout() {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.logout(current.session)
      sessionPreferences.saveSessionToken(null)
      _twoFactorChallenge.value = null
      _activeSessionKey.value = null
      _authState.value = AuthUiState.Unauthenticated()
      showNotice("Signed out securely.", NoticeTone.INFO)
    }
  }

  fun requestPasswordReset(email: String) {
    viewModelScope.launch {
      _isBusy.value = true
      authRepository.requestPasswordReset(email)
        .onSuccess { code ->
          val unauth = (_authState.value as? AuthUiState.Unauthenticated) ?: AuthUiState.Unauthenticated()
          _authState.value = unauth.copy(resetCodePreview = code)
          showNotice("Password reset code generated: $code (valid 15 min).", NoticeTone.SUCCESS)
        }
        .onFailure { showNotice(it.message ?: "Could not request password reset.", NoticeTone.ERROR) }
      _isBusy.value = false
    }
  }

  fun resetPassword(token: String, newPassword: String) {
    viewModelScope.launch {
      _isBusy.value = true
      authRepository.resetPassword(token, newPassword)
        .onSuccess {
          _authState.value = AuthUiState.Unauthenticated()
          showNotice("Password updated and all prior sessions revoked.", NoticeTone.SUCCESS)
        }
        .onFailure { showNotice(it.message ?: "Password reset failed.", NoticeTone.ERROR) }
      _isBusy.value = false
    }
  }

  fun verifyEmail(code: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.verifyEmail(current.user.id, code)
        .onSuccess { _authState.value = current.copy(user = it); showNotice("Email verified.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Verification failed.", NoticeTone.ERROR) }
    }
  }

  fun resendVerificationCode() {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.resendEmailVerification(current.user.id)
        .onSuccess { code ->
          _authState.value = current.copy(user = current.user.copy(emailVerificationToken = code))
          showNotice("New verification code issued: $code", NoticeTone.INFO)
        }
        .onFailure { showNotice(it.message ?: "Failed to issue code.", NoticeTone.ERROR) }
    }
  }

  fun changePassword(currentPassword: String, newPassword: String, revokeOthers: Boolean) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.changePassword(current.user.id, currentPassword, newPassword, current.session.id, revokeOthers)
        .onSuccess { showNotice("Password changed successfully.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Password update failed.", NoticeTone.ERROR) }
    }
  }

  fun startTwoFactorSetup() { _twoFactorChallenge.value = authRepository.beginTwoFactorSetup() }

  fun confirmTwoFactorSetup(code: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val challenge = _twoFactorChallenge.value ?: return
    viewModelScope.launch {
      authRepository.confirmTwoFactorEnable(current.user.id, challenge, code)
        .onSuccess { _authState.value = current.copy(user = it); _twoFactorChallenge.value = null; showNotice("2FA enabled.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Invalid 2FA code.", NoticeTone.ERROR) }
    }
  }

  fun disableTwoFactor(password: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.disableTwoFactor(current.user.id, password)
        .onSuccess { _authState.value = current.copy(user = it); showNotice("2FA disabled.", NoticeTone.INFO) }
        .onFailure { showNotice(it.message ?: "Could not disable 2FA.", NoticeTone.ERROR) }
    }
  }

  fun revokeSession(sessionId: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.revokeSession(current.user.id, sessionId, current.session.id)
        .onSuccess { revokedSelf ->
          if (revokedSelf) {
            sessionPreferences.saveSessionToken(null)
            _activeSessionKey.value = null
            _authState.value = AuthUiState.Unauthenticated()
            showNotice("Active session revoked.", NoticeTone.INFO)
          } else showNotice("Session revoked.", NoticeTone.SUCCESS)
        }
        .onFailure { showNotice(it.message ?: "Failed to revoke session.", NoticeTone.ERROR) }
    }
  }

  fun revokeOtherSessions() {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.revokeOtherSessions(current.user.id, current.session.id)
        .onSuccess { showNotice("All other sessions revoked.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Failed to revoke sessions.", NoticeTone.ERROR) }
    }
  }

  fun switchShop(shopId: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.switchActiveShop(current.session.id, current.user.id, shopId)
        .onSuccess {
          _authState.value = current.copy(session = current.session.copy(activeShopId = shopId))
          _activeSessionKey.value = current.user.id to shopId
          showNotice("Switched store workspace.", NoticeTone.SUCCESS)
        }
        .onFailure { showNotice(it.message ?: "Store switch denied.", NoticeTone.ERROR) }
    }
  }

  fun createShop(name: String, city: String, state: String, gstin: String, upiId: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    viewModelScope.launch {
      authRepository.createAdditionalShop(current.user.id, current.session.id, name, city, state, gstin, upiId)
        .onSuccess { shop ->
          _authState.value = current.copy(session = current.session.copy(activeShopId = shop.id))
          _activeSessionKey.value = current.user.id to shop.id
          showNotice("Created store ${shop.name} (${shop.shopCode}).", NoticeTone.SUCCESS)
        }
        .onFailure { showNotice(it.message ?: "Failed to create store.", NoticeTone.ERROR) }
    }
  }

  fun inviteStaff(fullName: String, email: String, phone: String, tempPassword: String, roleCode: RoleCode) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaRepository.inviteStaffMember(current.user.id, shopId, fullName, email, phone, tempPassword, roleCode)
        .onSuccess { showNotice("Added $fullName as ${roleCode.displayName}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not add staff member.", NoticeTone.ERROR) }
    }
  }

  fun changeStaffRole(targetUserId: String, roleCode: RoleCode) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaRepository.updateStaffRole(current.user.id, shopId, targetUserId, roleCode)
        .onSuccess { showNotice("Staff role updated.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Role update denied.", NoticeTone.ERROR) }
    }
  }

  fun updateSubscription(plan: SubscriptionPlan) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      kiranaRepository.updateSubscriptionPlan(current.user.id, shopId, plan)
        .onSuccess { showNotice("Subscription updated to ${plan.label}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Subscription update denied.", NoticeTone.ERROR) }
    }
  }

  fun updateShopProfile(name: String, city: String, state: String, gstin: String, upiId: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      kiranaRepository.updateShopDetails(current.user.id, shopId, name, city, state, gstin, upiId)
        .onSuccess {
          _activeSessionKey.value = current.user.id to shopId
          showNotice("Store settings saved.", NoticeTone.SUCCESS)
        }
        .onFailure { showNotice(it.message ?: "Store update failed.", NoticeTone.ERROR) }
    }
  }

  // --- Part 2 POS & Billing ---
  fun completePosBill(
    idempotencyKey: String,
    lines: List<PosCartLineInput>,
    paymentMode: String,
    taxMode: TaxMode,
    billDiscountType: DiscountType,
    billDiscountValue: Long,
    customerId: String?,
    cashTenderedPaise: Long,
    khataPortionPaise: Long,
    notes: String,
    resumedHeldBillId: String?,
    onSuccess: (CompletedBillResult) -> Unit,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      posRepository.completeBill(
        PosCheckoutRequest(
          actorUserId = current.user.id,
          shopId = shopId,
          idempotencyKey = idempotencyKey,
          lines = lines,
          paymentMode = paymentMode,
          taxMode = taxMode,
          billDiscountType = billDiscountType,
          billDiscountValue = billDiscountValue,
          customerId = customerId,
          cashTenderedPaise = cashTenderedPaise,
          khataPortionPaise = khataPortionPaise,
          notes = notes,
          resumedHeldBillId = resumedHeldBillId,
        ),
      ).onSuccess { result ->
        _latestCompletedBill.value = result
        showNotice(
          if (result.duplicatePrevented) "Duplicate checkout prevented (${result.bill.billNumber})."
          else "Completed bill ${result.bill.billNumber} (${result.bill.paymentMode}).",
          NoticeTone.SUCCESS,
        )
        onSuccess(result)
      }.onFailure {
        showNotice(it.message ?: "Could not complete bill.", NoticeTone.ERROR)
      }
    }
  }

  fun holdPosBill(
    label: String,
    customerId: String?,
    customerName: String,
    taxMode: TaxMode,
    discountType: DiscountType,
    discountValue: Long,
    lines: List<PosCartLineInput>,
    onHeld: () -> Unit,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      posRepository.holdBill(current.user.id, shopId, label, customerId, customerName, taxMode, discountType, discountValue, lines)
        .onSuccess {
          showNotice("Held bill '${it.label}' locally.", NoticeTone.INFO)
          onHeld()
        }
        .onFailure { showNotice(it.message ?: "Could not hold bill.", NoticeTone.ERROR) }
    }
  }

  fun parseHeldCartLines(held: HeldBillEntity): List<PosCartLineInput> = posRepository.parseHeldCartLines(held)

  fun discardHeldBill(heldId: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      posRepository.discardHeldBill(current.user.id, shopId, heldId)
    }
  }

  fun returnSaleBillItems(
    billId: String,
    itemIdToReturnMilli: Map<String, Long>,
    refundMode: String,
    reason: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      posRepository.returnBillItems(current.user.id, shopId, billId, itemIdToReturnMilli, refundMode, reason, IdGenerator.newUuid())
        .onSuccess { showNotice("Processed return on ${it.billNumber}. Stock restored.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Return failed.", NoticeTone.ERROR) }
    }
  }

  // --- Part 2 Digital Khata & Customers ---
  fun saveCustomerAccount(
    name: String,
    phone: String,
    openingBalanceRupees: String,
    creditLimitRupees: String,
    dueDateMillis: Long?,
    whatsappOptIn: Boolean,
    notes: String,
    existingId: String? = null,
    preferredReceiptLanguage: String = AppLanguage.EN.code,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val openingPaise = KiranaMoney.parseRupeesToPaise(openingBalanceRupees) ?: 0L
    val limitPaise = KiranaMoney.parseRupeesToPaise(creditLimitRupees) ?: 500_000L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      khataRepository.upsertCustomerAccount(
        actorUserId = current.user.id,
        shopId = shopId,
        name = name,
        phone = phone,
        openingBalancePaise = openingPaise,
        creditLimitPaise = limitPaise,
        dueDateMillis = dueDateMillis,
        whatsappOptIn = whatsappOptIn,
        notes = notes,
        existingId = existingId,
        preferredReceiptLanguage = preferredReceiptLanguage,
      ).onSuccess { showNotice("Saved customer ${it.name}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not save customer.", NoticeTone.ERROR) }
    }
  }

  fun recordKhataEntry(
    customerId: String,
    entryType: KhataEntryType,
    amountPaise: Long,
    paymentMode: String,
    itemsSummary: String,
    dueDateMillis: Long? = null,
    notes: String = "",
    enforceCreditLimit: Boolean = false,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      khataRepository.recordKhataEntry(
        actorUserId = current.user.id,
        shopId = shopId,
        customerId = customerId,
        entryType = entryType,
        amountPaise = amountPaise,
        paymentMode = paymentMode,
        itemsSummary = itemsSummary,
        dueDateMillis = dueDateMillis,
        notes = notes,
        idempotencyKey = IdGenerator.newUuid(),
        enforceCreditLimit = enforceCreditLimit,
      ).onSuccess { showNotice("Recorded ${entryType.label} (${it.billNumber ?: "Ledger"}).", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Khata entry failed.", NoticeTone.ERROR) }
    }
  }

  suspend fun getBillItems(billId: String): List<SaleBillItemEntity> {
    val current = _authState.value as? AuthUiState.Authenticated ?: return emptyList()
    val shopId = current.session.activeShopId ?: return emptyList()
    return posRepository.getBillItems(shopId, billId)
  }

  suspend fun getCustomerLedger(customerId: String): List<com.example.data.local.KhataLedgerEntryEntity> {
    val current = _authState.value as? AuthUiState.Authenticated ?: return emptyList()
    val shopId = current.session.activeShopId ?: return emptyList()
    return khataRepository.getCustomerLedger(shopId, customerId)
  }

  suspend fun verifyCustomerReconciliation(customerId: String): Result<KhataReconciliationReport> {
    val current = _authState.value as? AuthUiState.Authenticated ?: return Result.failure(IllegalStateException("Not signed in"))
    val shopId = current.session.activeShopId ?: return Result.failure(IllegalStateException("No shop"))
    return runCatching { khataRepository.verifyCustomerReconciliation(shopId, customerId) }
  }

  // --- Part 2 Products & Inventory ---
  fun saveProductRich(
    sku: String,
    barcode: String,
    name: String,
    category: String,
    brand: String,
    packSize: String,
    unit: String,
    purchaseCostRupees: String,
    mrpRupees: String,
    sellingRupees: String,
    gstPercent: String,
    hsnCode: String,
    isTaxInclusive: Boolean,
    imageUri: String,
    isQuickShortcut: Boolean,
    stockQty: String,
    reorderLevel: String,
    batchNumber: String,
    expiryDateMillis: Long?,
    existingId: String? = null,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val costPaise = KiranaMoney.parseRupeesToPaise(purchaseCostRupees) ?: 0L
    val mrpPaise = KiranaMoney.parseRupeesToPaise(mrpRupees) ?: 0L
    val sellPaise = KiranaMoney.parseRupeesToPaise(sellingRupees) ?: 0L
    val gstBps = KiranaMoney.parsePercentToBps(gstPercent)
    val stockMilli = KiranaMoney.parseSignedQuantityToMilli(stockQty)?.coerceAtLeast(0L) ?: 0L
    val reorderMilli = KiranaMoney.parseSignedQuantityToMilli(reorderLevel)?.coerceAtLeast(0L) ?: 5_000L

    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      inventoryPurchaseRepository.saveProductRich(
        actorUserId = current.user.id,
        shopId = shopId,
        sku = sku,
        barcode = barcode,
        name = name,
        category = category,
        brand = brand,
        packSize = packSize,
        unit = unit,
        purchaseCostPaise = costPaise,
        mrpPaise = mrpPaise,
        sellingPricePaise = sellPaise,
        gstBps = gstBps,
        hsnCode = hsnCode,
        isTaxInclusive = isTaxInclusive,
        imageUri = imageUri,
        isQuickShortcut = isQuickShortcut,
        stockQtyMilli = stockMilli,
        reorderLevelMilli = reorderMilli,
        batchNumber = batchNumber,
        expiryDateMillis = expiryDateMillis,
        existingId = existingId,
      ).onSuccess { showNotice("Saved product ${it.name}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not save product.", NoticeTone.ERROR) }
    }
  }

  fun deleteProduct(productId: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaRepository.deleteProduct(current.user.id, shopId, productId)
        .onSuccess { showNotice("Product deleted.", NoticeTone.INFO) }
        .onFailure { showNotice(it.message ?: "Could not delete product.", NoticeTone.ERROR) }
    }
  }

  fun saveVariant(
    productId: String,
    variantName: String,
    packSize: String,
    skuSuffix: String,
    barcode: String,
    costRupees: String,
    mrpRupees: String,
    sellRupees: String,
    stockQty: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      inventoryPurchaseRepository.saveVariant(
        actorUserId = current.user.id,
        shopId = shopId,
        productId = productId,
        variantName = variantName,
        packSize = packSize,
        skuSuffix = skuSuffix,
        barcode = barcode,
        purchaseCostPaise = KiranaMoney.parseRupeesToPaise(costRupees) ?: 0L,
        mrpPaise = KiranaMoney.parseRupeesToPaise(mrpRupees) ?: 0L,
        sellingPricePaise = KiranaMoney.parseRupeesToPaise(sellRupees) ?: 0L,
        stockMilli = KiranaMoney.parseSignedQuantityToMilli(stockQty)?.coerceAtLeast(0L) ?: 0L,
      ).onSuccess { showNotice("Added variant ${it.variantName}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not save variant.", NoticeTone.ERROR) }
    }
  }

  fun adjustStock(
    productId: String,
    movementType: StockMovementType,
    qtyInput: String,
    reason: String,
    batchNumber: String = "",
    expiryDateMillis: Long? = null,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val qtyMilli = KiranaMoney.parseQuantityToMilli(qtyInput) ?: run {
      showNotice("Enter a valid positive quantity.", NoticeTone.ERROR)
      return
    }
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      inventoryPurchaseRepository.adjustStock(current.user.id, shopId, productId, movementType, qtyMilli, reason, batchNumber, expiryDateMillis)
        .onSuccess { showNotice("Updated stock for ${it.name}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Stock adjustment failed.", NoticeTone.ERROR) }
    }
  }

  fun transferStockBetweenStores(toShopId: String, productId: String, qtyInput: String, notes: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val fromShopId = current.session.activeShopId ?: return
    val qtyMilli = KiranaMoney.parseQuantityToMilli(qtyInput) ?: run {
      showNotice("Enter a valid positive transfer quantity.", NoticeTone.ERROR)
      return
    }
    viewModelScope.launch {
      if (!ensureWritable(fromShopId)) return@launch
      inventoryPurchaseRepository.transferStockBetweenStores(current.user.id, fromShopId, toShopId, productId, qtyMilli, notes)
        .onSuccess { showNotice("Transferred ${it.productName} (${it.referenceNumber}).", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Transfer failed.", NoticeTone.ERROR) }
    }
  }

  fun computeInventoryInsights(): InventoryInsightsSummary =
    inventoryPurchaseRepository.computeInventoryInsights(workspaceData.value.products, workspaceData.value.batches)

  // --- Part 2 Purchases & Suppliers ---
  fun saveSupplier(name: String, phone: String, gstin: String, city: String, termsDays: String, notes: String, existingId: String? = null) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      inventoryPurchaseRepository.upsertSupplier(current.user.id, shopId, name, phone, gstin, city, termsDays.toIntOrNull() ?: 15, notes, existingId)
        .onSuccess { showNotice("Saved supplier ${it.name}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not save supplier.", NoticeTone.ERROR) }
    }
  }

  fun createPurchaseOrder(supplierId: String, lines: List<PurchaseLineInput>, notes: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      inventoryPurchaseRepository.createPurchaseOrder(current.user.id, shopId, supplierId, lines, notes)
        .onSuccess { showNotice("Created Purchase Order ${it.poNumber}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not create PO.", NoticeTone.ERROR) }
    }
  }

  fun receivePurchaseOrder(po: PurchaseOrderEntity, invoiceNumber: String, paidPaise: Long, paymentMode: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      val poItems = inventoryPurchaseRepository.getPurchaseOrderItems(shopId, po.id)
      if (poItems.isEmpty()) {
        showNotice("No items found in ${po.poNumber}.", NoticeTone.ERROR)
        return@launch
      }
      val lines = poItems.map { item ->
        PurchaseLineInput(
          productId = item.productId,
          productName = item.productName,
          unit = item.unit,
          qtyMilli = item.orderedQtyMilli,
          unitCostPaise = item.unitCostPaise,
          gstBps = item.gstBps,
          batchNumber = "PO-${po.poNumber.takeLast(4)}",
        )
      }
      inventoryPurchaseRepository.recordPurchaseInvoiceOrReturn(
        actorUserId = current.user.id,
        shopId = shopId,
        supplierId = po.supplierId,
        invoiceNumber = invoiceNumber.ifBlank { "INV-${po.poNumber}" },
        lines = lines,
        paidPaise = paidPaise,
        paymentMode = paymentMode,
        isReturn = false,
        poId = po.id,
        notes = "Received against ${po.poNumber}",
      ).onSuccess { inv ->
        showNotice("Received ${po.poNumber} as ${inv.invoiceNumber}; stock & batches updated.", NoticeTone.SUCCESS)
      }.onFailure {
        showNotice(it.message ?: "Failed to receive ${po.poNumber}.", NoticeTone.ERROR)
      }
    }
  }

  fun receivePurchaseInvoiceOrReturn(
    supplierId: String,
    invoiceNumber: String,
    lines: List<PurchaseLineInput>,
    paidRupees: String,
    paymentMode: String,
    isReturn: Boolean,
    poId: String? = null,
    notes: String = "",
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val paidPaise = KiranaMoney.parseRupeesToPaise(paidRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      inventoryPurchaseRepository.recordPurchaseInvoiceOrReturn(
        actorUserId = current.user.id,
        shopId = shopId,
        supplierId = supplierId,
        invoiceNumber = invoiceNumber,
        lines = lines,
        paidPaise = paidPaise,
        paymentMode = paymentMode,
        isReturn = isReturn,
        poId = poId,
        notes = notes,
      ).onSuccess {
        showNotice(
          if (isReturn) "Recorded purchase return ${it.invoiceNumber}."
          else "Received purchase ${it.invoiceNumber}; stock & batches updated.",
          NoticeTone.SUCCESS,
        )
      }.onFailure { showNotice(it.message ?: "Purchase save failed.", NoticeTone.ERROR) }
    }
  }

  fun recordSupplierPayment(supplierId: String, amountRupees: String, paymentMode: String, invoiceId: String? = null, notes: String = "") {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val paise = KiranaMoney.parseRupeesToPaise(amountRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      inventoryPurchaseRepository.recordSupplierPayment(current.user.id, shopId, supplierId, paise, paymentMode, invoiceId, notes)
        .onSuccess { showNotice("Recorded payment ${it.referenceNumber} to ${it.supplierName}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Payment failed.", NoticeTone.ERROR) }
    }
  }

  // --- Cash Expenses, Sync Conflicts, Backup Recovery & AI ---
  fun recordTransaction(txType: TransactionType, paymentMode: String, amountRupees: String, customerId: String? = null, notes: String = "") {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val amountPaise = KiranaMoney.parseRupeesToPaise(amountRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaRepository.recordTransaction(current.user.id, shopId, txType, paymentMode, amountPaise, customerId, notes)
        .onSuccess { showNotice("Recorded ${txType.label} (${it.referenceNumber}).", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Transaction failed.", NoticeTone.ERROR) }
    }
  }

  fun processSyncQueue() {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      kiranaRepository.processSyncQueue(current.user.id, shopId, isEffectiveOnline.value)
        .onSuccess { showNotice(it.message, if (it.remainingPendingCount == 0) NoticeTone.SUCCESS else NoticeTone.WARNING) }
        .onFailure { showNotice(it.message ?: "Sync failed.", NoticeTone.ERROR) }
    }
  }

  fun simulateConflictOnLatestPending() {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val target = workspaceData.value.syncQueue.firstOrNull { it.status == "PENDING" } ?: workspaceData.value.syncQueue.firstOrNull() ?: run {
      showNotice("No sync item available to simulate conflict.", NoticeTone.WARNING)
      return
    }
    viewModelScope.launch {
      kiranaRepository.flagSyncConflict(current.user.id, shopId, target.id, "{\"remoteVersion\":${target.localVersion + 1},\"note\":\"Simulated remote update\"}")
        .onSuccess { showNotice("Flagged sync conflict on ${target.entityType}. Resolve below.", NoticeTone.WARNING) }
    }
  }

  fun resolveSyncConflict(syncItemId: String, strategy: ConflictResolutionStrategy) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      kiranaRepository.resolveSyncConflict(current.user.id, shopId, syncItemId, strategy)
        .onSuccess { showNotice("Conflict resolved (${strategy.name}).", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not resolve conflict.", NoticeTone.ERROR) }
    }
  }

  suspend fun exportTenantBackup(): Result<String> {
    val current = _authState.value as? AuthUiState.Authenticated ?: return Result.failure(IllegalStateException("Not authenticated."))
    val shopId = current.session.activeShopId ?: return Result.failure(IllegalStateException("No active store."))
    return kiranaRepository.buildTenantBackupJson(current.user.id, shopId)
  }

  fun restoreFromBackupJson(backupJson: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      kiranaRepository.restoreFromBackupJson(current.user.id, shopId, backupJson)
        .onSuccess { count -> showNotice("Recovered $count record(s) from backup JSON.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Recovery failed.", NoticeTone.ERROR) }
    }
  }

  // --- Part 3 WhatsApp Command Center, Customer Growth, Supplier Tracking, Cash & Analytics, AI ---
  fun selectWhatsAppTarget(customerId: String?, supplierId: String?) {
    _whatsappTargetCustomerId.value = customerId
    _whatsappTargetSupplierId.value = supplierId
  }

  fun saveWhatsAppTemplate(
    category: WhatsAppMessageCategory,
    title: String,
    bodyTemplate: String,
    isQuickReply: Boolean,
    existingId: String? = null,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      whatsappCommandRepository.saveTemplate(current.user.id, shopId, category, title, bodyTemplate, isQuickReply, existingId)
        .onSuccess { showNotice("Saved template '${it.title}'.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not save template.", NoticeTone.ERROR) }
    }
  }

  fun deleteWhatsAppTemplate(templateId: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      whatsappCommandRepository.deleteTemplate(current.user.id, shopId, templateId)
        .onSuccess { showNotice("Template removed.", NoticeTone.INFO) }
        .onFailure { showNotice(it.message ?: "Delete denied.", NoticeTone.ERROR) }
    }
  }

  suspend fun dispatchWhatsAppMessage(
    recipientType: String,
    recipientId: String?,
    recipientName: String,
    recipientPhone: String,
    consentVerified: Boolean,
    merchantApproved: Boolean,
    category: WhatsAppMessageCategory,
    messageBody: String,
    channel: WhatsAppDispatchChannel,
    attachmentLabel: String = "",
  ): Result<WhatsAppMessageLogEntity> {
    val current = _authState.value as? AuthUiState.Authenticated
      ?: return Result.failure(IllegalStateException("Sign in first."))
    val shopId = current.session.activeShopId
      ?: return Result.failure(IllegalStateException("Select an active store."))
    return whatsappCommandRepository.recordMerchantApprovedDispatch(
      actorUserId = current.user.id,
      shopId = shopId,
      recipientType = recipientType,
      recipientId = recipientId,
      recipientName = recipientName,
      recipientPhone = recipientPhone,
      consentVerified = consentVerified,
      merchantApproved = merchantApproved,
      category = category,
      messageBody = messageBody,
      channel = channel,
      attachmentLabel = attachmentLabel,
    )
  }

  fun adjustCustomerLoyaltyPoints(customerId: String, pointsDelta: Int, reason: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      customerGrowthRepository.grantOrRedeemLoyaltyPoints(current.user.id, shopId, customerId, pointsDelta, reason)
        .onSuccess { showNotice("Updated loyalty points (${if (pointsDelta > 0) "+$pointsDelta" else "$pointsDelta"} pts).", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Loyalty update failed.", NoticeTone.ERROR) }
    }
  }

  fun createCustomerOffer(
    customerId: String,
    title: String,
    offerCode: String,
    discountPercent: String,
    minSpendRupees: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val pctBps = KiranaMoney.parsePercentToBps(discountPercent)
    val minPaise = KiranaMoney.parseRupeesToPaise(minSpendRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      customerGrowthRepository.createCustomerOffer(current.user.id, shopId, customerId, title, offerCode, pctBps, minPaise)
        .onSuccess { showNotice("Issued offer ${it.offerCode} for ${it.customerName}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not create offer.", NoticeTone.ERROR) }
    }
  }

  fun redeemCustomerOffer(offer: CustomerRewardOfferEntity) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      customerGrowthRepository.markOfferRedeemed(current.user.id, shopId, offer)
        .onSuccess { showNotice("Marked offer ${offer.offerCode} redeemed.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Redemption failed.", NoticeTone.ERROR) }
    }
  }

  fun updatePoDeliveryStatus(poId: String, status: SupplierDeliveryStatus) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      inventoryPurchaseRepository.updatePurchaseOrderDeliveryStatus(current.user.id, shopId, poId, status)
        .onSuccess { showNotice("${it.poNumber} marked ${status.label}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Delivery update failed.", NoticeTone.ERROR) }
    }
  }

  fun openCashDrawer(openingCashRupees: String, notes: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val openingPaise = KiranaMoney.parseRupeesToPaise(openingCashRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      cashExpenseRepository.openCashDrawer(current.user.id, shopId, openingPaise, notes = notes)
        .onSuccess { showNotice("Opened cash drawer for ${it.businessDate}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not open cash drawer.", NoticeTone.ERROR) }
    }
  }

  fun closeAndReconcileDrawer(
    sessionId: String,
    countedClosingRupees: String,
    expectedClosingPaise: Long,
    notes: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val countedPaise = KiranaMoney.parseRupeesToPaise(countedClosingRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      cashExpenseRepository.closeAndReconcileDrawer(current.user.id, shopId, sessionId, countedPaise, expectedClosingPaise, notes)
        .onSuccess {
          val tone = if (it.discrepancyPaise == 0L) NoticeTone.SUCCESS else NoticeTone.WARNING
          showNotice("Drawer closed. Discrepancy: ₹${it.discrepancyPaise / 100.0}.", tone)
        }
        .onFailure { showNotice(it.message ?: "Reconciliation failed.", NoticeTone.ERROR) }
    }
  }

  fun recordCashMovement(
    kind: CashMovementKind,
    category: String,
    paymentMode: String,
    amountRupees: String,
    notes: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val paise = KiranaMoney.parseRupeesToPaise(amountRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      cashExpenseRepository.recordCashMovement(current.user.id, shopId, kind, category, paymentMode, paise, notes)
        .onSuccess { showNotice("Recorded ${kind.label} (${it.referenceNumber}).", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Cash entry failed.", NoticeTone.ERROR) }
    }
  }

  fun computeDailyCashSummary(): DailyCashSummary {
    val data = workspaceData.value
    val today = cashExpenseRepository.todayBusinessDate()
    val drawer = data.cashDrawerSessions.firstOrNull { it.businessDate == today }
    return cashExpenseRepository.computeDailyCashSummary(
      businessDate = today,
      drawerSession = drawer,
      saleBills = data.saleBills,
      khataEntries = data.khataEntries,
      supplierPayments = data.supplierPayments,
      cashEntries = data.cashLedgerEntries,
      legacyTransactions = data.transactions,
    )
  }

  fun askAssistant(prompt: String) {
    val data = workspaceData.value
    val shopName = data.activeShop?.name ?: "Kirana Store"
    val context = VerifiedShopAiContext(
      shopName = shopName,
      products = data.products,
      customers = data.customers,
      saleBills = data.saleBills,
      saleBillItems = data.saleBillItems,
      suppliers = data.suppliers,
      purchaseInvoices = data.purchaseInvoices,
      transactions = data.transactions,
      cashEntries = data.cashLedgerEntries,
      rewardsAndOffers = data.customerRewards,
    )
    viewModelScope.launch {
      _aiState.value = AiScreenState.Loading
      aiRepository.askWithContext(context, prompt)
        .onSuccess { _aiState.value = AiScreenState.Success(it) }
        .onFailure { _aiState.value = AiScreenState.Error(it.message ?: "Assistant error") }
    }
  }

  // --- Part 4 Shared Barcode Network, Kirana Network, Multi-Store Governance, Subscription & Payments ---
  fun searchSharedCatalogOffline(entries: List<SharedBarcodeCatalogEntity>, query: String): List<SharedBarcodeCatalogEntity> =
    sharedBarcodeNetworkRepository.searchSharedCatalogOffline(entries, query)

  fun contributeSharedBarcode(input: SharedCatalogContributionInput) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      sharedBarcodeNetworkRepository.submitContribution(current.user.id, shopId, input)
        .onSuccess { showNotice("Submitted ${it.productName} (${it.barcode}) for verification.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Contribution validation failed.", NoticeTone.ERROR) }
    }
  }

  fun moderateSharedBarcode(entryId: String, approve: Boolean, notes: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      sharedBarcodeNetworkRepository.moderateContribution(current.user.id, shopId, entryId, approve, notes)
        .onSuccess { showNotice("${it.productName} v${it.catalogVersion} -> ${it.status}", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Moderation failed.", NoticeTone.ERROR) }
    }
  }

  fun addSharedRegionalName(entryId: String, language: AppLanguage, localizedName: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      sharedBarcodeNetworkRepository.addOrUpdateRegionalName(current.user.id, shopId, entryId, language, localizedName)
        .onSuccess { showNotice("Saved ${language.englishName} name for ${it.productName}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not add regional name.", NoticeTone.ERROR) }
    }
  }

  fun adoptSharedBarcodeToShop(
    entry: SharedBarcodeCatalogEntity,
    sku: String,
    purchaseCostRupees: String,
    sellingRupees: String,
    openingStockQty: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val costPaise = KiranaMoney.parseRupeesToPaise(purchaseCostRupees) ?: 0L
    val sellPaise = KiranaMoney.parseRupeesToPaise(sellingRupees) ?: 0L
    val stockMilli = KiranaMoney.parseSignedQuantityToMilli(openingStockQty)?.coerceAtLeast(0L) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      sharedBarcodeNetworkRepository.adoptVerifiedEntryToPrivateShop(
        actorUserId = current.user.id,
        shopId = shopId,
        entryId = entry.id,
        sku = sku,
        privatePurchaseCostPaise = costPaise,
        privateSellingPricePaise = sellPaise,
        openingStockMilli = stockMilli,
      ).onSuccess { showNotice("Imported ${it.name} into your private store catalog.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Import failed.", NoticeTone.ERROR) }
    }
  }

  fun isNetworkBackendConfigured(): Boolean = kiranaNetworkRepository.isBackendConfigured()

  fun updateShopNetworkOptIn(
    discoverable: Boolean,
    shareStockAvailability: Boolean,
    radiusKm: Int,
    deliveryAvailable: Boolean,
    optInStockSummary: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaNetworkRepository.updateShopNetworkOptIn(current.user.id, shopId, discoverable, shareStockAvailability, radiusKm, deliveryAvailable, optInStockSummary)
        .onSuccess {
          _activeSessionKey.value = current.user.id to shopId
          showNotice("Updated Kirana Network opt-in settings.", NoticeTone.SUCCESS)
        }
        .onFailure { showNotice(it.message ?: "Could not update opt-in settings.", NoticeTone.ERROR) }
    }
  }

  suspend fun syncNetworkDirectory(city: String, state: String, radiusKm: Int): BackendSyncResult<List<NetworkMerchantProfileEntity>> {
    val current = _authState.value as? AuthUiState.Authenticated
      ?: return BackendSyncResult.Failure("Not signed in")
    val shopId = current.session.activeShopId ?: return BackendSyncResult.Failure("No store selected")
    return kiranaNetworkRepository.syncDirectoryFromBackend(current.user.id, shopId, city, state, radiusKm)
  }

  suspend fun searchEmergencyNetworkStock(query: String, city: String): BackendSyncResult<List<NetworkStockQuote>> {
    val current = _authState.value as? AuthUiState.Authenticated
      ?: return BackendSyncResult.Failure("Not signed in")
    val shopId = current.session.activeShopId ?: return BackendSyncResult.Failure("No store selected")
    return kiranaNetworkRepository.queryLiveOptInAvailability(current.user.id, shopId, query, city)
  }

  fun requestNetworkStockExchange(
    providerShopId: String,
    providerShopName: String,
    barcode: String,
    productName: String,
    unit: String,
    qtyInput: String,
    agreedCostRupees: String,
    deliveryMode: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val qtyMilli = KiranaMoney.parseQuantityToMilli(qtyInput) ?: 0L
    val costPaise = KiranaMoney.parseRupeesToPaise(agreedCostRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaNetworkRepository.requestStockExchange(current.user.id, shopId, providerShopId, providerShopName, barcode, productName, unit, qtyMilli, costPaise, deliveryMode)
        .onSuccess { showNotice("Requested exchange ${it.referenceNumber}; awaiting partner approval.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Exchange request failed.", NoticeTone.ERROR) }
    }
  }

  fun respondNetworkStockExchange(exchangeId: String, approve: Boolean, etaNotes: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaNetworkRepository.respondToStockExchange(current.user.id, shopId, exchangeId, approve, etaNotes)
        .onSuccess { showNotice("Exchange ${it.referenceNumber}: ${it.status}", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Exchange response failed.", NoticeTone.ERROR) }
    }
  }

  fun updateNetworkExchangeDelivery(exchangeId: String, status: String, etaNotes: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaNetworkRepository.updateExchangeDeliveryStatus(current.user.id, shopId, exchangeId, status, etaNotes)
        .onSuccess { showNotice("${it.referenceNumber} delivery -> ${it.deliveryStatus}", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Delivery update failed.", NoticeTone.ERROR) }
    }
  }

  fun sendNetworkMerchantMessage(recipientShopId: String, recipientName: String, body: String, exchangeId: String?) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaNetworkRepository.sendMerchantMessage(current.user.id, shopId, recipientShopId, recipientName, body, exchangeId)
        .onSuccess { showNotice("Sent message to ${it.recipientName}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Message failed.", NoticeTone.ERROR) }
    }
  }

  fun createNetworkGroupPool(
    distributorName: String,
    productName: String,
    barcode: String,
    unit: String,
    targetQty: String,
    pledgeQty: String,
    unitPriceRupees: String,
  ) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val targetMilli = KiranaMoney.parseQuantityToMilli(targetQty) ?: 0L
    val pledgeMilli = KiranaMoney.parseQuantityToMilli(pledgeQty) ?: 0L
    val pricePaise = KiranaMoney.parseRupeesToPaise(unitPriceRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaNetworkRepository.createGroupPurchasePool(
        actorUserId = current.user.id,
        shopId = shopId,
        distributorName = distributorName,
        productName = productName,
        barcode = barcode,
        unit = unit,
        targetQtyMilli = targetMilli,
        initialPledgeMilli = pledgeMilli,
        poolUnitPricePaise = pricePaise,
        city = workspaceData.value.activeShop?.city.orEmpty(),
      ).onSuccess { showNotice("Opened group pool ${it.poolCode}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Could not create pool.", NoticeTone.ERROR) }
    }
  }

  fun pledgeNetworkGroupPool(poolId: String, qtyInput: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val qtyMilli = KiranaMoney.parseQuantityToMilli(qtyInput) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      kiranaNetworkRepository.pledgeToGroupPool(current.user.id, shopId, poolId, qtyMilli)
        .onSuccess { showNotice("Joined pool ${it.poolCode} (${it.status}).", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Pledge failed.", NoticeTone.ERROR) }
    }
  }

  fun computeAggregatedNetworkDemand(): List<AggregatedDemandItem> =
    kiranaNetworkRepository.computeAggregatedDemand(workspaceData.value.products, workspaceData.value.groupPools)

  fun computeStaffSales(): List<StaffSalesRow> =
    multiStoreGovernanceRepository.computeStaffSales(workspaceData.value.staff, workspaceData.value.saleBills)

  fun permissionsForRole(roleCode: RoleCode): List<PermissionKey> =
    multiStoreGovernanceRepository.permissionsForRole(roleCode)

  fun setStaffLanguagePreference(targetUserId: String, language: AppLanguage) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      multiStoreGovernanceRepository.updateStaffLanguagePreference(current.user.id, shopId, targetUserId, language)
        .onSuccess {
          if (targetUserId == current.user.id) {
            sessionPreferences.setLanguage(language)
          }
          showNotice("Updated staff language to ${language.displayName}.", NoticeTone.SUCCESS)
        }
        .onFailure { showNotice(it.message ?: "Language update denied.", NoticeTone.ERROR) }
    }
  }

  fun submitApprovalRequest(actionType: ApprovalActionType, summary: String, amountRupees: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    val amountPaise = KiranaMoney.parseRupeesToPaise(amountRupees) ?: 0L
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      multiStoreGovernanceRepository.submitApprovalRequest(current.user.id, shopId, actionType, summary, amountPaise)
        .onSuccess { showNotice("Submitted ${actionType.label} approval request.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Submission failed.", NoticeTone.ERROR) }
    }
  }

  fun reviewApprovalRequest(approvalId: String, approve: Boolean, notes: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      if (!ensureWritable(shopId)) return@launch
      multiStoreGovernanceRepository.reviewApprovalRequest(current.user.id, shopId, approvalId, approve, notes)
        .onSuccess { showNotice("Approval ${it.status}.", NoticeTone.SUCCESS) }
        .onFailure { showNotice(it.message ?: "Approval review denied.", NoticeTone.ERROR) }
    }
  }

  fun isPaymentGatewayConfigured(): Boolean = subscriptionPaymentRepository.isGatewayConfigured()

  fun acknowledgeTrialReminder(day: Int) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      subscriptionPaymentRepository.acknowledgeReminderDay(current.user.id, shopId, day)
        .onSuccess { showNotice("Acknowledged Day $day trial reminder.", NoticeTone.INFO) }
        .onFailure { showNotice(it.message ?: "Could not acknowledge reminder.", NoticeTone.ERROR) }
    }
  }

  fun initiateAnnualSubscriptionCheckout(method: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      subscriptionPaymentRepository.initiateAnnualCheckout(current.user.id, shopId, method)
        .onSuccess { (pay, upiUri) ->
          _latestUpiPaymentUri.value = upiUri
          showNotice("Order ${pay.orderId} created. Awaiting verified server webhook confirmation.", NoticeTone.INFO)
        }
        .onFailure { showNotice(it.message ?: "Checkout initiation unavailable.", NoticeTone.WARNING) }
    }
  }

  fun reconcileSubscriptionPayment(orderId: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      subscriptionPaymentRepository.reconcilePayment(current.user.id, shopId, orderId)
        .onSuccess { showNotice("Payment ${it.orderId} reconciled=${it.reconciled}.", NoticeTone.INFO) }
        .onFailure { showNotice(it.message ?: "Reconciliation failed.", NoticeTone.ERROR) }
    }
  }

  fun refundSubscriptionPayment(orderId: String, reason: String) {
    val current = _authState.value as? AuthUiState.Authenticated ?: return
    val shopId = current.session.activeShopId ?: return
    viewModelScope.launch {
      subscriptionPaymentRepository.recordRefund(current.user.id, shopId, orderId, reason)
        .onSuccess { showNotice("Issued refund ${it.refundId} for ${it.orderId}.", NoticeTone.INFO) }
        .onFailure { showNotice(it.message ?: "Refund failed.", NoticeTone.ERROR) }
    }
  }

  fun formatSubscriptionReceipt(shop: ShopEntity?, payment: SubscriptionPaymentEntity): String =
    subscriptionPaymentRepository.formatPaymentReceipt(shop, payment)
}

private data class CatalogBundle(
  val products: List<com.example.data.local.ProductEntity>,
  val variants: List<com.example.data.local.ProductVariantEntity>,
  val batches: List<com.example.data.local.StockBatchEntity>,
  val movements: List<com.example.data.local.StockMovementEntity>,
  val transfers: List<com.example.data.local.StockTransferEntity>,
)

private data class SalesKhataBundle(
  val customers: List<com.example.data.local.CustomerEntity>,
  val heldBills: List<HeldBillEntity>,
  val saleBills: List<SaleBillEntity>,
  val saleBillItems: List<SaleBillItemEntity>,
  val khataEntries: List<com.example.data.local.KhataLedgerEntryEntity>,
)

private data class PurchaseBundle(
  val suppliers: List<com.example.data.local.SupplierEntity>,
  val purchaseOrders: List<PurchaseOrderEntity>,
  val purchaseOrderItems: List<com.example.data.local.PurchaseOrderItemEntity>,
  val purchaseInvoices: List<com.example.data.local.PurchaseInvoiceEntity>,
  val purchaseInvoiceItems: List<com.example.data.local.PurchaseInvoiceItemEntity>,
)

private data class MetaBundle(
  val auditEvents: List<com.example.data.local.AuditEventEntity>,
  val syncQueue: List<com.example.data.local.SyncQueueEntity>,
  val staff: List<com.example.data.local.ShopMembershipView>,
  val subscription: com.example.data.local.SubscriptionRecordEntity?,
)

private data class OpsBundle(
  val supplierPayments: List<com.example.data.local.SupplierPaymentEntity>,
  val transactions: List<com.example.data.local.TransactionEntity>,
  val auditEvents: List<com.example.data.local.AuditEventEntity>,
  val syncQueue: List<com.example.data.local.SyncQueueEntity>,
  val staff: List<com.example.data.local.ShopMembershipView>,
  val subscription: com.example.data.local.SubscriptionRecordEntity?,
)

private data class GrowthCommsBundle(
  val templates: List<WhatsAppTemplateEntity>,
  val logs: List<WhatsAppMessageLogEntity>,
  val rewards: List<CustomerRewardOfferEntity>,
  val drawerSessions: List<CashDrawerSessionEntity>,
  val cashEntries: List<CashLedgerEntryEntity>,
)

private data class Part4NetworkBundle(
  val sharedCatalog: List<SharedBarcodeCatalogEntity>,
  val networkMerchants: List<NetworkMerchantProfileEntity>,
  val stockExchanges: List<NetworkStockExchangeEntity>,
  val networkMessages: List<NetworkMessageEntity>,
  val groupPools: List<GroupPurchasePoolEntity>,
)

private data class Part4GovBundle(
  val groupPledges: List<GroupPurchasePledgeEntity>,
  val approvals: List<com.example.data.local.ApprovalRequestEntity>,
  val subscriptionPayments: List<SubscriptionPaymentEntity>,
)

private data class Part3And4Meta(
  val ops: OpsBundle,
  val growth: GrowthCommsBundle,
  val network: Part4NetworkBundle,
  val gov: Part4GovBundle,
)

class OskhetriViewModelFactory(
  private val authRepository: AuthRepository,
  private val kiranaRepository: KiranaRepository,
  private val posRepository: PosRepository,
  private val khataRepository: KhataRepository,
  private val inventoryPurchaseRepository: InventoryPurchaseRepository,
  private val whatsappCommandRepository: WhatsAppCommandRepository,
  private val customerGrowthRepository: CustomerGrowthRepository,
  private val cashExpenseRepository: CashExpenseRepository,
  private val sharedBarcodeNetworkRepository: SharedBarcodeNetworkRepository,
  private val kiranaNetworkRepository: KiranaNetworkRepository,
  private val multiStoreGovernanceRepository: MultiStoreGovernanceRepository,
  private val subscriptionPaymentRepository: SubscriptionPaymentRepository,
  private val aiRepository: AiRepository,
  private val sessionPreferences: SessionPreferences,
  private val connectivityObserver: ConnectivityObserver,
) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    return OskhetriViewModel(
      authRepository = authRepository,
      kiranaRepository = kiranaRepository,
      posRepository = posRepository,
      khataRepository = khataRepository,
      inventoryPurchaseRepository = inventoryPurchaseRepository,
      whatsappCommandRepository = whatsappCommandRepository,
      customerGrowthRepository = customerGrowthRepository,
      cashExpenseRepository = cashExpenseRepository,
      sharedBarcodeNetworkRepository = sharedBarcodeNetworkRepository,
      kiranaNetworkRepository = kiranaNetworkRepository,
      multiStoreGovernanceRepository = multiStoreGovernanceRepository,
      subscriptionPaymentRepository = subscriptionPaymentRepository,
      aiRepository = aiRepository,
      sessionPreferences = sessionPreferences,
      connectivityObserver = connectivityObserver,
    ) as T
  }
}
