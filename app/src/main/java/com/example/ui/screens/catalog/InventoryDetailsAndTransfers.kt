package com.example.ui.screens.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.example.core.money.KiranaMoney
import com.example.data.local.ProductEntity
import com.example.data.local.ShopMembershipView
import com.example.data.local.StockBatchEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockTransferEntity
import com.example.data.repository.InventoryInsightsSummary
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDataTable
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriMetricTile
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.TableColumn
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors

@Composable
fun BatchesAndExpiryTab(
  batches: List<StockBatchEntity>,
  products: List<ProductEntity>,
  insights: InventoryInsightsSummary,
) {
  val productNames = remember(products) { products.associate { it.id to it.name } }
  val productUnits = remember(products) { products.associate { it.id to it.unit } }
  val now = System.currentTimeMillis()

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (insights.expiredBatches.isNotEmpty()) {
      OskhetriNotificationBanner(
        message = "${insights.expiredBatches.size} batch(es) have expired stock! Write off via Stock Adjustment -> Expired Stock.",
        tone = NoticeTone.ERROR,
      )
    }
    if (insights.expiringSoonBatches.isNotEmpty()) {
      OskhetriNotificationBanner(
        message = "${insights.expiringSoonBatches.size} batch(es) expire within 30 days. POS automatically deducts FEFO (earliest expiry first).",
        tone = NoticeTone.WARNING,
      )
    }

    if (batches.isEmpty()) {
      OskhetriEmptyState(
        title = "No tracked batches yet",
        subtitle = "Batches are created automatically on opening stock, stock intake, and purchase receiving.",
        icon = Icons.Outlined.Inventory2,
      )
    } else {
      OskhetriDataTable(
        columns = listOf(
          TableColumn("Product / Batch", 1.5f),
          TableColumn("Remaining", 1f),
          TableColumn("Cost", 0.9f),
          TableColumn("Expiry", 1f),
        ),
        rows = batches,
        rowCells = { b ->
          val pName = productNames[b.productId] ?: "SKU"
          val unit = productUnits[b.productId] ?: "pcs"
          val exp = when {
            b.expiryDateMillis == null -> "No expiry"
            b.expiryDateMillis < now -> "EXPIRED"
            else -> formatTimestamp(b.expiryDateMillis)
          }
          listOf(
            "$pName (${b.batchNumber})",
            KiranaMoney.formatMilli(b.qtyRemainingMilli, unit),
            formatInr(b.purchaseCostPaise),
            exp,
          )
        },
      )
    }
  }
}

@Composable
fun MovementsTraceTab(movements: List<StockMovementEntity>) {
  if (movements.isEmpty()) {
    OskhetriEmptyState(
      title = "No stock movements recorded",
      subtitle = "Every sale, return, purchase, adjustment, damage write-off, and transfer is traced here.",
      icon = Icons.Outlined.Inventory2,
    )
  } else {
    OskhetriDataTable(
      columns = listOf(
        TableColumn("Item", 1.4f),
        TableColumn("Type", 1.1f),
        TableColumn("Delta", 0.8f),
        TableColumn("After", 0.8f),
      ),
      rows = movements,
      rowCells = { m ->
        val sign = if (m.deltaMilli >= 0) "+" else ""
        listOf(
          "${m.productName} • ${m.reason}",
          m.movementType,
          "$sign${KiranaMoney.formatMilli(m.deltaMilli, "")}",
          KiranaMoney.formatMilli(m.balanceAfterMilli, ""),
        )
      },
    )
  }
}

@Composable
fun ValuationAndVelocityTab(insights: InventoryInsightsSummary) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile(
        label = "COST VALUATION",
        value = formatInr(insights.costValuationPaise),
        caption = "At purchase cost",
        icon = Icons.Outlined.Analytics,
        modifier = Modifier.weight(1f),
      )
      OskhetriMetricTile(
        label = "RETAIL VALUATION",
        value = formatInr(insights.retailValuationPaise),
        caption = "Est. margin ${formatInr((insights.retailValuationPaise - insights.costValuationPaise).coerceAtLeast(0L))}",
        icon = Icons.Outlined.Storefront,
        modifier = Modifier.weight(1f),
        accent = true,
      )
    }

    OskhetriCard {
      Text("Fast-Moving SKUs", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(6.dp))
      if (insights.fastMovingProducts.isEmpty()) {
        Text("Complete POS bills to calculate SKU sales velocity.", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      } else {
        insights.fastMovingProducts.forEach { p ->
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(p.name, style = MaterialTheme.typography.bodyMedium)
            OskhetriStatusBadge(text = "Sold ${KiranaMoney.formatMilli(p.soldUnitsMilli, p.unit)}", highlighted = true)
          }
        }
      }
    }

    OskhetriCard {
      Text("Slow-Moving & Dead-Stock Report", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(6.dp))
      if (insights.deadStockProducts.isEmpty()) {
        Text("No dead stock flagged (all stocked SKUs sold in last 30 days).", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      } else {
        insights.deadStockProducts.forEach { p ->
          val tiedCost = KiranaMoney.lineGrossPaise(p.purchaseCostPaise, KiranaMoney.doubleToMilli(p.stockQty))
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(Modifier.weight(1f)) {
              Text(p.name, style = MaterialTheme.typography.bodyMedium)
              Text(
                "On hand: ${p.stockQty} ${p.unit} • Capital tied: ${formatInr(tiedCost)}",
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
            }
            OskhetriStatusBadge(text = "DEAD STOCK")
          }
        }
      }
    }
  }
}

@Composable
fun StoreTransfersTab(
  activeShopId: String?,
  memberships: List<ShopMembershipView>,
  products: List<ProductEntity>,
  transfers: List<StockTransferEntity>,
  onTransferStock: (toShopId: String, productId: String, qtyInput: String, notes: String) -> Unit,
) {
  val targetStores = remember(memberships, activeShopId) {
    memberships.filter { it.shopId != activeShopId && it.isActive }
  }
  var selectedTargetShopId by rememberSaveable { mutableStateOf(targetStores.firstOrNull()?.shopId.orEmpty()) }
  var selectedProductId by rememberSaveable { mutableStateOf(products.firstOrNull()?.id.orEmpty()) }
  var qtyText by rememberSaveable { mutableStateOf("5") }
  var notes by rememberSaveable { mutableStateOf("") }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (targetStores.isEmpty()) {
      OskhetriEmptyState(
        title = "Create a second store branch first",
        subtitle = "Open Multi-Store to add another Kirana branch before transferring inventory between stores.",
        icon = Icons.Outlined.LocalShipping,
      )
    } else if (products.isEmpty()) {
      OskhetriEmptyState(
        title = "No products available to transfer",
        subtitle = "Add products to this store first.",
        icon = Icons.Outlined.Inventory2,
      )
    } else {
      val effectiveTarget = selectedTargetShopId.ifEmpty { targetStores.first().shopId }
      val effectiveProd = selectedProductId.ifEmpty { products.first().id }
      OskhetriCard {
        Text("Inter-Store Stock Transfer", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text("Destination Store", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(targetStores, key = { it.shopId }) { s ->
            FilterChip(
              selected = effectiveTarget == s.shopId,
              onClick = { selectedTargetShopId = s.shopId },
              label = { Text("${s.shopName} (${s.shopCode})") },
            )
          }
        }
        Spacer(Modifier.height(8.dp))
        Text("Product to Transfer", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(products, key = { it.id }) { p ->
            FilterChip(
              selected = effectiveProd == p.id,
              onClick = { selectedProductId = p.id },
              label = { Text("${p.name} (${p.stockQty} ${p.unit})") },
            )
          }
        }
        Spacer(Modifier.height(8.dp))
        OskhetriTextField(
          value = qtyText,
          onValueChange = { qtyText = it },
          label = "Transfer Quantity",
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        Spacer(Modifier.height(8.dp))
        OskhetriTextField(value = notes, onValueChange = { notes = it }, label = "Dispatch Note")
        Spacer(Modifier.height(10.dp))
        OskhetriButton(
          text = "Execute Inter-Store Transfer",
          onClick = {
            onTransferStock(effectiveTarget, effectiveProd, qtyText, notes)
            notes = ""
          },
          leadingIcon = Icons.Outlined.LocalShipping,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    if (transfers.isNotEmpty()) {
      OskhetriDataTable(
        columns = listOf(
          TableColumn("Ref", 1f),
          TableColumn("Route", 1.5f),
          TableColumn("Product", 1.2f),
          TableColumn("Qty", 0.8f),
        ),
        rows = transfers,
        rowCells = { t ->
          listOf(t.referenceNumber, "${t.fromShopName} -> ${t.toShopName}", t.productName, KiranaMoney.formatMilli(t.qtyMilli, ""))
        },
      )
    }
  }
}
