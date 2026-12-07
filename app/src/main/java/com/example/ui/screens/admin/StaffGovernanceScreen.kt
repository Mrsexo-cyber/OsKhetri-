package com.example.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalOskhetriCopy
import com.example.data.local.PermissionKey
import com.example.data.local.RoleCode
import com.example.data.repository.StaffSalesRow
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDataTable
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.TableColumn
import com.example.ui.components.formatInr
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData

@Composable
fun StaffGovernanceScreen(
  workspaceData: TenantWorkspaceData,
  staffSales: List<StaffSalesRow>,
  permissionsForRole: (RoleCode) -> List<PermissionKey>,
  onInviteStaff: (fullName: String, email: String, phone: String, tempPassword: String, role: RoleCode) -> Unit,
  onChangeRole: (userId: String, role: RoleCode) -> Unit,
  onSetStaffLanguage: (targetUserId: String, language: AppLanguage) -> Unit,
) {
  val copy = LocalOskhetriCopy.current
  var showInvite by remember { mutableStateOf(false) }
  var fullName by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var selectedRole by remember { mutableStateOf(RoleCode.CASHIER) }
  var matrixRole by remember { mutableStateOf(RoleCode.MANAGER) }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f)) {
        Text(copy.navStaff, style = MaterialTheme.typography.titleLarge)
        Text("Staff accounts, sales attribution, RBAC permissions & staff language preferences", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      }
      OskhetriButton(
        text = "Add Staff",
        onClick = { showInvite = true },
        leadingIcon = Icons.Outlined.Badge,
        testTag = "add_staff_button",
      )
    }

    // Staff-wise Sales Breakdown
    OskhetriCard {
      Text("Staff-Wise Sales Performance", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(8.dp))
      OskhetriDataTable(
        columns = listOf(
          TableColumn("Staff", 1.3f),
          TableColumn("Bills", 0.7f),
          TableColumn("Sales", 1.0f),
          TableColumn("Avg Bill", 0.9f),
        ),
        rows = staffSales,
        rowCells = { s ->
          listOf(
            "${s.staffName} (${s.roleName})",
            s.billCount.toString(),
            formatInr(s.totalSalesPaise),
            formatInr(s.averageBillPaise),
          )
        },
      )
    }

    // Staff Accounts, Roles & Individual Language Preferences
    workspaceData.staff.forEach { member ->
      val currentLang = AppLanguage.fromCode(member.userPreferredLanguage)
      OskhetriCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(member.userName, style = MaterialTheme.typography.titleMedium)
            Text(
              "${member.userEmail} • Language: ${currentLang.displayName}",
              style = MaterialTheme.typography.bodySmall,
              color = OskhetriColors.NeutralGrey,
            )
          }
          OskhetriStatusBadge(text = member.roleName, highlighted = member.roleCode == RoleCode.OWNER.name)
        }
        Spacer(Modifier.height(8.dp))
        Text("Staff Preferred UI Language", style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(AppLanguage.entries) { lang ->
            FilterChip(
              selected = currentLang == lang,
              onClick = { onSetStaffLanguage(member.userId, lang) },
              label = { Text(lang.displayName) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = OskhetriColors.EmeraldSubtle,
                selectedLabelColor = OskhetriColors.Emerald,
              ),
            )
          }
        }
        if (member.roleCode != RoleCode.OWNER.name) {
          Spacer(Modifier.height(6.dp))
          val nextRole = if (member.roleCode == RoleCode.CASHIER.name) RoleCode.MANAGER else RoleCode.CASHIER
          OskhetriButton(
            text = "Change Role to ${nextRole.displayName}",
            onClick = { onChangeRole(member.userId, nextRole) },
            variant = OskhetriButtonVariant.OUTLINE,
          )
        }
      }
    }

    // Role Permission Matrix
    OskhetriCard {
      Text("RBAC Permission Matrix", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RoleCode.entries.forEach { role ->
          FilterChip(
            selected = matrixRole == role,
            onClick = { matrixRole = role },
            label = { Text(role.displayName) },
          )
        }
      }
      Spacer(Modifier.height(8.dp))
      val allowed = permissionsForRole(matrixRole).toSet()
      PermissionKey.entries.forEach { perm ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(perm.name.replace('_', ' '), style = MaterialTheme.typography.bodySmall)
          OskhetriStatusBadge(
            text = if (perm in allowed) "ALLOWED" else "BLOCKED",
            highlighted = perm in allowed,
          )
        }
      }
    }
  }

  if (showInvite) {
    OskhetriDialog(
      title = "Add Store Staff Member",
      onDismiss = { showInvite = false },
      confirmLabel = "Create Staff",
      onConfirm = {
        onInviteStaff(fullName, email, phone, password, selectedRole)
        fullName = ""
        email = ""
        phone = ""
        password = ""
        showInvite = false
      },
    ) {
      OskhetriTextField(value = fullName, onValueChange = { fullName = it }, label = "Full Name")
      OskhetriTextField(value = email, onValueChange = { email = it }, label = "Email")
      OskhetriTextField(value = phone, onValueChange = { phone = it }, label = "10-Digit Mobile")
      OskhetriTextField(
        value = password,
        onValueChange = { password = it },
        label = "Temporary Password",
        visualTransformation = PasswordVisualTransformation(),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(RoleCode.MANAGER, RoleCode.CASHIER, RoleCode.OWNER).forEach { role ->
          FilterChip(
            selected = selectedRole == role,
            onClick = { selectedRole = role },
            label = { Text(role.displayName) },
          )
        }
      }
    }
  }
}
