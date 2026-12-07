package com.example.ui.screens.admin

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalOskhetriCopy
import com.example.data.local.ShopEntity
import com.example.data.local.SubscriptionPaymentEntity
import com.example.data.local.SubscriptionPaymentStatus
import com.example.data.repository.SubscriptionEvaluation
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData
import kotlinx.coroutines.launch

@Composable
fun SubscriptionAndPaymentsScreen(
  workspaceData: TenantWorkspaceData,
  evaluation: SubscriptionEvaluation,
  isPaymentGatewayConfigured: Boolean,
  latestUpiIntentUri: String?,
  formatReceipt: (ShopEntity?, SubscriptionPaymentEntity) -> String,
  onAcknowledgeReminder: (Int) -> Unit,
  onInitiateAnnualCheckout: (method: String) -> Unit,
  onReconcilePayment: (orderId: String) -> Unit,
  onRefundPayment: (orderId: String, reason: String) -> Unit,
  onExportBackupJson: suspend () -> Result<String>,
  onShowNotice: (String, NoticeTone) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val copy = LocalOskhetriCopy.current
  val shop = workspaceData.activeShop
  var selectedMethod by rememberSaveable { mutableStateOf("UPI") }
  var receiptPayment by remember { mutableStateOf<SubscriptionPaymentEntity?>(null) }

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri ->
    if (uri != null) {
      scope.launch {
        onExportBackupJson()
          .onSuccess { json ->
            context.contentResolver.openOutputStream(uri)?.use { stream ->
              stream.write(json.toByteArray(Charsets.UTF_8))
            }
            onShowNotice("Store backup exported safely.", NoticeTone.SUCCESS)
          }
          .onFailure { onShowNotice(it.message ?: "Backup export failed.", NoticeTone.ERROR) }
      }
    }
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Current Plan / Trial Status Card
    OskhetriCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text(copy.navSubscription, style = MaterialTheme.typography.titleLarge)
          Text(
            if (evaluation.isTrial) {
              "30-Day Full-Feature Trial • Day ${evaluation.daysElapsedInTrial} of 30 (${evaluation.daysRemaining}d left)"
            } else if (evaluation.isReadOnlyMode) {
              "Expired — Read-Only Mode • Export data anytime or reactivate"
            } else {
              "OSKHETRI ₹299 Annual Plan • ${evaluation.daysRemaining} day(s) remaining"
            },
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
        OskhetriStatusBadge(
          text = evaluation.effectiveStatus.name.replace('_', ' '),
          highlighted = !evaluation.isReadOnlyMode,
        )
      }
      Spacer(Modifier.height(8.dp))
      Text(
        "Auto-Pay: OFF (Manual renewal only — you are never auto-charged)",
        style = MaterialTheme.typography.labelMedium,
        color = OskhetriColors.Emerald,
      )
      Text(
        "Valid Until: ${formatTimestamp(evaluation.expiresAtMillis)}",
        style = MaterialTheme.typography.bodySmall,
        color = OskhetriColors.NeutralGrey,
      )
    }

    // Day 23, 27, 29, 30 Reminder Milestone Card
    evaluation.dueReminderMilestoneDay?.let { milestone ->
      OskhetriCard {
        OskhetriNotificationBanner(
          message = when (milestone) {
            30 -> "Day 30 Notice: Your 30-day free trial ends today. Renew manually for ₹299/year to continue billing & ledger writes."
            29 -> "Day 29 Reminder: 1 day left in your OSKHETRI trial. Renew for ₹299/year (no auto-pay)."
            27 -> "Day 27 Reminder: 3 days remaining in trial. All features stay unlocked until Day 30."
            else -> "Day 23 Reminder: 7 days remaining in your 30-day OSKHETRI trial. Single flat plan: ₹299/year."
          },
          tone = if (milestone >= 29) NoticeTone.WARNING else NoticeTone.INFO,
        )
        Spacer(Modifier.height(8.dp))
        OskhetriButton(
          text = "Acknowledge Day $milestone Reminder",
          onClick = { onAcknowledgeReminder(milestone) },
          variant = OskhetriButtonVariant.OUTLINE,
          testTag = "ack_trial_reminder_button",
        )
      }
    }

    // Read-Only Data Export & Reactivation Card
    if (evaluation.isReadOnlyMode) {
      OskhetriCard {
        OskhetriNotificationBanner(
          message = copy.readOnlyBanner,
          tone = NoticeTone.WARNING,
        )
        Spacer(Modifier.height(8.dp))
        OskhetriButton(
          text = "Export Complete Store Backup (JSON)",
          onClick = { exportLauncher.launch("oskhetri-backup-${shop?.shopCode ?: "store"}.json") },
          leadingIcon = Icons.Outlined.CloudDownload,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.fillMaxWidth(),
          testTag = "sub_readonly_export_button",
        )
      }
    }

    // Single Transparent Plan Checkout Card
    OskhetriCard {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text("OSKHETRI Annual Plan — ₹299 / year", style = MaterialTheme.typography.titleLarge)
          Text(
            "365 days full access • No premium upsells • No automatic payments",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
        OskhetriStatusBadge(text = "₹299 FLAT", highlighted = true)
      }
      Spacer(Modifier.height(10.dp))
      OskhetriNotificationBanner(
        message = if (isPaymentGatewayConfigured) {
          "Authorized Payment Gateway connected. Subscription activates ONLY after cryptographic webhook verification and server order confirmation."
        } else {
          "Payment Gateway API is not yet provisioned in this build. Subscriptions activate ONLY upon server-side confirmation & signed webhooks — never from screenshots or unverified client claims."
        },
        tone = NoticeTone.INFO,
      )
      Spacer(Modifier.height(10.dp))
      Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("UPI", "CARD", "NETBANKING").forEach { method ->
          FilterChip(
            selected = selectedMethod == method,
            onClick = { selectedMethod = method },
            label = { Text(method) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = OskhetriColors.EmeraldSubtle,
              selectedLabelColor = OskhetriColors.Emerald,
            ),
          )
        }
      }
      Spacer(Modifier.height(10.dp))
      OskhetriButton(
        text = if (evaluation.isReadOnlyMode) "Reactivate Store — Pay ₹299 ($selectedMethod)" else "Activate / Renew 365 Days — ₹299 ($selectedMethod)",
        onClick = { onInitiateAnnualCheckout(selectedMethod) },
        leadingIcon = Icons.Outlined.CreditCard,
        modifier = Modifier.fillMaxWidth(),
        testTag = "initiate_299_checkout_button",
      )
      if (!latestUpiIntentUri.isNullOrBlank()) {
        Spacer(Modifier.height(8.dp))
        OskhetriButton(
          text = "Open Official UPI Payment App",
          onClick = {
            runCatching {
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestUpiIntentUri)))
            }.onFailure {
              onShowNotice("No UPI app handler found on device.", NoticeTone.WARNING)
            }
          },
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    // Verified Payment History, Reconciliation, Refunds & Receipts
    Text("Payment History & Reconciliation", style = MaterialTheme.typography.titleMedium)
    if (workspaceData.subscriptionPayments.isEmpty()) {
      OskhetriEmptyState(
        title = "No payment orders recorded yet",
        subtitle = "When you initiate a ₹299 annual checkout, verified orders, tax receipts, refunds & webhook checks appear here.",
        icon = Icons.Outlined.Shield,
      )
    } else {
      workspaceData.subscriptionPayments.forEach { pay ->
        val captured = pay.status == SubscriptionPaymentStatus.VERIFIED_CAPTURED.name
        OskhetriCard {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              Text("${pay.orderId} • ${formatInr(pay.amountPaise)}", style = MaterialTheme.typography.titleSmall)
              Text(
                "${pay.paymentMethod} (${pay.providerName}) • ${formatTimestamp(pay.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
            }
            OskhetriStatusBadge(text = pay.status.replace('_', ' '), highlighted = captured)
          }
          Spacer(Modifier.height(6.dp))
          Text(
            "Webhook Verified: ${if (pay.webhookSignatureVerified) "YES" else "NO"} • Reconciled: ${if (pay.reconciled) "YES" else "PENDING"}",
            style = MaterialTheme.typography.labelSmall,
            color = if (pay.webhookSignatureVerified) OskhetriColors.Emerald else OskhetriColors.NeutralGrey,
          )
          if (pay.failureReason.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(pay.failureReason, style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
          }
          Spacer(Modifier.height(8.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OskhetriButton(
              text = "Receipt",
              onClick = { receiptPayment = pay },
              leadingIcon = Icons.Outlined.ReceiptLong,
              variant = OskhetriButtonVariant.OUTLINE,
              modifier = Modifier.weight(1f),
            )
            if (!pay.paymentId.isNullOrBlank()) {
              OskhetriButton(
                text = "Reconcile",
                onClick = { onReconcilePayment(pay.orderId) },
                leadingIcon = Icons.Outlined.Sync,
                variant = OskhetriButtonVariant.OUTLINE,
                modifier = Modifier.weight(1f),
              )
            }
            if (captured) {
              OskhetriButton(
                text = "Refund",
                onClick = { onRefundPayment(pay.orderId, "Merchant requested refund") },
                leadingIcon = Icons.Outlined.Replay,
                variant = OskhetriButtonVariant.SECONDARY,
              )
            }
          }
        }
      }
    }
  }

  receiptPayment?.let { pay ->
    val receiptText = remember(shop, pay) { formatReceipt(shop, pay) }
    OskhetriDialog(
      title = "Subscription Tax Receipt",
      onDismiss = { receiptPayment = null },
      confirmLabel = "Close",
      onConfirm = { receiptPayment = null },
    ) {
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = receiptText,
          style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
          modifier = Modifier.padding(12.dp),
        )
      }
    }
  }
}
