package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.comms.UnconfiguredWhatsAppBusinessApiAdapter
import com.example.core.network.UnconfiguredKiranaNetworkAdapter
import com.example.core.payments.UnconfiguredPaymentGatewayAdapter
import com.example.core.security.TenantAuthorizationGuard
import com.example.data.ai.VerifiedRuleBasedAiRepository
import com.example.data.local.OskhetriDatabase
import com.example.data.offline.ConnectivityObserver
import com.example.data.preferences.SessionPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.CashExpenseRepository
import com.example.data.repository.CustomerGrowthRepository
import com.example.data.repository.InventoryPurchaseRepository
import com.example.data.repository.KhataRepository
import com.example.data.repository.KiranaNetworkRepository
import com.example.data.repository.KiranaRepository
import com.example.data.repository.MultiStoreGovernanceRepository
import com.example.data.repository.PosRepository
import com.example.data.repository.SharedBarcodeNetworkRepository
import com.example.data.repository.SubscriptionPaymentRepository
import com.example.data.repository.WhatsAppCommandRepository
import com.example.ui.OskhetriApp
import com.example.ui.viewmodel.OskhetriViewModel
import com.example.ui.viewmodel.OskhetriViewModelFactory

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val appContext = applicationContext
    val db = OskhetriDatabase.getInstance(appContext)
    val authDao = db.authDao()
    val rbacDao = db.rbacShopDao()
    val tenantDao = db.tenantOperationsDao()
    val catalogDao = db.catalogInventoryDao()
    val posKhataDao = db.posKhataDao()
    val purchaseDao = db.purchaseSupplierDao()
    val growthDao = db.growthCommsCashDao()
    val part4Dao = db.part4Dao()

    val guard = TenantAuthorizationGuard(rbacDao, tenantDao)
    val authRepo = AuthRepository(authDao, rbacDao, tenantDao)
    val kiranaRepo = KiranaRepository(authDao, rbacDao, tenantDao, guard)
    val posRepo = PosRepository(tenantDao, catalogDao, posKhataDao, guard)
    val khataRepo = KhataRepository(tenantDao, posKhataDao, guard)
    val inventoryPurchaseRepo = InventoryPurchaseRepository(tenantDao, rbacDao, catalogDao, purchaseDao, guard)
    val whatsappPlatformAdapter = UnconfiguredWhatsAppBusinessApiAdapter()
    val whatsappRepo = WhatsAppCommandRepository(growthDao, tenantDao, guard, whatsappPlatformAdapter)
    val customerGrowthRepo = CustomerGrowthRepository(growthDao, tenantDao, guard)
    val cashExpenseRepo = CashExpenseRepository(growthDao, tenantDao, guard)
    val sharedBarcodeRepo = SharedBarcodeNetworkRepository(part4Dao, tenantDao, catalogDao, guard)
    val kiranaNetworkRepo = KiranaNetworkRepository(part4Dao, rbacDao, tenantDao, guard, UnconfiguredKiranaNetworkAdapter())
    val multiStoreRepo = MultiStoreGovernanceRepository(authDao, rbacDao, tenantDao, posKhataDao, purchaseDao, part4Dao, guard)
    val subscriptionPaymentRepo = SubscriptionPaymentRepository(part4Dao, rbacDao, tenantDao, guard, UnconfiguredPaymentGatewayAdapter())
    val aiRepo = VerifiedRuleBasedAiRepository()
    val sessionPrefs = SessionPreferences(appContext)
    val connectivityObserver = ConnectivityObserver(appContext)

    setContent {
      val viewModel: OskhetriViewModel = viewModel(
        factory = OskhetriViewModelFactory(
          authRepository = authRepo,
          kiranaRepository = kiranaRepo,
          posRepository = posRepo,
          khataRepository = khataRepo,
          inventoryPurchaseRepository = inventoryPurchaseRepo,
          whatsappCommandRepository = whatsappRepo,
          customerGrowthRepository = customerGrowthRepo,
          cashExpenseRepository = cashExpenseRepo,
          sharedBarcodeNetworkRepository = sharedBarcodeRepo,
          kiranaNetworkRepository = kiranaNetworkRepo,
          multiStoreGovernanceRepository = multiStoreRepo,
          subscriptionPaymentRepository = subscriptionPaymentRepo,
          aiRepository = aiRepo,
          sessionPreferences = sessionPrefs,
          connectivityObserver = connectivityObserver,
        ),
      )
      OskhetriApp(viewModel = viewModel)
    }
  }
}
