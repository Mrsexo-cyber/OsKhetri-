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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalOskhetriCopy
import com.example.core.money.KiranaMoney
import com.example.core.network.BackendSyncResult
import com.example.core.network.NetworkStockQuote
import com.example.data.local.GroupPoolStatus
import com.example.data.local.NetworkMerchantProfileEntity
import com.example.data.local.NetworkNodeType
import com.example.data.local.NetworkStockExchangeEntity
import com.example.data.local.StockExchangeStatus
import com.example.data.repository.AggregatedDemandItem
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
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun KiranaNetworkScreen(
  workspaceData: TenantWorkspaceData,
  isBackendConfigured: Boolean,
  aggregatedDemand: List<AggregatedDemandItem>,
  onUpdateOptIn: (
    discoverable: Boolean,
    shareStock: Boolean,
    radiusKm: Int,
    deliveryAvailable: Boolean,
    optInStockSummary: String,
  ) -> Unit,
  onSyncDirectory: suspend (city: String, state: String, radiusKm: Int) -> BackendSyncResult<List<NetworkMerchantProfileEntity>>,
  onSearchEmergencyStock: suspend (query: String, city: String) -> BackendSyncResult<List<NetworkStockQuote>>,
  onRequestExchange: (
    providerShopId: String,
    providerShopName: String,
    barcode: String,
    productName: String,
    unit: String,
    qtyInput: String,
    agreedCostRupees: String,
    deliveryMode: String,
  ) -> Unit,
  onRespondExchange: (exchangeId: String, approve: Boolean, etaNotes: String) -> Unit,
  onUpdateExchangeDelivery: (exchangeId: String, status: String, etaNotes: String) -> Unit,
  onSendMessage: (recipientShopId: String, recipientName: String, body: String, exchangeId: String?) -> Unit,
  onCreateGroupPool: (
    distributorName: String,
    productName: String,
    barcode: String,
    unit: String,
    targetQty: String,
    pledgeQty: String,
    unitPriceRupees: String,
  ) -> Unit,
  onPledgeGroupPool: (poolId: String, qtyInput: String) -> Unit,
  onShowNotice: (String, NoticeTone) -> Unit,
) {
  val copy = LocalOskhetriCopy.current
  val scope = rememberCoroutineScope()
  val shop = workspaceData.activeShop
  val activeShopId = shop?.id.orEmpty()

  var activeTab by rememberSaveable { mutableStateOf("DIRECTORY") }
  var nodeTypeFilter by rememberSaveable { mutableStateOf("ALL") }
  var discoverable by remember(shop?.id, shop?.networkDiscoverable) { mutableStateOf(shop?.networkDiscoverable ?: false) }
  var shareStock by remember(shop?.id, shop?.shareStockAvailability) { mutableStateOf(shop?.shareStockAvailability ?: false) }
  var deliveryAvail by remember(shop?.id, shop?.deliveryAvailable) { mutableStateOf(shop?.deliveryAvailable ?: false) }
  var radiusText by remember(shop?.id) { mutableStateOf((shop?.serviceRadiusKm ?: 5).toString()) }

  var emergencyQuery by rememberSaveable { mutableStateOf("") }
  var emergencyResults by remember { mutableStateOf<List<NetworkStockQuote>>(emptyList()) }
  var emergencyStatusMsg by remember { mutableStateOf<String?>(null) }

  var showExchangeDialog by remember { mutableStateOf(false) }
  var prefillProviderId by remember { mutableStateOf("") }
  var prefillProviderName by remember { mutableStateOf("") }
  var showPoolDialog by remember { mutableStateOf(false) }

  var messagePartnerId by remember { mutableStateOf("") }
  var messagePartnerName by remember { mutableStateOf("") }
  var messageBody by remember { mutableStateOf("") }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Opt-In Settings & Backend Honesty Banner
    OskhetriCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(copy.navKiranaNetwork, style = MaterialTheme.typography.titleLarge)
          Text(
            "Node: ${shop?.shopCode ?: "--"} • ${shop?.city ?: "--"}, ${shop?.state ?: "--"}",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
        OskhetriStatusBadge(
          text = if (isBackendConfigured) "SERVER LIVE" else "SERVER PENDING",
          highlighted = isBackendConfigured,
        )
      }
      Spacer(Modifier.height(8.dp))
      if (!isBackendConfigured) {
        OskhetriNotificationBanner(
          message = "Kirana Network server API is not configured yet. OSKHETRI never shows fake nearby merchants or fabricated stock availability.",
          tone = NoticeTone.WARNING,
        )
        Spacer(Modifier.height(8.dp))
      }

      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Opt-in to Nearby Merchant Discovery", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = discoverable, onCheckedChange = { discoverable = it })
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Share Opt-In Stock Availability", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = shareStock, enabled = discoverable, onCheckedChange = { shareStock = it })
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Local Delivery Coordination Available", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = deliveryAvail, onCheckedChange = { deliveryAvail = it })
      }
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
          OskhetriTextField(
            value = radiusText,
            onValueChange = { radiusText = it },
            label = "Radius (km)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          )
        }
        OskhetriButton(
          text = "Save Opt-In",
          onClick = {
            onUpdateOptIn(discoverable, shareStock, radiusText.toIntOrNull() ?: 5, deliveryAvail, "")
          },
          variant = OskhetriButtonVariant.OUTLINE,
          testTag = "kirana_network_save_optin",
        )
        OskhetriButton(
          text = "Sync Nodes",
          onClick = {
            scope.launch {
              when (val res = onSyncDirectory(shop?.city.orEmpty(), shop?.state.orEmpty(), radiusText.toIntOrNull() ?: 5)) {
                is BackendSyncResult.Success -> onShowNotice("Synced ${res.data.size} verified network nodes.", NoticeTone.SUCCESS)
                is BackendSyncResult.BackendNotConfigured -> onShowNotice(res.reason, NoticeTone.WARNING)
                is BackendSyncResult.Failure -> onShowNotice(res.message, NoticeTone.ERROR)
              }
            }
          },
          leadingIcon = Icons.Outlined.CloudSync,
          testTag = "kirana_network_sync_button",
        )
      }
    }

    // Sub-module Tabs
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      val tabs = listOf(
        "DIRECTORY" to "Directory & Suppliers",
        "EXCHANGE" to "Stock Exchange (${workspaceData.stockExchanges.size})",
        "GROUP_BUY" to "Group Pools & Demand",
        "MESSAGES" to "Messages (${workspaceData.networkMessages.size})",
      )
      items(tabs) { (key, label) ->
        FilterChip(
          selected = activeTab == key,
          onClick = { activeTab = key },
          label = { Text(label) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = OskhetriColors.EmeraldSubtle,
            selectedLabelColor = OskhetriColors.Emerald,
          ),
        )
      }
    }

    when (activeTab) {
      "DIRECTORY" -> {
        // Emergency Stock Finder
        OskhetriCard {
          Text("Emergency Stock Finder", style = MaterialTheme.typography.titleMedium)
          Spacer(Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
              OskhetriSearchBar(
                query = emergencyQuery,
                onQueryChange = { emergencyQuery = it },
                placeholder = "Urgent item or barcode needed...",
                testTag = "emergency_stock_query",
              )
            }
            OskhetriButton(
              text = "Find",
              onClick = {
                scope.launch {
                  when (val res = onSearchEmergencyStock(emergencyQuery, shop?.city.orEmpty())) {
                    is BackendSyncResult.Success -> {
                      emergencyResults = res.data
                      emergencyStatusMsg = if (res.data.isEmpty()) "No participating stores report stock for '$emergencyQuery'." else null
                    }
                    is BackendSyncResult.BackendNotConfigured -> {
                      emergencyResults = emptyList()
                      emergencyStatusMsg = res.reason
                    }
                    is BackendSyncResult.Failure -> {
                      emergencyResults = emptyList()
                      emergencyStatusMsg = res.message
                    }
                  }
                }
              },
              leadingIcon = Icons.Outlined.Search,
              testTag = "emergency_stock_find_button",
            )
          }
          emergencyStatusMsg?.let { msg ->
            Spacer(Modifier.height(8.dp))
            OskhetriNotificationBanner(message = msg, tone = NoticeTone.WARNING)
          }
          emergencyResults.forEach { quote ->
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column(Modifier.weight(1f)) {
                Text("${quote.businessName} (${quote.shopCode})", style = MaterialTheme.typography.titleSmall)
                Text(
                  "${quote.productSummary} • ${quote.city} • ${if (quote.deliverySupported) "Delivery available" else "Self pickup"}",
                  style = MaterialTheme.typography.bodySmall,
                  color = OskhetriColors.NeutralGrey,
                )
              }
              OskhetriButton(
                text = "Request",
                onClick = {
                  prefillProviderId = quote.merchantId
                  prefillProviderName = quote.businessName
                  showExchangeDialog = true
                },
                variant = OskhetriButtonVariant.OUTLINE,
              )
            }
          }
        }

        // Participating Merchants, Distributors & Wholesalers Directory
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val types = listOf("ALL" to "All Nodes") + NetworkNodeType.entries.map { it.name to it.label }
          items(types) { (key, lbl) ->
            FilterChip(
              selected = nodeTypeFilter == key,
              onClick = { nodeTypeFilter = key },
              label = { Text(lbl) },
            )
          }
        }

        val merchants = workspaceData.networkMerchants.filter {
          nodeTypeFilter == "ALL" || it.nodeType == nodeTypeFilter
        }
        if (merchants.isEmpty()) {
          OskhetriEmptyState(
            title = "No server-verified merchants cached",
            subtitle = "Connect the Kirana Network backend endpoint and tap Sync Nodes to discover nearby shops, distributors & wholesalers.",
            icon = Icons.Outlined.Storefront,
          )
        } else {
          merchants.forEach { node ->
            OskhetriCard {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                  Text(node.businessName, style = MaterialTheme.typography.titleMedium)
                  Text(
                    "${node.city}, ${node.state} • ${node.distanceKm?.let { String.format(Locale.US, "%.1f km", it) } ?: "Distance n/a"} • Rep ${String.format(Locale.US, "%.2f", node.reputationScoreBps / 100.0)}★ (${node.verifiedTxCount} verified)",
                    style = MaterialTheme.typography.bodySmall,
                    color = OskhetriColors.NeutralGrey,
                  )
                }
                OskhetriStatusBadge(text = node.nodeType.replace('_', ' '), highlighted = node.verifiedTxCount > 0)
              }
              if (node.optInStockSummary.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                  "Opt-in Stock: ${node.optInStockSummary}",
                  style = MaterialTheme.typography.bodySmall,
                )
              }
              Spacer(Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OskhetriButton(
                  text = "Request Exchange",
                  onClick = {
                    prefillProviderId = node.shopId ?: node.id
                    prefillProviderName = node.businessName
                    showExchangeDialog = true
                  },
                  variant = OskhetriButtonVariant.OUTLINE,
                  modifier = Modifier.weight(1f),
                )
                OskhetriButton(
                  text = "Message",
                  onClick = {
                    messagePartnerId = node.shopId ?: node.id
                    messagePartnerName = node.businessName
                    activeTab = "MESSAGES"
                  },
                  variant = OskhetriButtonVariant.OUTLINE,
                  leadingIcon = Icons.Outlined.Forum,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }

      "EXCHANGE" -> {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Dual-Consent Stock Exchanges", style = MaterialTheme.typography.titleMedium)
          OskhetriButton(
            text = "New Request",
            onClick = { showExchangeDialog = true },
            leadingIcon = Icons.Outlined.SwapHoriz,
            testTag = "new_exchange_request_button",
          )
        }
        OskhetriNotificationBanner(
          message = "Both the requesting store and providing store must explicitly approve before an exchange is marked completed.",
          tone = NoticeTone.INFO,
        )
        if (workspaceData.stockExchanges.isEmpty()) {
          OskhetriEmptyState(
            title = "No stock exchanges yet",
            subtitle = "Coordinate emergency stock transfers with verified partner stores or your other store branches.",
            icon = Icons.Outlined.SwapHoriz,
          )
        } else {
          workspaceData.stockExchanges.forEach { ex ->
            StockExchangeCard(
              ex = ex,
              actingShopId = activeShopId,
              onApprove = { eta -> onRespondExchange(ex.id, true, eta) },
              onReject = { onRespondExchange(ex.id, false, "") },
              onMarkDispatched = { eta -> onUpdateExchangeDelivery(ex.id, "DISPATCHED", eta) },
              onMarkDelivered = { onUpdateExchangeDelivery(ex.id, "DELIVERED", "Handover verified") },
            )
          }
        }
      }

      "GROUP_BUY" -> {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Group Purchasing Pools", style = MaterialTheme.typography.titleMedium)
          OskhetriButton(
            text = "Start Pool",
            onClick = { showPoolDialog = true },
            leadingIcon = Icons.Outlined.Add,
            testTag = "create_group_pool_button",
          )
        }
        if (workspaceData.groupPools.isEmpty()) {
          OskhetriEmptyState(
            title = "No open group buying pools",
            subtitle = "Pool wholesale case quantities with nearby stores to unlock distributor volume slabs.",
            icon = Icons.Outlined.Groups,
          )
        } else {
          workspaceData.groupPools.forEach { pool ->
            var pledgeInput by remember(pool.id) { mutableStateOf("5") }
            val pct = if (pool.targetQtyMilli > 0L) ((pool.pledgedQtyMilli * 100L) / pool.targetQtyMilli).coerceAtMost(100L) else 0L
            OskhetriCard {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                  Text("${pool.productName} (${pool.poolCode})", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "Distributor: ${pool.distributorName} • ${formatInr(pool.poolUnitPricePaise)}/${pool.unit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = OskhetriColors.NeutralGrey,
                  )
                }
                OskhetriStatusBadge(text = "${pool.status} ($pct%)", highlighted = pool.status == GroupPoolStatus.LOCKED_ORDERED.name)
              }
              Spacer(Modifier.height(6.dp))
              Text(
                "Pledged: ${KiranaMoney.formatMilli(pool.pledgedQtyMilli, pool.unit)} / ${KiranaMoney.formatMilli(pool.targetQtyMilli, pool.unit)} • City: ${pool.city}",
                style = MaterialTheme.typography.bodySmall,
              )
              if (pool.status == GroupPoolStatus.OPEN.name) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  Box(Modifier.weight(1f)) {
                    OskhetriTextField(
                      value = pledgeInput,
                      onValueChange = { pledgeInput = it },
                      label = "Pledge (${pool.unit})",
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                  }
                  OskhetriButton(
                    text = "Join Pool",
                    onClick = { onPledgeGroupPool(pool.id, pledgeInput) },
                  )
                }
              }
            }
          }
        }

        // Aggregated Demand Intelligence
        OskhetriCard {
          Text("Aggregated Demand Intelligence", style = MaterialTheme.typography.titleMedium)
          Text("Combines local low-stock reorder gaps with open group purchase demand.", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
          Spacer(Modifier.height(8.dp))
          if (aggregatedDemand.isEmpty()) {
            Text("All local items stocked above reorder levels.", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
          } else {
            aggregatedDemand.take(8).forEach { item ->
              Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(item.productName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(
                  "Local: ${KiranaMoney.formatMilli(item.localLowStockGapMilli, "u")} • Pool: ${KiranaMoney.formatMilli(item.activeGroupPoolDemandMilli, "u")}",
                  style = MaterialTheme.typography.labelSmall,
                  color = OskhetriColors.Emerald,
                )
              }
            }
          }
        }
      }

      "MESSAGES" -> {
        OskhetriCard {
          Text("Merchant Network Messaging", style = MaterialTheme.typography.titleMedium)
          Spacer(Modifier.height(8.dp))
          OskhetriTextField(value = messagePartnerId, onValueChange = { messagePartnerId = it }, label = "Recipient Store ID")
          Spacer(Modifier.height(6.dp))
          OskhetriTextField(value = messagePartnerName, onValueChange = { messagePartnerName = it }, label = "Recipient Store Name")
          Spacer(Modifier.height(6.dp))
          OskhetriTextField(value = messageBody, onValueChange = { messageBody = it }, label = "Message")
          Spacer(Modifier.height(8.dp))
          OskhetriButton(
            text = "Send Merchant Message",
            onClick = {
              onSendMessage(messagePartnerId, messagePartnerName.ifBlank { "Partner Store" }, messageBody, null)
              messageBody = ""
            },
            leadingIcon = Icons.Outlined.Forum,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        workspaceData.networkMessages.forEach { msg ->
          OskhetriCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("${msg.senderName} → ${msg.recipientName}", style = MaterialTheme.typography.titleSmall)
              Text(formatTimestamp(msg.createdAt), style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
            }
            Spacer(Modifier.height(4.dp))
            Text(msg.messageBody, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }
  }

  if (showExchangeDialog) {
    RequestExchangeDialog(
      defaultProviderId = prefillProviderId,
      defaultProviderName = prefillProviderName,
      otherOwnedBranches = workspaceData.memberships.filter { it.shopId != activeShopId },
      onDismiss = { showExchangeDialog = false },
      onConfirm = { pid, pname, barcode, prod, unit, qty, cost, delMode ->
        onRequestExchange(pid, pname, barcode, prod, unit, qty, cost, delMode)
        showExchangeDialog = false
      },
    )
  }

  if (showPoolDialog) {
    CreateGroupPoolDialog(
      onDismiss = { showPoolDialog = false },
      onConfirm = { dist, prod, bar, unit, target, pledge, price ->
        onCreateGroupPool(dist, prod, bar, unit, target, pledge, price)
        showPoolDialog = false
      },
    )
  }
}

@Composable
private fun StockExchangeCard(
  ex: NetworkStockExchangeEntity,
  actingShopId: String,
  onApprove: (String) -> Unit,
  onReject: () -> Unit,
  onMarkDispatched: (String) -> Unit,
  onMarkDelivered: () -> Unit,
) {
  var etaNotes by remember(ex.id) { mutableStateOf(ex.deliveryEtaNotes.ifBlank { "Pickup today by 6 PM" }) }
  val isRequester = actingShopId == ex.requesterShopId
  val isProvider = actingShopId == ex.providerShopId
  val needsCurrentShopApproval = (isRequester && !ex.requesterApproved) || (isProvider && !ex.providerApproved)
  val completed = ex.status == StockExchangeStatus.BOTH_APPROVED_COMPLETED.name

  OskhetriCard {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text("${ex.productName} • ${ex.referenceNumber}", style = MaterialTheme.typography.titleMedium)
        Text(
          "${ex.requesterShopName} ↔ ${ex.providerShopName}",
          style = MaterialTheme.typography.bodySmall,
          color = OskhetriColors.NeutralGrey,
        )
      }
      OskhetriStatusBadge(text = ex.status.replace('_', ' '), highlighted = completed)
    }
    Spacer(Modifier.height(6.dp))
    Text(
      "Qty: ${KiranaMoney.formatMilli(ex.qtyMilli, ex.unit)} @ ${formatInr(ex.agreedUnitCostPaise)}/${ex.unit} • Delivery: ${ex.deliveryMode} (${ex.deliveryStatus})",
      style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OskhetriStatusBadge(
        text = "Requester: ${if (ex.requesterApproved) "APPROVED" else "PENDING"}",
        highlighted = ex.requesterApproved,
      )
      OskhetriStatusBadge(
        text = "Provider: ${if (ex.providerApproved) "APPROVED" else "PENDING"}",
        highlighted = ex.providerApproved,
      )
    }
    if (needsCurrentShopApproval && ex.status != StockExchangeStatus.REJECTED.name) {
      Spacer(Modifier.height(8.dp))
      OskhetriTextField(value = etaNotes, onValueChange = { etaNotes = it }, label = "Handover / ETA Notes")
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = "Approve Exchange",
          onClick = { onApprove(etaNotes) },
          leadingIcon = Icons.Outlined.CheckCircleOutline,
          modifier = Modifier.weight(1f),
          testTag = "approve_exchange_${ex.referenceNumber}",
        )
        OskhetriButton(
          text = "Reject",
          onClick = onReject,
          leadingIcon = Icons.Outlined.Close,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
      }
    } else if (completed && ex.deliveryStatus != "DELIVERED") {
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ex.deliveryStatus == "SCHEDULED") {
          OskhetriButton(
            text = "Mark Dispatched",
            onClick = { onMarkDispatched(etaNotes) },
            leadingIcon = Icons.Outlined.LocalShipping,
            variant = OskhetriButtonVariant.OUTLINE,
            modifier = Modifier.weight(1f),
          )
        }
        OskhetriButton(
          text = "Mark Delivered",
          onClick = onMarkDelivered,
          leadingIcon = Icons.Outlined.CheckCircleOutline,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun RequestExchangeDialog(
  defaultProviderId: String,
  defaultProviderName: String,
  otherOwnedBranches: List<com.example.data.local.ShopMembershipView>,
  onDismiss: () -> Unit,
  onConfirm: (String, String, String, String, String, String, String, String) -> Unit,
) {
  var providerShopId by remember { mutableStateOf(defaultProviderId) }
  var providerShopName by remember { mutableStateOf(defaultProviderName) }
  var barcode by remember { mutableStateOf("") }
  var productName by remember { mutableStateOf("") }
  var unit by remember { mutableStateOf("pcs") }
  var qty by remember { mutableStateOf("5") }
  var costRupees by remember { mutableStateOf("100") }
  var deliveryMode by remember { mutableStateOf("SELF_PICKUP") }

  OskhetriDialog(
    title = "Request Shop-to-Shop Exchange",
    onDismiss = onDismiss,
    confirmLabel = "Submit Request",
    onConfirm = { onConfirm(providerShopId, providerShopName, barcode, productName, unit, qty, costRupees, deliveryMode) },
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (otherOwnedBranches.isNotEmpty()) {
        Text("Quick Select Partner Branch", style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(otherOwnedBranches) { b ->
            FilterChip(
              selected = providerShopId == b.shopId,
              onClick = {
                providerShopId = b.shopId
                providerShopName = b.shopName
              },
              label = { Text(b.shopName) },
            )
          }
        }
      }
      OskhetriTextField(value = providerShopId, onValueChange = { providerShopId = it }, label = "Provider Store ID")
      OskhetriTextField(value = providerShopName, onValueChange = { providerShopName = it }, label = "Provider Store Name")
      OskhetriTextField(value = productName, onValueChange = { productName = it }, label = "Product Name")
      OskhetriTextField(value = barcode, onValueChange = { barcode = it }, label = "Barcode (optional)")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = qty, onValueChange = { qty = it }, label = "Qty", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = unit, onValueChange = { unit = it }, label = "Unit")
        }
        Box(Modifier.weight(1f)) {
          OskhetriTextField(value = costRupees, onValueChange = { costRupees = it }, label = "Unit ₹", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("SELF_PICKUP", "LOCAL_RUNNER").forEach { mode ->
          FilterChip(selected = deliveryMode == mode, onClick = { deliveryMode = mode }, label = { Text(mode.replace('_', ' ')) })
        }
      }
    }
  }
}

@Composable
private fun CreateGroupPoolDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String, String, String, String, String, String) -> Unit,
) {
  var distributor by remember { mutableStateOf("") }
  var productName by remember { mutableStateOf("") }
  var barcode by remember { mutableStateOf("") }
  var unit by remember { mutableStateOf("kg") }
  var targetQty by remember { mutableStateOf("100") }
  var pledgeQty by remember { mutableStateOf("25") }
  var priceRupees by remember { mutableStateOf("") }

  OskhetriDialog(
    title = "Create Wholesale Group Pool",
    onDismiss = onDismiss,
    confirmLabel = "Open Pool",
    onConfirm = { onConfirm(distributor, productName, barcode, unit, targetQty, pledgeQty, priceRupees) },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      OskhetriTextField(value = distributor, onValueChange = { distributor = it }, label = "Distributor / Wholesaler Name")
      OskhetriTextField(value = productName, onValueChange = { productName = it }, label = "Product Name")
      OskhetriTextField(value = barcode, onValueChange = { barcode = it }, label = "Barcode (optional)")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = targetQty, onValueChange = { targetQty = it }, label = "Target Qty", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = pledgeQty, onValueChange = { pledgeQty = it }, label = "Your Pledge", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = unit, onValueChange = { unit = it }, label = "Unit") }
      }
      OskhetriTextField(
        value = priceRupees,
        onValueChange = { priceRupees = it },
        label = "Negotiated Pool Rate (₹)",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
    }
  }
}
