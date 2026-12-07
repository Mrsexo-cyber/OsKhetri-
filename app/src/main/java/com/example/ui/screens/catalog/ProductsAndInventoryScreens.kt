package com.example.ui.screens.catalog

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.i18n.KiranaTransliterator
import com.example.core.media.ProductImageStorage
import com.example.core.money.KiranaMoney
import com.example.data.local.ProductEntity
import com.example.data.local.ProductVariantEntity
import com.example.data.local.StockMovementType
import com.example.data.repository.InventoryInsightsSummary
import com.example.ui.components.CameraBarcodeScannerDialog
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriSearchBar
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.formatInr
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData
import java.io.File

private const val DAY_MS = 24L * 60L * 60L * 1000L

@Composable
fun ProductsScreen(
  workspaceData: TenantWorkspaceData,
  onSaveProductRich: (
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
    existingId: String?,
  ) -> Unit,
  onSaveVariant: (
    productId: String,
    variantName: String,
    packSize: String,
    skuSuffix: String,
    barcode: String,
    costRupees: String,
    mrpRupees: String,
    sellRupees: String,
    stockQty: String,
  ) -> Unit,
  onDeleteProduct: (String) -> Unit,
  onShowNotice: (String, NoticeTone) -> Unit,
) {
  var query by rememberSaveable { mutableStateOf("") }
  var selectedCategory by rememberSaveable { mutableStateOf("ALL") }
  var showDialog by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<ProductEntity?>(null) }

  val categories = remember(workspaceData.products) {
    listOf("ALL") + workspaceData.products.map { it.category }.distinct().sorted()
  }
  val filtered = remember(workspaceData.products, query, selectedCategory) {
    workspaceData.products
      .filter { selectedCategory == "ALL" || it.category.equals(selectedCategory, ignoreCase = true) }
      .filter {
        KiranaTransliterator.matchesRegionalQuery(query, it.name, it.sku, it.barcode, it.brand, it.category)
      }
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text("Products Catalog", style = MaterialTheme.typography.titleLarge)
        Text(
          "${workspaceData.products.size} SKUs • ${workspaceData.variants.size} pack variants",
          style = MaterialTheme.typography.bodySmall,
          color = OskhetriColors.NeutralGrey,
        )
      }
      OskhetriButton(
        text = "Add Product",
        onClick = {
          editing = null
          showDialog = true
        },
        leadingIcon = Icons.Outlined.Add,
        testTag = "add_product_button",
      )
    }

    OskhetriSearchBar(query = query, onQueryChange = { query = it }, placeholder = "Search SKU, barcode, brand, or product name")

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(categories) { cat ->
        FilterChip(
          selected = selectedCategory == cat,
          onClick = { selectedCategory = cat },
          label = { Text(cat) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = OskhetriColors.EmeraldSubtle,
            selectedLabelColor = OskhetriColors.Emerald,
          ),
        )
      }
    }

    if (filtered.isEmpty()) {
      OskhetriEmptyState(
        title = "No products in catalog",
        subtitle = "Add SKUs with purchase cost, MRP, GST, pack variants, barcode, and product photos.",
        icon = Icons.Outlined.ShoppingBag,
        actionLabel = "Add First Product",
        onAction = {
          editing = null
          showDialog = true
        },
      )
    } else {
      filtered.forEach { prod ->
        val prodVariants = workspaceData.variants.filter { it.productId == prod.id }
        OskhetriCard(
          onClick = {
            editing = prod
            showDialog = true
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (prod.imageUri.isNotBlank()) {
              AsyncImage(
                model = File(prod.imageUri),
                contentDescription = "${prod.name} image",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(52.dp).clip(MaterialTheme.shapes.small),
              )
            } else {
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(52.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.Outlined.ShoppingBag, contentDescription = null, tint = OskhetriColors.NeutralGrey)
                }
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(prod.name, style = MaterialTheme.typography.titleMedium)
                if (prod.isQuickShortcut) OskhetriStatusBadge(text = "POS QUICK", highlighted = true)
              }
              Text(
                buildString {
                  append(prod.sku)
                  if (prod.brand.isNotBlank()) append(" • ${prod.brand}")
                  if (prod.packSize.isNotBlank()) append(" • ${prod.packSize}")
                  append(" • Cost ${formatInr(prod.purchaseCostPaise)} -> Sell ${formatInr(prod.sellingPricePaise)}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
              Text(
                "Stock: ${prod.stockQty} ${prod.unit} • GST ${prod.gstBps / 100}% • ${prodVariants.size} variant(s)",
                style = MaterialTheme.typography.labelSmall,
                color = OskhetriColors.NeutralGrey,
              )
            }
          }
        }
      }
    }
  }

  if (showDialog) {
    RichProductEditorDialog(
      existing = editing,
      variants = editing?.let { ed -> workspaceData.variants.filter { it.productId == ed.id } }.orEmpty(),
      onDismiss = { showDialog = false },
      onSave = { sku, barcode, name, category, brand, packSize, unit, cost, mrp, sell, gst, hsn, inclusive, imgUri, quick, stock, reorder, batchNo, expiry ->
        onSaveProductRich(sku, barcode, name, category, brand, packSize, unit, cost, mrp, sell, gst, hsn, inclusive, imgUri, quick, stock, reorder, batchNo, expiry, editing?.id)
        showDialog = false
      },
      onAddVariant = { productId, vName, pSize, suffix, vBarcode, vCost, vMrp, vSell, vStock ->
        onSaveVariant(productId, vName, pSize, suffix, vBarcode, vCost, vMrp, vSell, vStock)
      },
      onDelete = editing?.let { prod ->
        {
          onDeleteProduct(prod.id)
          showDialog = false
        }
      },
      onShowNotice = onShowNotice,
    )
  }
}

@Composable
private fun RichProductEditorDialog(
  existing: ProductEntity?,
  variants: List<ProductVariantEntity>,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, String, String, String, String, String, String, String, String, Boolean, String, Boolean, String, String, String, Long?) -> Unit,
  onAddVariant: (String, String, String, String, String, String, String, String, String) -> Unit,
  onDelete: (() -> Unit)?,
  onShowNotice: (String, NoticeTone) -> Unit,
) {
  val context = LocalContext.current
  var name by remember { mutableStateOf(existing?.name ?: "") }
  var sku by remember { mutableStateOf(existing?.sku ?: "") }
  var barcode by remember { mutableStateOf(existing?.barcode ?: "") }
  var category by remember { mutableStateOf(existing?.category ?: "Staples") }
  var brand by remember { mutableStateOf(existing?.brand ?: "") }
  var packSize by remember { mutableStateOf(existing?.packSize ?: "") }
  var unit by remember { mutableStateOf(existing?.unit ?: "kg") }
  var cost by remember { mutableStateOf(existing?.let { (it.purchaseCostPaise / 100.0).toString() } ?: "80") }
  var mrp by remember { mutableStateOf(existing?.let { (it.mrpPaise / 100.0).toString() } ?: "100") }
  var selling by remember { mutableStateOf(existing?.let { (it.sellingPricePaise / 100.0).toString() } ?: "95") }
  var gst by remember { mutableStateOf(existing?.let { (it.gstBps / 100.0).toString() } ?: "5") }
  var hsn by remember { mutableStateOf(existing?.hsnCode ?: "") }
  var taxInclusive by remember { mutableStateOf(existing?.isTaxInclusive ?: true) }
  var imageUri by remember { mutableStateOf(existing?.imageUri ?: "") }
  var quickShortcut by remember { mutableStateOf(existing?.isQuickShortcut ?: false) }
  var stock by remember { mutableStateOf(existing?.stockQty?.toString() ?: "20") }
  var reorder by remember { mutableStateOf(existing?.reorderLevel?.toString() ?: "5") }
  var batchNo by remember { mutableStateOf("") }
  var expiryDays by remember { mutableStateOf<Int?>(180) }

  var showScanner by remember { mutableStateOf(false) }
  var showVariantDialog by remember { mutableStateOf(false) }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      val savedPath = ProductImageStorage.copyPickedImageToInternal(context, uri).getOrNull()
      if (savedPath != null) {
        imageUri = savedPath
        onShowNotice("Product photo attached.", NoticeTone.SUCCESS)
      } else {
        onShowNotice("Could not save selected image.", NoticeTone.ERROR)
      }
    }
  }

  OskhetriDialog(
    title = if (existing == null) "Add Kirana Product" else "Edit ${existing.name}",
    onDismiss = onDismiss,
    confirmLabel = "Save Product",
    onConfirm = {
      val exp = expiryDays?.let { System.currentTimeMillis() + it * DAY_MS }
      onSave(sku, barcode, name, category, brand, packSize, unit, cost, mrp, selling, gst, hsn, taxInclusive, imageUri, quickShortcut, stock, reorder, batchNo, exp)
    },
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (imageUri.isNotBlank()) {
          AsyncImage(
            model = File(imageUri),
            contentDescription = "Selected product photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.small),
          )
        }
        OskhetriButton(
          text = if (imageUri.isBlank()) "Pick Product Photo" else "Change Photo",
          onClick = {
            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          },
          variant = OskhetriButtonVariant.OUTLINE,
          leadingIcon = Icons.Outlined.Image,
          modifier = Modifier.weight(1f),
        )
      }

      OskhetriTextField(value = name, onValueChange = { name = it }, label = "Product Name", testTag = "product_name_input")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = sku, onValueChange = { sku = it }, label = "SKU", placeholder = "ATTA-5KG", testTag = "product_sku_input")
        }
        Box(Modifier.weight(1f)) {
          OskhetriTextField(
            value = barcode,
            onValueChange = { barcode = it },
            label = "Barcode",
            trailingContent = {
              IconButton(onClick = { showScanner = true }) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan barcode")
              }
            },
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = category, onValueChange = { category = it }, label = "Category") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = brand, onValueChange = { brand = it }, label = "Brand") }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = packSize, onValueChange = { packSize = it }, label = "Pack Size", placeholder = "1 kg / 500 g") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = unit, onValueChange = { unit = it }, label = "Unit (kg/L/pcs)") }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = cost, onValueChange = { cost = it }, label = "Purchase Cost (₹)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = mrp, onValueChange = { mrp = it }, label = "MRP (₹)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = selling, onValueChange = { selling = it }, label = "Selling (₹)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = gst, onValueChange = { gst = it }, label = "GST %", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = hsn, onValueChange = { hsn = it }, label = "HSN Code") }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = stock, onValueChange = { stock = it }, label = "Opening / Stock Qty", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = reorder, onValueChange = { reorder = it }, label = "Reorder Level", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
      }
      if (existing == null) {
        OskhetriTextField(value = batchNo, onValueChange = { batchNo = it }, label = "Opening Batch # (optional)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(30 to "30d", 180 to "6m", 365 to "1y", null to "None").forEach { (days, lbl) ->
            FilterChip(selected = expiryDays == days, onClick = { expiryDays = days }, label = { Text("Exp $lbl") })
          }
        }
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Price includes GST (Inclusive)", style = MaterialTheme.typography.bodySmall)
        Switch(checked = taxInclusive, onCheckedChange = { taxInclusive = it })
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Pin to POS Quick Shortcuts", style = MaterialTheme.typography.bodySmall)
        Switch(checked = quickShortcut, onCheckedChange = { quickShortcut = it })
      }

      if (existing != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Variants (${variants.size})", style = MaterialTheme.typography.titleSmall)
          OskhetriButton(
            text = "+ Variant",
            onClick = { showVariantDialog = true },
            variant = OskhetriButtonVariant.OUTLINE,
          )
        }
        variants.forEach { v ->
          Text(
            "${v.variantName} (${v.packSize}) • ${formatInr(v.sellingPricePaise)} • Stock ${KiranaMoney.formatMilli(v.stockMilli, existing.unit)}",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
      }

      if (onDelete != null) {
        OskhetriButton(
          text = "Delete Product",
          onClick = onDelete,
          variant = OskhetriButtonVariant.OUTLINE,
          leadingIcon = Icons.Outlined.DeleteOutline,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }

  if (showScanner) {
    CameraBarcodeScannerDialog(
      title = "Scan Barcode for Product",
      onBarcodeDetected = { barcode = it },
      onDismiss = { showScanner = false },
    )
  }

  if (showVariantDialog && existing != null) {
    var vName by remember { mutableStateOf("") }
    var pSize by remember { mutableStateOf("500g") }
    var vBarcode by remember { mutableStateOf("") }
    var vCost by remember { mutableStateOf((existing.purchaseCostPaise / 100.0).toString()) }
    var vMrp by remember { mutableStateOf((existing.mrpPaise / 100.0).toString()) }
    var vSell by remember { mutableStateOf((existing.sellingPricePaise / 100.0).toString()) }
    var vStock by remember { mutableStateOf("10") }

    OskhetriDialog(
      title = "Add Pack Variant for ${existing.name}",
      onDismiss = { showVariantDialog = false },
      confirmLabel = "Add Variant",
      onConfirm = {
        onAddVariant(existing.id, vName.ifBlank { pSize }, pSize, pSize, vBarcode, vCost, vMrp, vSell, vStock)
        showVariantDialog = false
      },
    ) {
      OskhetriTextField(value = vName, onValueChange = { vName = it }, label = "Variant Name", placeholder = "Small Pack 500g")
      OskhetriTextField(value = pSize, onValueChange = { pSize = it }, label = "Pack Size")
      OskhetriTextField(value = vBarcode, onValueChange = { vBarcode = it }, label = "Variant Barcode (optional)")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = vCost, onValueChange = { vCost = it }, label = "Cost (₹)") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = vMrp, onValueChange = { vMrp = it }, label = "MRP (₹)") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = vSell, onValueChange = { vSell = it }, label = "Sell (₹)") }
      }
      OskhetriTextField(value = vStock, onValueChange = { vStock = it }, label = "Variant Stock Qty")
    }
  }
}

@Composable
fun InventoryScreen(
  workspaceData: TenantWorkspaceData,
  insights: InventoryInsightsSummary,
  onAdjustStock: (
    productId: String,
    movementType: StockMovementType,
    qtyInput: String,
    reason: String,
    batchNumber: String,
    expiryDateMillis: Long?,
  ) -> Unit,
  onTransferStock: (toShopId: String, productId: String, qtyInput: String, notes: String) -> Unit,
  onNavigateToProducts: () -> Unit,
  onNavigateToPurchases: () -> Unit,
) {
  var activeTab by rememberSaveable { mutableStateOf("STOCK") }
  var lowStockOnly by rememberSaveable { mutableStateOf(false) }
  var query by rememberSaveable { mutableStateOf("") }
  var adjustingProduct by remember { mutableStateOf<ProductEntity?>(null) }

  val items = remember(workspaceData.products, lowStockOnly, query) {
    workspaceData.products
      .filter { !lowStockOnly || it.stockQty <= it.reorderLevel }
      .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) || it.sku.contains(query, ignoreCase = true) }
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(
        listOf(
          "STOCK" to "Stock & Reorder",
          "BATCHES" to "Batches (${workspaceData.batches.size})",
          "MOVES" to "Movements (${workspaceData.movements.size})",
          "INSIGHTS" to "Valuation & Velocity",
          "TRANSFER" to "Transfers (${workspaceData.transfers.size})",
        ),
      ) { (key, lbl) ->
        FilterChip(
          selected = activeTab == key,
          onClick = { activeTab = key },
          label = { Text(lbl) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = OskhetriColors.EmeraldSubtle,
            selectedLabelColor = OskhetriColors.Emerald,
          ),
        )
      }
    }

    when (activeTab) {
      "STOCK" -> {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = !lowStockOnly,
            onClick = { lowStockOnly = false },
            label = { Text("All (${workspaceData.products.size})") },
          )
          FilterChip(
            selected = lowStockOnly,
            onClick = { lowStockOnly = true },
            label = { Text("Low Stock (${insights.lowStockProducts.size})") },
          )
        }
        OskhetriSearchBar(query = query, onQueryChange = { query = it }, placeholder = "Filter inventory by name or SKU")

        if (insights.reorderSuggestions.isNotEmpty()) {
          OskhetriCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Reorder Suggestions (${insights.reorderSuggestions.size})", style = MaterialTheme.typography.titleMedium)
              OskhetriButton(text = "Create PO", onClick = onNavigateToPurchases, variant = OskhetriButtonVariant.OUTLINE)
            }
            Spacer(Modifier.height(6.dp))
            insights.reorderSuggestions.take(4).forEach { s ->
              Text(
                "${s.product.name}: On hand ${s.product.stockQty} -> Order +${KiranaMoney.formatMilli(s.suggestedQtyMilli, s.product.unit)} (Est. ${formatInr(s.estimatedCostPaise)})",
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
            }
          }
        }

        if (items.isEmpty()) {
          OskhetriEmptyState(
            title = "No matching inventory items",
            subtitle = "Add products to track stock levels, batches, damage write-offs, and valuation.",
            icon = Icons.Outlined.Inventory2,
            actionLabel = "Open Products",
            onAction = onNavigateToProducts,
          )
        } else {
          items.forEach { prod ->
            val isLow = prod.stockQty <= prod.reorderLevel
            OskhetriCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(Modifier.weight(1f)) {
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(prod.name, style = MaterialTheme.typography.titleMedium)
                    OskhetriStatusBadge(text = if (isLow) "LOW STOCK" else "HEALTHY", highlighted = !isLow)
                  }
                  Text(
                    "${prod.stockQty} ${prod.unit} on hand (Reorder <= ${prod.reorderLevel}) • Cost Value ${formatInr(KiranaMoney.lineGrossPaise(prod.purchaseCostPaise, KiranaMoney.doubleToMilli(prod.stockQty)))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = OskhetriColors.NeutralGrey,
                  )
                }
                OskhetriButton(
                  text = "Adjust",
                  onClick = { adjustingProduct = prod },
                  variant = OskhetriButtonVariant.OUTLINE,
                  leadingIcon = Icons.Outlined.SwapVert,
                )
              }
            }
          }
        }
      }
      "BATCHES" -> BatchesAndExpiryTab(workspaceData.batches, workspaceData.products, insights)
      "MOVES" -> MovementsTraceTab(workspaceData.movements)
      "INSIGHTS" -> ValuationAndVelocityTab(insights)
      "TRANSFER" -> StoreTransfersTab(
        activeShopId = workspaceData.activeShop?.id,
        memberships = workspaceData.memberships,
        products = workspaceData.products,
        transfers = workspaceData.transfers,
        onTransferStock = onTransferStock,
      )
    }
  }

  adjustingProduct?.let { prod ->
    var moveType by remember { mutableStateOf(StockMovementType.ADJUSTMENT_IN) }
    var qtyInput by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("") }
    var batchNo by remember { mutableStateOf("") }

    OskhetriDialog(
      title = "Stock Adjustment — ${prod.name}",
      onDismiss = { adjustingProduct = null },
      confirmLabel = "Apply Stock Change",
      onConfirm = {
        onAdjustStock(prod.id, moveType, qtyInput, reason.ifBlank { moveType.label }, batchNo, null)
        adjustingProduct = null
      },
    ) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(
          listOf(
            StockMovementType.ADJUSTMENT_IN,
            StockMovementType.ADJUSTMENT_OUT,
            StockMovementType.DAMAGED_OUT,
            StockMovementType.EXPIRED_OUT,
            StockMovementType.OPENING,
          ),
        ) { t ->
          FilterChip(selected = moveType == t, onClick = { moveType = t }, label = { Text(t.label) })
        }
      }
      OskhetriTextField(
        value = qtyInput,
        onValueChange = { qtyInput = it },
        label = "Quantity (${prod.unit})",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        testTag = "inventory_adjust_qty_input",
      )
      if (moveType.isInbound) {
        OskhetriTextField(value = batchNo, onValueChange = { batchNo = it }, label = "Batch Number (optional)")
      }
      OskhetriTextField(value = reason, onValueChange = { reason = it }, label = "Audit Reason (Damaged / Physical Count / Opening)")
    }
  }
}
