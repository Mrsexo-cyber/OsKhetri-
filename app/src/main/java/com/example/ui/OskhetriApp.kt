package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalOskhetriCopy
import com.example.core.i18n.OskhetriI18n
import com.example.data.repository.ConsolidatedOwnerDashboard
import com.example.data.repository.SubscriptionPaymentRepository
import com.example.ui.components.OskhetriLoadingState
import com.example.ui.navigation.OskhetriRoute
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.admin.MultiStoreGovernanceScreen
import com.example.ui.screens.admin.StaffGovernanceScreen
import com.example.ui.screens.admin.SubscriptionAndPaymentsScreen
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.catalog.InventoryScreen
import com.example.ui.screens.catalog.ProductsScreen
import com.example.ui.screens.comms.WhatsAppCommandCenterScreen
import com.example.ui.screens.finance.AiAssistantScreen
import com.example.ui.screens.finance.AnalyticsScreen
import com.example.ui.screens.finance.CashExpensesScreen
import com.example.ui.screens.khata.CustomersScreen
import com.example.ui.screens.khata.KhataScreen
import com.example.ui.screens.network.KiranaNetworkScreen
import com.example.ui.screens.network.SharedBarcodeNetworkScreen
import com.example.ui.screens.pos.PosBillingScreen
import com.example.ui.screens.purchases.PurchasesScreen
import com.example.ui.screens.purchases.SuppliersScreen
import com.example.ui.shell.WorkspaceShell
import com.example.ui.theme.OskhetriTheme
import com.example.ui.theme.tokensForWidth
import com.example.ui.viewmodel.AuthUiState
import com.example.ui.viewmodel.OskhetriViewModel

@Composable
fun OskhetriApp(viewModel: OskhetriViewModel) {
  val authState by viewModel.authState.collectAsStateWithLifecycle()
  val preferences by viewModel.preferences.collectAsStateWithLifecycle()
  val workspaceData by viewModel.workspaceData.collectAsStateWithLifecycle()
  val isOnline by viewModel.isEffectiveOnline.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
  val notice by viewModel.notice.collectAsStateWithLifecycle()
  val twoFactorChallenge by viewModel.twoFactorChallenge.collectAsStateWithLifecycle()
  val aiState by viewModel.aiState.collectAsStateWithLifecycle()
  val latestCompletedBill by viewModel.latestCompletedBill.collectAsStateWithLifecycle()
  val whatsappTargetCustomerId by viewModel.whatsappTargetCustomerId.collectAsStateWithLifecycle()
  val whatsappTargetSupplierId by viewModel.whatsappTargetSupplierId.collectAsStateWithLifecycle()
  val latestUpiPaymentUri by viewModel.latestUpiPaymentUri.collectAsStateWithLifecycle()

  val copy = OskhetriI18n.forLanguage(preferences.language)

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val tokens = tokensForWidth(maxWidth)
    CompositionLocalProvider(LocalOskhetriCopy provides copy) {
      OskhetriTheme(darkTheme = preferences.darkTheme, tokens = tokens) {
        when (val auth = authState) {
          AuthUiState.Loading -> {
            Box(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              contentAlignment = Alignment.Center,
            ) {
              OskhetriLoadingState("Initializing OSKHETRI Kirana OS...")
            }
          }

          is AuthUiState.Unauthenticated -> {
            AuthScreen(
              authState = auth,
              isBusy = isBusy,
              notice = notice,
              onDismissNotice = viewModel::dismissNotice,
              onLogin = viewModel::login,
              onSignup = viewModel::signup,
              onRequestReset = viewModel::requestPasswordReset,
              onResetPassword = viewModel::resetPassword,
            )
          }

          is AuthUiState.Authenticated -> {
            key(auth.user.id) {
              val navController = rememberNavController()
              val backStackEntry by navController.currentBackStackEntryAsState()
              val currentRoute = OskhetriRoute.fromRoute(backStackEntry?.destination?.route)

              val navigateTo: (OskhetriRoute) -> Unit = { target ->
                navController.navigate(target.route) {
                  launchSingleTop = true
                  restoreState = true
                  popUpTo(OskhetriRoute.HOME.route) {
                    saveState = true
                  }
                }
              }

              WorkspaceShell(
                currentRoute = currentRoute,
                workspaceData = workspaceData,
                userName = auth.user.fullName,
                language = preferences.language,
                isOnline = isOnline,
                notice = notice,
                onDismissNotice = viewModel::dismissNotice,
                onNavigate = navigateTo,
                onSyncNow = viewModel::processSyncQueue,
                onSelectLanguage = viewModel::setLanguage,
                onLogout = viewModel::logout,
              ) {
                NavHost(
                  navController = navController,
                  startDestination = OskhetriRoute.HOME.route,
                ) {
                  composable(OskhetriRoute.HOME.route) {
                    HomeScreen(
                      workspaceData = workspaceData,
                      isOnline = isOnline,
                      onNavigate = navigateTo,
                      onSyncNow = viewModel::processSyncQueue,
                    )
                  }
                  composable(OskhetriRoute.BILLING.route) {
                    PosBillingScreen(
                      workspaceData = workspaceData,
                      latestCompletedBill = latestCompletedBill,
                      onClearLatestCompletedBill = viewModel::clearLatestCompletedBill,
                      onCompleteBill = viewModel::completePosBill,
                      onHoldBill = viewModel::holdPosBill,
                      parseHeldLines = viewModel::parseHeldCartLines,
                      onDiscardHeldBill = viewModel::discardHeldBill,
                      onReturnBillItems = viewModel::returnSaleBillItems,
                      loadBillItems = viewModel::getBillItems,
                      onShowNotice = viewModel::showNotice,
                    )
                  }
                  composable(OskhetriRoute.KHATA.route) {
                    KhataScreen(
                      workspaceData = workspaceData,
                      onRecordKhataEntry = viewModel::recordKhataEntry,
                      loadCustomerLedger = viewModel::getCustomerLedger,
                      verifyReconciliation = viewModel::verifyCustomerReconciliation,
                      onNavigateToCustomers = { navigateTo(OskhetriRoute.CUSTOMERS) },
                      onShowNotice = viewModel::showNotice,
                    )
                  }
                  composable(OskhetriRoute.INVENTORY.route) {
                    InventoryScreen(
                      workspaceData = workspaceData,
                      insights = viewModel.computeInventoryInsights(),
                      onAdjustStock = viewModel::adjustStock,
                      onTransferStock = viewModel::transferStockBetweenStores,
                      onNavigateToProducts = { navigateTo(OskhetriRoute.PRODUCTS) },
                      onNavigateToPurchases = { navigateTo(OskhetriRoute.PURCHASES) },
                    )
                  }
                  composable(OskhetriRoute.PRODUCTS.route) {
                    ProductsScreen(
                      workspaceData = workspaceData,
                      onSaveProductRich = viewModel::saveProductRich,
                      onSaveVariant = viewModel::saveVariant,
                      onDeleteProduct = viewModel::deleteProduct,
                      onShowNotice = viewModel::showNotice,
                    )
                  }
                  composable(OskhetriRoute.CUSTOMERS.route) {
                    CustomersScreen(
                      workspaceData = workspaceData,
                      onSaveCustomerAccount = viewModel::saveCustomerAccount,
                      onAdjustLoyaltyPoints = viewModel::adjustCustomerLoyaltyPoints,
                      onCreateOffer = viewModel::createCustomerOffer,
                      onRedeemOffer = viewModel::redeemCustomerOffer,
                      onOpenWhatsAppForCustomer = { custId ->
                        viewModel.selectWhatsAppTarget(customerId = custId, supplierId = null)
                        navigateTo(OskhetriRoute.WHATSAPP)
                      },
                    )
                  }
                  composable(OskhetriRoute.PURCHASES.route) {
                    PurchasesScreen(
                      workspaceData = workspaceData,
                      onCreatePurchaseOrder = viewModel::createPurchaseOrder,
                      onReceivePurchaseOrder = viewModel::receivePurchaseOrder,
                      onRecordPurchaseInvoiceOrReturn = viewModel::receivePurchaseInvoiceOrReturn,
                      onNavigateToSuppliers = { navigateTo(OskhetriRoute.SUPPLIERS) },
                      onShowNotice = viewModel::showNotice,
                    )
                  }
                  composable(OskhetriRoute.SUPPLIERS.route) {
                    SuppliersScreen(
                      workspaceData = workspaceData,
                      onSaveSupplier = viewModel::saveSupplier,
                      onRecordSupplierPayment = viewModel::recordSupplierPayment,
                      onUpdatePoDeliveryStatus = viewModel::updatePoDeliveryStatus,
                      onOpenWhatsAppForSupplier = { supId ->
                        viewModel.selectWhatsAppTarget(customerId = null, supplierId = supId)
                        navigateTo(OskhetriRoute.WHATSAPP)
                      },
                    )
                  }
                  composable(OskhetriRoute.WHATSAPP.route) {
                    WhatsAppCommandCenterScreen(
                      workspaceData = workspaceData,
                      initialCustomerId = whatsappTargetCustomerId,
                      initialSupplierId = whatsappTargetSupplierId,
                      loadBillItems = viewModel::getBillItems,
                      loadCustomerLedger = viewModel::getCustomerLedger,
                      onSaveTemplate = viewModel::saveWhatsAppTemplate,
                      onDeleteTemplate = viewModel::deleteWhatsAppTemplate,
                      onDispatchMessage = viewModel::dispatchWhatsAppMessage,
                      onShowNotice = viewModel::showNotice,
                    )
                  }
                  composable(OskhetriRoute.BARCODE_NETWORK.route) {
                    SharedBarcodeNetworkScreen(
                      workspaceData = workspaceData,
                      activeLanguage = preferences.language,
                      searchSharedCatalog = viewModel::searchSharedCatalogOffline,
                      onContribute = viewModel::contributeSharedBarcode,
                      onModerate = viewModel::moderateSharedBarcode,
                      onAddRegionalName = viewModel::addSharedRegionalName,
                      onAdoptToPrivateShop = viewModel::adoptSharedBarcodeToShop,
                      onNavigateToProducts = { navigateTo(OskhetriRoute.PRODUCTS) },
                    )
                  }
                  composable(OskhetriRoute.KIRANA_NETWORK.route) {
                    KiranaNetworkScreen(
                      workspaceData = workspaceData,
                      isBackendConfigured = viewModel.isNetworkBackendConfigured(),
                      aggregatedDemand = viewModel.computeAggregatedNetworkDemand(),
                      onUpdateOptIn = viewModel::updateShopNetworkOptIn,
                      onSyncDirectory = viewModel::syncNetworkDirectory,
                      onSearchEmergencyStock = viewModel::searchEmergencyNetworkStock,
                      onRequestExchange = viewModel::requestNetworkStockExchange,
                      onRespondExchange = viewModel::respondNetworkStockExchange,
                      onUpdateExchangeDelivery = viewModel::updateNetworkExchangeDelivery,
                      onSendMessage = viewModel::sendNetworkMerchantMessage,
                      onCreateGroupPool = viewModel::createNetworkGroupPool,
                      onPledgeGroupPool = viewModel::pledgeNetworkGroupPool,
                      onShowNotice = viewModel::showNotice,
                    )
                  }
                  composable(OskhetriRoute.AI_ASSISTANT.route) {
                    AiAssistantScreen(
                      aiState = aiState,
                      onAsk = viewModel::askAssistant,
                    )
                  }
                  composable(OskhetriRoute.ANALYTICS.route) {
                    AnalyticsScreen(workspaceData = workspaceData)
                  }
                  composable(OskhetriRoute.CASH_EXPENSES.route) {
                    CashExpensesScreen(
                      workspaceData = workspaceData,
                      dailyCashSummary = viewModel.computeDailyCashSummary(),
                      onOpenCashDrawer = viewModel::openCashDrawer,
                      onCloseAndReconcileDrawer = viewModel::closeAndReconcileDrawer,
                      onRecordCashMovement = viewModel::recordCashMovement,
                    )
                  }
                  composable(OskhetriRoute.MULTI_STORE.route) {
                    MultiStoreGovernanceScreen(
                      workspaceData = workspaceData,
                      consolidatedDashboard = workspaceData.consolidatedDashboard
                        ?: ConsolidatedOwnerDashboard(0, 0L, 0, 0L, 0L, 0L, emptyList()),
                      onSwitchShop = viewModel::switchShop,
                      onCreateShop = viewModel::createShop,
                      onSubmitApproval = viewModel::submitApprovalRequest,
                      onReviewApproval = viewModel::reviewApprovalRequest,
                      onNavigateToInventory = { navigateTo(OskhetriRoute.INVENTORY) },
                    )
                  }
                  composable(OskhetriRoute.STAFF.route) {
                    StaffGovernanceScreen(
                      workspaceData = workspaceData,
                      staffSales = viewModel.computeStaffSales(),
                      permissionsForRole = viewModel::permissionsForRole,
                      onInviteStaff = viewModel::inviteStaff,
                      onChangeRole = viewModel::changeStaffRole,
                      onSetStaffLanguage = viewModel::setStaffLanguagePreference,
                    )
                  }
                  composable(OskhetriRoute.SUBSCRIPTION.route) {
                    SubscriptionAndPaymentsScreen(
                      workspaceData = workspaceData,
                      evaluation = workspaceData.subscriptionEvaluation
                        ?: SubscriptionPaymentRepository.evaluate(workspaceData.subscription),
                      isPaymentGatewayConfigured = viewModel.isPaymentGatewayConfigured(),
                      latestUpiIntentUri = latestUpiPaymentUri,
                      formatReceipt = viewModel::formatSubscriptionReceipt,
                      onAcknowledgeReminder = viewModel::acknowledgeTrialReminder,
                      onInitiateAnnualCheckout = viewModel::initiateAnnualSubscriptionCheckout,
                      onReconcilePayment = viewModel::reconcileSubscriptionPayment,
                      onRefundPayment = viewModel::refundSubscriptionPayment,
                      onExportBackupJson = viewModel::exportTenantBackup,
                      onShowNotice = viewModel::showNotice,
                    )
                  }
                  composable(OskhetriRoute.SETTINGS.route) {
                    SettingsScreen(
                      user = auth.user,
                      currentSessionId = auth.session.id,
                      workspaceData = workspaceData,
                      preferences = preferences,
                      twoFactorChallenge = twoFactorChallenge,
                      onUpdateShopProfile = viewModel::updateShopProfile,
                      onVerifyEmail = viewModel::verifyEmail,
                      onResendVerification = viewModel::resendVerificationCode,
                      onChangePassword = viewModel::changePassword,
                      onBeginTwoFactor = viewModel::startTwoFactorSetup,
                      onConfirmTwoFactor = viewModel::confirmTwoFactorSetup,
                      onDisableTwoFactor = viewModel::disableTwoFactor,
                      onRevokeSession = viewModel::revokeSession,
                      onRevokeOtherSessions = viewModel::revokeOtherSessions,
                      onToggleLanguage = viewModel::setLanguage,
                      onToggleDarkTheme = viewModel::setDarkTheme,
                      onToggleOfflineSim = viewModel::setSimulateOffline,
                      onSyncNow = viewModel::processSyncQueue,
                      onSimulateConflict = viewModel::simulateConflictOnLatestPending,
                      onResolveConflict = viewModel::resolveSyncConflict,
                      onExportBackupJson = viewModel::exportTenantBackup,
                      onRestoreBackupJson = viewModel::restoreFromBackupJson,
                      onShowNotice = viewModel::showNotice,
                      onLogout = viewModel::logout,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
