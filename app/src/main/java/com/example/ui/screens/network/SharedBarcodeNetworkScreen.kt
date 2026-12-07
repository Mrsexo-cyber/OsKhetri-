package com.example.ui.screens.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalOskhetriCopy
import com.example.core.money.KiranaMoney
import com.example.data.local.SharedBarcodeCatalogEntity
import com.example.data.local.SharedCatalogStatus
import com.example.data.repository.SharedBarcodeNetworkRepository
import com.example.data.repository.SharedCatalogContributionInput
import com.example.ui.components.CameraBarcodeScannerDialog
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriSearchBar
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.formatInr
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData

@Composable
fun SharedBarcodeNetworkScreen(
  workspaceData: TenantWorkspaceData,
  activeLanguage: AppLanguage,
  searchSharedCatalog: (List<SharedBarcodeCatalogEntity>, String) -> List<SharedBarcodeCatalogEntity>,
  onContribute: (SharedCatalogContributionInput) -> Unit,
  onModerate: (entryId: String, approve: Boolean, notes: String) -> Unit,
  onAddRegionalName: (entryId: String, language: AppLanguage, localizedName: String) -> Unit,
  onAdoptToPrivateShop: (
    entry: SharedBarcodeCatalogEntity,
    sku: String,
    purchaseCostRupees: String,
    sellingRupees: String,
    openingStockQty: String,
  ) -> Unit,
  onNavigateToProducts: () -> Unit,
) {
  val copy = LocalOskhetriCopy.current
  var query by rememberSaveable { mutableStateOf("") }
  var statusFilter by rememberSaveable { mutableStateOf("ALL") }
  var showScanner by remember { mutableStateOf(false) }
  var showContributeDialog by remember { mutableStateOf(false) }
  var adoptingEntry by remember { mutableStateOf<SharedBarcodeCatalogEntity?>(null) }
  var regionalEntry by remember { mutableStateOf<SharedBarcodeCatalogEntity?>(null) }

  val catalog = workspaceData.sharedCatalog
  val filtered = remember(catalog, query, statusFilter) {
    searchSharedCatalog(catalog, query).filter { entry ->
      statusFilter == "ALL" || entry.status == statusFilter
    }
  }
  val verifiedCount = catalog.count { it.status == SharedCatalogStatus.VERIFIED.name }
  val pendingCount = catalog.count { it.status == SharedCatalogStatus.PENDING_MODERATION.name }
  val latestVersion = catalog.maxOfOrNull { it.catalogVersion } ?: 1

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    OskhetriCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(copy.navBarcodeNetwork, style = MaterialTheme.typography.titleLarge)
          Text(
            "Verified: $verifiedCount • Moderation Queue: $pendingCount • Offline Cache v$latestVersion",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
        OskhetriButton(
          text = "Contribute",
          onClick = { showContributeDialog = true },
          leadingIcon = Icons.Outlined.Add,
          testTag = "barcode_contribute_button",
        )
      }
      Spacer(Modifier.height(10.dp))
      OskhetriNotificationBanner(
        message = "Privacy Guaranteed: Only public barcode, brand, pack size, variant & MRP are shared. Your purchase cost, selling price, margin, stock & customers remain strictly private.",
        tone = NoticeTone.INFO,
      )
      Spacer(Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(modifier = Modifier.weight(1f)) {
          OskhetriSearchBar(
            query = query,
            onQueryChange = { query = it },
            placeholder = "Search barcode, brand, or regional name (चावल, ଅଟା, அரிசி)...",
            testTag = "shared_barcode_search_input",
          )
        }
        OskhetriButton(
          text = "Scan",
          onClick = { showScanner = true },
          leadingIcon = Icons.Outlined.QrCodeScanner,
          variant = OskhetriButtonVariant.OUTLINE,
          testTag = "shared_barcode_scan_button",
        )
      }
      Spacer(Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val statuses = listOf("ALL") + SharedCatalogStatus.entries.map { it.name }
        items(statuses) { st ->
          FilterChip(
            selected = statusFilter == st,
            onClick = { statusFilter = st },
            label = { Text(st.replace('_', ' ')) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = OskhetriColors.EmeraldSubtle,
              selectedLabelColor = OskhetriColors.Emerald,
            ),
          )
        }
      }
    }

    if (filtered.isEmpty()) {
      OskhetriEmptyState(
        title = if (query.isBlank()) "Shared catalog ready offline" else "No matching catalog item",
        subtitle = "Contribute a verified barcode with brand, pack size, variant & MRP, or open your private Products catalog.",
        icon = Icons.Outlined.Shield,
        actionLabel = "Add Local Product",
        onAction = onNavigateToProducts,
      )
    } else {
      filtered.forEach { entry ->
        SharedCatalogEntryCard(
          entry = entry,
          onApprove = { onModerate(entry.id, true, "Community moderation approved") },
          onReject = { onModerate(entry.id, false, "Duplicate or invalid variant details") },
          onOpenRegionalDialog = { regionalEntry = entry },
          onOpenAdoptDialog = { adoptingEntry = entry },
        )
      }
    }
  }

  if (showScanner) {
    CameraBarcodeScannerDialog(
      title = "Scan Shared Network Barcode",
      onBarcodeDetected = { query = it },
      onDismiss = { showScanner = false },
    )
  }

  if (showContributeDialog) {
    ContributeSharedBarcodeDialog(
      initialBarcode = query.takeIf { it.all(Char::isLetterOrDigit) && it.length >= 6 }.orEmpty(),
      defaultLanguage = activeLanguage,
      onDismiss = { showContributeDialog = false },
      onSubmit = { input ->
        onContribute(input)
        showContributeDialog = false
      },
    )
  }

  regionalEntry?.let { entry ->
    AddRegionalNameDialog(
      entry = entry,
      initialLanguage = activeLanguage,
      onDismiss = { regionalEntry = null },
      onSave = { lang, name ->
        onAddRegionalName(entry.id, lang, name)
        regionalEntry = null
      },
    )
  }

  adoptingEntry?.let { entry ->
    AdoptToPrivateCatalogDialog(
      entry = entry,
      onDismiss = { adoptingEntry = null },
      onConfirm = { sku, cost, sell, stock ->
        onAdoptToPrivateShop(entry, sku, cost, sell, stock)
        adoptingEntry = null
      },
    )
  }
}

@Composable
private fun SharedCatalogEntryCard(
  entry: SharedBarcodeCatalogEntity,
  onApprove: () -> Unit,
  onReject: () -> Unit,
  onOpenRegionalDialog: () -> Unit,
  onOpenAdoptDialog: () -> Unit,
) {
  val regionalMap = remember(entry.regionalNamesJson) {
    SharedBarcodeNetworkRepository.parseRegionalNames(entry.regionalNamesJson)
  }
  val isVerified = entry.status == SharedCatalogStatus.VERIFIED.name
  val isPending = entry.status == SharedCatalogStatus.PENDING_MODERATION.name

  OskhetriCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("${entry.brand} • ${entry.productName}", style = MaterialTheme.typography.titleMedium)
        Text(
          "EAN: ${entry.barcode} • ${entry.packSize} (${entry.variantLabel}) • ${entry.category}",
          style = MaterialTheme.typography.bodySmall,
          color = OskhetriColors.NeutralGrey,
        )
      }
      OskhetriStatusBadge(
        text = "${entry.status.replace('_', ' ')} v${entry.catalogVersion}",
        highlighted = isVerified,
      )
    }
    Spacer(Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        "MRP Reference: ${formatInr(entry.mrpPaise)}",
        style = MaterialTheme.typography.titleSmall,
        color = OskhetriColors.Emerald,
      )
      if (entry.cachedOffline) {
        Text("Cached Offline", style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
      }
    }
    if (regionalMap.isNotEmpty()) {
      Spacer(Modifier.height(6.dp))
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = regionalMap.entries.joinToString(" • ") { "${it.key.displayName}: ${it.value}" },
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(8.dp),
        )
      }
    }
    if (entry.moderationNotes.isNotBlank()) {
      Spacer(Modifier.height(4.dp))
      Text(entry.moderationNotes, style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
    }
    Spacer(Modifier.height(10.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      if (isPending) {
        OskhetriButton(
          text = "Verify",
          onClick = onApprove,
          leadingIcon = Icons.Outlined.CheckCircleOutline,
          modifier = Modifier.weight(1f),
          testTag = "verify_shared_${entry.barcode}",
        )
        OskhetriButton(
          text = "Reject",
          onClick = onReject,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
      } else if (isVerified) {
        OskhetriButton(
          text = "Import Private SKU",
          onClick = onOpenAdoptDialog,
          leadingIcon = Icons.Outlined.Download,
          modifier = Modifier.weight(1f),
          testTag = "adopt_shared_${entry.barcode}",
        )
      }
      OskhetriButton(
        text = "Regional Name",
        onClick = onOpenRegionalDialog,
        leadingIcon = Icons.Outlined.Translate,
        variant = OskhetriButtonVariant.OUTLINE,
      )
    }
  }
}

@Composable
private fun ContributeSharedBarcodeDialog(
  initialBarcode: String,
  defaultLanguage: AppLanguage,
  onDismiss: () -> Unit,
  onSubmit: (SharedCatalogContributionInput) -> Unit,
) {
  var barcode by remember { mutableStateOf(initialBarcode) }
  var productName by remember { mutableStateOf("") }
  var brand by remember { mutableStateOf("") }
  var category by remember { mutableStateOf("Staples") }
  var packSize by remember { mutableStateOf("1kg") }
  var variantLabel by remember { mutableStateOf("Classic") }
  var unit by remember { mutableStateOf("pcs") }
  var mrpRupees by remember { mutableStateOf("") }
  var regionalLang by remember { mutableStateOf(if (defaultLanguage == AppLanguage.EN) AppLanguage.HI else defaultLanguage) }
  var regionalName by remember { mutableStateOf("") }

  OskhetriDialog(
    title = "Contribute to Shared Catalog",
    onDismiss = onDismiss,
    confirmLabel = "Submit for Moderation",
    onConfirm = {
      val mrpPaise = KiranaMoney.parseRupeesToPaise(mrpRupees) ?: 0L
      val regMap = if (regionalName.isNotBlank()) mapOf(regionalLang to regionalName) else emptyMap()
      onSubmit(
        SharedCatalogContributionInput(
          barcode = barcode,
          productName = productName,
          brand = brand,
          category = category,
          packSize = packSize,
          variantLabel = variantLabel,
          unit = unit,
          mrpPaise = mrpPaise,
          regionalNames = regMap,
        ),
      )
    },
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OskhetriNotificationBanner(
        message = "Public metadata only: purchase cost, margin & stock are excluded.",
        tone = NoticeTone.INFO,
      )
      OskhetriTextField(value = barcode, onValueChange = { barcode = it }, label = "EAN / UPC Barcode", testTag = "contribute_barcode_input")
      OskhetriTextField(value = brand, onValueChange = { brand = it }, label = "Brand", testTag = "contribute_brand_input")
      OskhetriTextField(value = productName, onValueChange = { productName = it }, label = "Product Name", testTag = "contribute_name_input")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = packSize, onValueChange = { packSize = it }, label = "Pack Size (e.g. 500g)") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = variantLabel, onValueChange = { variantLabel = it }, label = "Variant") }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = category, onValueChange = { category = it }, label = "Category") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = unit, onValueChange = { unit = it }, label = "Unit") }
      }
      OskhetriTextField(
        value = mrpRupees,
        onValueChange = { mrpRupees = it },
        label = "MRP Reference (₹)",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        testTag = "contribute_mrp_input",
      )
      Text("Optional Regional Name", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(AppLanguage.entries.filter { it != AppLanguage.EN }) { lang ->
          FilterChip(
            selected = regionalLang == lang,
            onClick = { regionalLang = lang },
            label = { Text(lang.displayName) },
          )
        }
      }
      OskhetriTextField(
        value = regionalName,
        onValueChange = { regionalName = it },
        label = "Product Name in ${regionalLang.englishName}",
      )
    }
  }
}

@Composable
private fun AddRegionalNameDialog(
  entry: SharedBarcodeCatalogEntity,
  initialLanguage: AppLanguage,
  onDismiss: () -> Unit,
  onSave: (AppLanguage, String) -> Unit,
) {
  var selectedLang by remember { mutableStateOf(if (initialLanguage == AppLanguage.EN) AppLanguage.HI else initialLanguage) }
  var localizedText by remember { mutableStateOf("") }

  OskhetriDialog(
    title = "Add Regional Name (${entry.productName})",
    onDismiss = onDismiss,
    confirmLabel = "Save Translation",
    onConfirm = { onSave(selectedLang, localizedText) },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(AppLanguage.entries) { lang ->
          FilterChip(
            selected = selectedLang == lang,
            onClick = { selectedLang = lang },
            label = { Text(lang.displayName) },
          )
        }
      }
      OskhetriTextField(
        value = localizedText,
        onValueChange = { localizedText = it },
        label = "Name in ${selectedLang.englishName} (${selectedLang.displayName})",
      )
    }
  }
}

@Composable
private fun AdoptToPrivateCatalogDialog(
  entry: SharedBarcodeCatalogEntity,
  onDismiss: () -> Unit,
  onConfirm: (sku: String, cost: String, sell: String, stock: String) -> Unit,
) {
  val mrpStr = (entry.mrpPaise / 100.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
  var sku by remember { mutableStateOf("SH-${entry.barcode.takeLast(6)}") }
  var purchaseCost by remember { mutableStateOf("") }
  var sellingPrice by remember { mutableStateOf(mrpStr) }
  var openingStock by remember { mutableStateOf("0") }

  OskhetriDialog(
    title = "Import to Private Store Catalog",
    onDismiss = onDismiss,
    confirmLabel = "Save Private Product",
    onConfirm = { onConfirm(sku, purchaseCost, sellingPrice, openingStock) },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      OskhetriNotificationBanner(
        message = "Enter your store's private cost, selling price & opening stock. These remain private to your shop.",
        tone = NoticeTone.INFO,
      )
      Text("${entry.brand} ${entry.productName} (${entry.packSize}) • MRP ${formatInr(entry.mrpPaise)}", style = MaterialTheme.typography.titleSmall)
      OskhetriTextField(value = sku, onValueChange = { sku = it }, label = "Private Store SKU")
      OskhetriTextField(
        value = purchaseCost,
        onValueChange = { purchaseCost = it },
        label = "Private Purchase Cost (₹)",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
      OskhetriTextField(
        value = sellingPrice,
        onValueChange = { sellingPrice = it },
        label = "Private Selling Price (₹)",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
      OskhetriTextField(
        value = openingStock,
        onValueChange = { openingStock = it },
        label = "Opening Stock (${entry.unit})",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
    }
  }
}
