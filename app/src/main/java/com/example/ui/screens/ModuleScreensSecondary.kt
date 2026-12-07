package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppLanguage
import com.example.data.local.ConflictResolutionStrategy
import com.example.data.local.SyncStatus
import com.example.data.local.UserEntity
import com.example.data.preferences.AppPreferencesState
import com.example.data.repository.TwoFactorSetupChallenge
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
  user: UserEntity,
  currentSessionId: String,
  workspaceData: TenantWorkspaceData,
  preferences: AppPreferencesState,
  twoFactorChallenge: TwoFactorSetupChallenge?,
  onUpdateShopProfile: (name: String, city: String, state: String, gstin: String, upiId: String) -> Unit,
  onVerifyEmail: (String) -> Unit,
  onResendVerification: () -> Unit,
  onChangePassword: (current: String, next: String, revokeOthers: Boolean) -> Unit,
  onBeginTwoFactor: () -> Unit,
  onConfirmTwoFactor: (String) -> Unit,
  onDisableTwoFactor: (String) -> Unit,
  onRevokeSession: (String) -> Unit,
  onRevokeOtherSessions: () -> Unit,
  onToggleLanguage: (AppLanguage) -> Unit,
  onToggleDarkTheme: (Boolean) -> Unit,
  onToggleOfflineSim: (Boolean) -> Unit,
  onSyncNow: () -> Unit,
  onSimulateConflict: () -> Unit,
  onResolveConflict: (syncItemId: String, strategy: ConflictResolutionStrategy) -> Unit,
  onExportBackupJson: suspend () -> Result<String>,
  onRestoreBackupJson: (String) -> Unit,
  onShowNotice: (String, NoticeTone) -> Unit,
  onLogout: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val shop = workspaceData.activeShop

  var shopName by remember(shop?.id) { mutableStateOf(shop?.name.orEmpty()) }
  var shopCity by remember(shop?.id) { mutableStateOf(shop?.city.orEmpty()) }
  var shopState by remember(shop?.id) { mutableStateOf(shop?.state.orEmpty()) }
  var gstin by remember(shop?.id) { mutableStateOf(shop?.gstin.orEmpty()) }
  var upiId by remember(shop?.id) { mutableStateOf(shop?.upiId.orEmpty()) }

  var verificationCode by rememberSaveable { mutableStateOf("") }
  var currentPass by rememberSaveable { mutableStateOf("") }
  var newPass by rememberSaveable { mutableStateOf("") }
  var revokeOthersOnChange by rememberSaveable { mutableStateOf(true) }
  var twoFaCode by rememberSaveable { mutableStateOf("") }
  var disableTwoFaPassword by rememberSaveable { mutableStateOf("") }
  var backupPreview by remember { mutableStateOf<String?>(null) }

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
            backupPreview = json.take(600)
            onShowNotice("Backup JSON exported successfully.", NoticeTone.SUCCESS)
          }
          .onFailure { onShowNotice(it.message ?: "Backup export failed.", NoticeTone.ERROR) }
      }
    }
  }

  val restoreLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
          ?: throw IllegalStateException("Could not read selected backup file.")
      }.onSuccess { json ->
        onRestoreBackupJson(json)
      }.onFailure {
        onShowNotice(it.message ?: "Could not open backup JSON.", NoticeTone.ERROR)
      }
    }
  }

  val conflicts = remember(workspaceData.syncQueue) {
    workspaceData.syncQueue.filter { it.status == SyncStatus.CONFLICT.name }
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // 1. Preferences, Sync Conflicts & Backup/Recovery Foundation
    OskhetriCard {
      Text("Workspace, Offline & Data Recovery", style = MaterialTheme.typography.titleLarge)
      Spacer(Modifier.height(10.dp))
      Text(
        "Interface Language: ${preferences.language.englishName} (${preferences.language.displayName})",
        style = MaterialTheme.typography.bodyMedium,
      )
      Spacer(Modifier.height(6.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AppLanguage.entries) { lang ->
          FilterChip(
            selected = preferences.language == lang,
            onClick = { onToggleLanguage(lang) },
            label = { Text("${lang.displayName} (${lang.code.uppercase()})") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = OskhetriColors.EmeraldSubtle,
              selectedLabelColor = OskhetriColors.Emerald,
            ),
          )
        }
      }
      Spacer(Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Graphite Dark Mode", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = preferences.darkTheme, onCheckedChange = onToggleDarkTheme)
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Simulate Airplane / Offline Mode", style = MaterialTheme.typography.bodyMedium)
        Switch(
          checked = preferences.simulateOffline,
          onCheckedChange = onToggleOfflineSim,
          modifier = Modifier.testTag("settings_offline_switch"),
        )
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = "Process Sync Queue",
          onClick = onSyncNow,
          variant = OskhetriButtonVariant.OUTLINE,
          leadingIcon = Icons.Outlined.CloudSync,
          modifier = Modifier.weight(1f),
        )
        OskhetriButton(
          text = "Simulate Conflict",
          onClick = onSimulateConflict,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = "Export JSON",
          onClick = { exportLauncher.launch("oskhetri-backup-${shop?.shopCode ?: "store"}.json") },
          leadingIcon = Icons.Outlined.CloudDownload,
          modifier = Modifier.weight(1f),
          testTag = "settings_export_backup_button",
        )
        OskhetriButton(
          text = "Restore JSON",
          onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
          variant = OskhetriButtonVariant.SECONDARY,
          leadingIcon = Icons.Outlined.Restore,
          modifier = Modifier.weight(1f),
          testTag = "settings_restore_backup_button",
        )
      }
      if (conflicts.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Text("Sync Conflicts (${conflicts.size})", style = MaterialTheme.typography.titleSmall)
        conflicts.forEach { c ->
          OskhetriNotificationBanner(
            message = "${c.entityType} (${c.operation}): ${c.lastError ?: c.conflictJson ?: "Version mismatch"}",
            tone = NoticeTone.WARNING,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            OskhetriButton(
              text = "Keep Local",
              onClick = { onResolveConflict(c.id, ConflictResolutionStrategy.KEEP_LOCAL) },
              variant = OskhetriButtonVariant.OUTLINE,
              modifier = Modifier.weight(1f),
            )
            OskhetriButton(
              text = "Accept Remote",
              onClick = { onResolveConflict(c.id, ConflictResolutionStrategy.ACCEPT_REMOTE) },
              variant = OskhetriButtonVariant.OUTLINE,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
      if (backupPreview != null) {
        Spacer(Modifier.height(8.dp))
        Text(backupPreview.orEmpty(), style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      }
    }

    // 2. Store Profile
    OskhetriCard {
      Text("Store Profile (${shop?.shopCode ?: "--"})", style = MaterialTheme.typography.titleLarge)
      Spacer(Modifier.height(10.dp))
      OskhetriTextField(value = shopName, onValueChange = { shopName = it }, label = "Store Name")
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = shopCity, onValueChange = { shopCity = it }, label = "City") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = shopState, onValueChange = { shopState = it }, label = "State") }
      }
      Spacer(Modifier.height(8.dp))
      OskhetriTextField(value = gstin, onValueChange = { gstin = it }, label = "GSTIN")
      Spacer(Modifier.height(8.dp))
      OskhetriTextField(value = upiId, onValueChange = { upiId = it }, label = "Merchant UPI ID")
      Spacer(Modifier.height(10.dp))
      OskhetriButton(
        text = "Save Store Settings",
        onClick = { onUpdateShopProfile(shopName, shopCity, shopState, gstin, upiId) },
        modifier = Modifier.fillMaxWidth(),
      )
    }

    // 3. Email Verification
    OskhetriCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("Email Verification", style = MaterialTheme.typography.titleLarge)
          Text(user.email, style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        }
        OskhetriStatusBadge(
          text = if (user.emailVerified) "VERIFIED" else "PENDING",
          highlighted = user.emailVerified,
        )
      }
      if (!user.emailVerified) {
        Spacer(Modifier.height(10.dp))
        user.emailVerificationToken?.let { token ->
          OskhetriNotificationBanner("Verification code: $token", NoticeTone.INFO)
          Spacer(Modifier.height(8.dp))
        }
        OskhetriTextField(
          value = verificationCode,
          onValueChange = { verificationCode = it },
          label = "6-Digit Verification Code",
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          testTag = "settings_verify_email_input",
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OskhetriButton(
            text = "Verify Email",
            onClick = { onVerifyEmail(verificationCode) },
            modifier = Modifier.weight(1f),
            testTag = "settings_verify_email_button",
          )
          OskhetriButton(
            text = "Resend Code",
            onClick = onResendVerification,
            variant = OskhetriButtonVariant.OUTLINE,
          )
        }
      }
    }

    // 4. Change Password
    OskhetriCard {
      Text("Change Password", style = MaterialTheme.typography.titleLarge)
      Spacer(Modifier.height(10.dp))
      OskhetriTextField(
        value = currentPass,
        onValueChange = { currentPass = it },
        label = "Current Password",
        visualTransformation = PasswordVisualTransformation(),
      )
      Spacer(Modifier.height(8.dp))
      OskhetriTextField(
        value = newPass,
        onValueChange = { newPass = it },
        label = "New Password",
        visualTransformation = PasswordVisualTransformation(),
      )
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = revokeOthersOnChange, onCheckedChange = { revokeOthersOnChange = it })
        Text("Revoke all other active sessions", style = MaterialTheme.typography.bodySmall)
      }
      OskhetriButton(
        text = "Update Password",
        onClick = {
          onChangePassword(currentPass, newPass, revokeOthersOnChange)
          currentPass = ""
          newPass = ""
        },
        modifier = Modifier.fillMaxWidth(),
      )
    }

    // 5. Optional Two-Factor Authentication
    OskhetriCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Two-Factor Authentication (TOTP)", style = MaterialTheme.typography.titleLarge)
        OskhetriStatusBadge(
          text = if (user.twoFactorEnabled) "ENABLED" else "OPTIONAL",
          highlighted = user.twoFactorEnabled,
        )
      }
      Spacer(Modifier.height(10.dp))
      if (!user.twoFactorEnabled) {
        if (twoFactorChallenge == null) {
          OskhetriButton(
            text = "Setup TOTP 2FA",
            onClick = onBeginTwoFactor,
            leadingIcon = Icons.Outlined.Security,
            variant = OskhetriButtonVariant.OUTLINE,
            modifier = Modifier.fillMaxWidth(),
            testTag = "settings_2fa_setup_button",
          )
        } else {
          OskhetriNotificationBanner(
            message = "Secret: ${twoFactorChallenge.secret} • Current TOTP: ${twoFactorChallenge.currentPreviewCode}",
            tone = NoticeTone.INFO,
          )
          Spacer(Modifier.height(6.dp))
          Text(
            "Recovery codes: ${twoFactorChallenge.recoveryCodes.joinToString(", ")}",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
          Spacer(Modifier.height(8.dp))
          OskhetriTextField(
            value = twoFaCode,
            onValueChange = { twoFaCode = it },
            label = "Enter 6-Digit TOTP Code",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          )
          Spacer(Modifier.height(8.dp))
          OskhetriButton(
            text = "Confirm & Enable 2FA",
            onClick = { onConfirmTwoFactor(twoFaCode) },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      } else {
        OskhetriTextField(
          value = disableTwoFaPassword,
          onValueChange = { disableTwoFaPassword = it },
          label = "Password to Disable 2FA",
          visualTransformation = PasswordVisualTransformation(),
        )
        Spacer(Modifier.height(8.dp))
        OskhetriButton(
          text = "Disable 2FA",
          onClick = {
            onDisableTwoFactor(disableTwoFaPassword)
            disableTwoFaPassword = ""
          },
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    // 6. Session Management & Revocation
    OskhetriCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Session Management", style = MaterialTheme.typography.titleLarge)
        OskhetriButton(
          text = "Revoke Others",
          onClick = onRevokeOtherSessions,
          variant = OskhetriButtonVariant.OUTLINE,
          testTag = "settings_revoke_others_button",
        )
      }
      Spacer(Modifier.height(10.dp))
      workspaceData.sessions.forEach { sess ->
        val isCurrent = sess.id == currentSessionId
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = sess.deviceLabel + if (isCurrent) " (Current)" else "",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = "${if (sess.isRevoked) "Revoked" else "Active"} • ${formatTimestamp(sess.lastActiveAt)}",
              style = MaterialTheme.typography.bodySmall,
              color = OskhetriColors.NeutralGrey,
            )
          }
          if (!sess.isRevoked) {
            OskhetriButton(
              text = if (isCurrent) "Sign Out" else "Revoke",
              onClick = { onRevokeSession(sess.id) },
              variant = OskhetriButtonVariant.GHOST,
            )
          }
        }
      }
    }

    OskhetriButton(
      text = "Sign Out of OSKHETRI",
      onClick = onLogout,
      variant = OskhetriButtonVariant.SECONDARY,
      modifier = Modifier.fillMaxWidth(),
      testTag = "settings_logout_button",
    )
  }
}
