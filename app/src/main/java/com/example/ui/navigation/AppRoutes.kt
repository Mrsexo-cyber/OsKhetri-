package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.core.i18n.OskhetriCopy

enum class NavGroup(val title: String) {
  COUNTER("Counter & Ledger"),
  CATALOG("Catalog & Supply"),
  NETWORK("Network & Intelligence"),
  ADMIN("Store & Administration"),
}

enum class OskhetriRoute(
  val route: String,
  val group: NavGroup,
  val icon: ImageVector,
  val isPrimaryMobileTab: Boolean = false,
) {
  HOME("home", NavGroup.COUNTER, Icons.Outlined.Home, isPrimaryMobileTab = true),
  BILLING("billing", NavGroup.COUNTER, Icons.Outlined.ReceiptLong, isPrimaryMobileTab = true),
  KHATA("khata", NavGroup.COUNTER, Icons.Outlined.Book, isPrimaryMobileTab = true),
  INVENTORY("inventory", NavGroup.CATALOG, Icons.Outlined.Inventory2),
  PRODUCTS("products", NavGroup.CATALOG, Icons.Outlined.ShoppingBag, isPrimaryMobileTab = true),
  CUSTOMERS("customers", NavGroup.COUNTER, Icons.Outlined.Group),
  PURCHASES("purchases", NavGroup.CATALOG, Icons.Outlined.ShoppingCart),
  SUPPLIERS("suppliers", NavGroup.CATALOG, Icons.Outlined.LocalShipping),
  WHATSAPP("whatsapp", NavGroup.NETWORK, Icons.Outlined.ChatBubbleOutline),
  BARCODE_NETWORK("barcode_network", NavGroup.NETWORK, Icons.Outlined.QrCodeScanner),
  KIRANA_NETWORK("kirana_network", NavGroup.NETWORK, Icons.Outlined.Hub),
  AI_ASSISTANT("ai_assistant", NavGroup.NETWORK, Icons.Outlined.AutoAwesome),
  ANALYTICS("analytics", NavGroup.NETWORK, Icons.Outlined.Analytics),
  CASH_EXPENSES("cash_expenses", NavGroup.COUNTER, Icons.Outlined.AccountBalanceWallet),
  MULTI_STORE("multi_store", NavGroup.ADMIN, Icons.Outlined.Storefront),
  STAFF("staff", NavGroup.ADMIN, Icons.Outlined.Badge),
  SUBSCRIPTION("subscription", NavGroup.ADMIN, Icons.Outlined.CreditCard),
  SETTINGS("settings", NavGroup.ADMIN, Icons.Outlined.Settings);

  fun label(copy: OskhetriCopy): String = when (this) {
    HOME -> copy.navHome
    BILLING -> copy.navBilling
    KHATA -> copy.navKhata
    INVENTORY -> copy.navInventory
    PRODUCTS -> copy.navProducts
    CUSTOMERS -> copy.navCustomers
    PURCHASES -> copy.navPurchases
    SUPPLIERS -> copy.navSuppliers
    WHATSAPP -> copy.navWhatsApp
    BARCODE_NETWORK -> copy.navBarcodeNetwork
    KIRANA_NETWORK -> copy.navKiranaNetwork
    AI_ASSISTANT -> copy.navAiAssistant
    ANALYTICS -> copy.navAnalytics
    CASH_EXPENSES -> copy.navCashExpenses
    MULTI_STORE -> copy.navMultiStore
    STAFF -> copy.navStaff
    SUBSCRIPTION -> copy.navSubscription
    SETTINGS -> copy.navSettings
  }

  companion object {
    val primaryMobileTabs: List<OskhetriRoute> = entries.filter { it.isPrimaryMobileTab }

    fun fromRoute(route: String?): OskhetriRoute =
      entries.firstOrNull { it.route == route } ?: HOME
  }
}
