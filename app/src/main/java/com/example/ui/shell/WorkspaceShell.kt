package com.example.ui.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalOskhetriCopy
import com.example.data.local.SyncStatus
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriBrandMark
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriSearchBar
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.navigation.NavGroup
import com.example.ui.navigation.OskhetriRoute
import com.example.ui.theme.LayoutWidthClass
import com.example.ui.theme.LocalOskhetriTokens
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.BannerNotice
import com.example.ui.viewmodel.TenantWorkspaceData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceShell(
  currentRoute: OskhetriRoute,
  workspaceData: TenantWorkspaceData,
  userName: String,
  language: AppLanguage,
  isOnline: Boolean,
  notice: BannerNotice?,
  onDismissNotice: () -> Unit,
  onNavigate: (OskhetriRoute) -> Unit,
  onSyncNow: () -> Unit,
  onSelectLanguage: (AppLanguage) -> Unit,
  onLogout: () -> Unit,
  content: @Composable () -> Unit,
) {
  val tokens = LocalOskhetriTokens.current
  val copy = LocalOskhetriCopy.current
  var showMoreDrawer by remember { mutableStateOf(false) }
  var showLanguageDialog by remember { mutableStateOf(false) }

  val pendingCount = workspaceData.syncQueue.count {
    it.status == SyncStatus.PENDING.name || it.status == SyncStatus.FAILED.name
  }
  val activeShopName = workspaceData.activeShop?.name ?: "OSKHETRI Store"
  val roleName = workspaceData.activeMembership?.roleName ?: "Owner"

  Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    // Desktop Sidebar (>= 840dp)
    if (tokens.widthClass == LayoutWidthClass.EXPANDED) {
      DesktopSidebar(
        currentRoute = currentRoute,
        activeShopName = activeShopName,
        roleName = roleName,
        userName = userName,
        onNavigate = onNavigate,
        onLogout = onLogout,
      )
    } else if (tokens.widthClass == LayoutWidthClass.MEDIUM) {
      // Tablet Navigation Rail (600..839dp)
      TabletNavigationRail(
        currentRoute = currentRoute,
        onNavigate = onNavigate,
        onOpenMore = { showMoreDrawer = true },
      )
    }

    Scaffold(
      modifier = Modifier.weight(1f).fillMaxHeight(),
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      topBar = {
        WorkspaceTopBar(
          currentRouteLabel = currentRoute.label(copy),
          shopName = activeShopName,
          roleName = roleName,
          isOnline = isOnline,
          pendingSyncCount = pendingCount,
          language = language,
          showBrand = tokens.widthClass == LayoutWidthClass.COMPACT,
          onOpenMore = { showMoreDrawer = true },
          onSyncNow = onSyncNow,
          onToggleLanguage = { showLanguageDialog = true },
        )
      },
      bottomBar = {
        if (tokens.widthClass == LayoutWidthClass.COMPACT) {
          MobileBottomBar(
            currentRoute = currentRoute,
            onNavigate = onNavigate,
            onOpenMore = { showMoreDrawer = true },
          )
        }
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        Column(
          modifier = Modifier
            .widthIn(max = tokens.maxContentWidth)
            .fillMaxSize()
            .padding(horizontal = tokens.spaceLg, vertical = tokens.spaceMd),
          verticalArrangement = Arrangement.spacedBy(tokens.spaceMd),
        ) {
          if (notice != null) {
            OskhetriNotificationBanner(
              message = notice.message,
              tone = notice.tone,
              onDismiss = onDismissNotice,
            )
          }
          val subEval = workspaceData.subscriptionEvaluation
          if (subEval?.isReadOnlyMode == true && currentRoute != OskhetriRoute.SUBSCRIPTION) {
            OskhetriNotificationBanner(
              message = copy.readOnlyBanner,
              tone = NoticeTone.WARNING,
            )
          } else if (subEval?.dueReminderMilestoneDay != null && currentRoute != OskhetriRoute.SUBSCRIPTION) {
            OskhetriNotificationBanner(
              message = "Trial Day ${subEval.dueReminderMilestoneDay} Notice: ${subEval.daysRemaining} day(s) left in your 30-day free trial. Renew manually in Subscription (₹299/year).",
              tone = NoticeTone.INFO,
            )
          }
          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content()
          }
        }
      }
    }
  }

  if (showLanguageDialog) {
    OskhetriDialog(
      title = "Select Interface Language (${AppLanguage.entries.size})",
      onDismiss = { showLanguageDialog = false },
      confirmLabel = "Done",
      onConfirm = { showLanguageDialog = false },
    ) {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AppLanguage.entries.forEach { lang ->
          val selected = lang == language
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.small)
              .background(if (selected) OskhetriColors.EmeraldSubtle else MaterialTheme.colorScheme.background)
              .border(
                1.dp,
                if (selected) OskhetriColors.Emerald else MaterialTheme.colorScheme.outline,
                MaterialTheme.shapes.small,
              )
              .clickable {
                onSelectLanguage(lang)
                showLanguageDialog = false
              }
              .padding(horizontal = 12.dp, vertical = 10.dp)
              .testTag("lang_option_${lang.code}"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(lang.displayName, style = MaterialTheme.typography.titleSmall)
              Text(lang.englishName, style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
            }
            if (selected) {
              OskhetriStatusBadge(text = "ACTIVE", highlighted = true)
            }
          }
        }
      }
    }
  }

  if (showMoreDrawer) {
    ModalBottomSheet(
      onDismissRequest = { showMoreDrawer = false },
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      MoreNavigationDrawerContent(
        currentRoute = currentRoute,
        shopName = activeShopName,
        roleName = roleName,
        onSelectRoute = { route ->
          showMoreDrawer = false
          onNavigate(route)
        },
        onLogout = {
          showMoreDrawer = false
          onLogout()
        },
      )
    }
  }
}

@Composable
private fun WorkspaceTopBar(
  currentRouteLabel: String,
  shopName: String,
  roleName: String,
  isOnline: Boolean,
  pendingSyncCount: Int,
  language: AppLanguage,
  showBrand: Boolean,
  onOpenMore: () -> Unit,
  onSyncNow: () -> Unit,
  onToggleLanguage: () -> Unit,
) {
  val copy = LocalOskhetriCopy.current
  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
      ) {
        if (showBrand) {
          OskhetriBrandMark(compact = true)
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = currentRouteLabel,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "$shopName • $roleName",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onSyncNow)
            .testTag("sync_status_pill"),
          shape = RoundedCornerShape(999.dp),
          color = if (isOnline) OskhetriColors.EmeraldSubtle else MaterialTheme.colorScheme.background,
          border = BorderStroke(
            1.dp,
            if (isOnline) OskhetriColors.Emerald else MaterialTheme.colorScheme.outline,
          ),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = if (isOnline) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
              contentDescription = if (isOnline) copy.statusOnline else copy.statusOffline,
              tint = if (isOnline) OskhetriColors.Emerald else OskhetriColors.NeutralGrey,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text = buildString {
                append(if (isOnline) copy.statusOnline else copy.statusOffline)
                if (pendingSyncCount > 0) append(" ($pendingSyncCount)")
              },
              style = MaterialTheme.typography.labelSmall,
              color = if (isOnline) OskhetriColors.Emerald else MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        IconButton(
          onClick = onToggleLanguage,
          modifier = Modifier.testTag("language_toggle_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Translate,
            contentDescription = "Switch language (${language.displayName})",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }

        if (showBrand) {
          IconButton(
            onClick = onOpenMore,
            modifier = Modifier.testTag("topbar_more_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Menu,
              contentDescription = "Open all modules drawer",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DesktopSidebar(
  currentRoute: OskhetriRoute,
  activeShopName: String,
  roleName: String,
  userName: String,
  onNavigate: (OskhetriRoute) -> Unit,
  onLogout: () -> Unit,
) {
  val tokens = LocalOskhetriTokens.current
  val copy = LocalOskhetriCopy.current
  Surface(
    modifier = Modifier
      .width(tokens.sidebarWidth)
      .fillMaxHeight()
      .testTag("desktop_sidebar"),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(14.dp),
    ) {
      OskhetriBrandMark()
      Spacer(Modifier.height(12.dp))
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(10.dp)) {
          Text(activeShopName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("$userName • $roleName", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        }
      }
      Spacer(Modifier.height(12.dp))
      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        NavGroup.entries.forEach { group ->
          Text(
            text = group.title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = OskhetriColors.NeutralGrey,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
          )
          OskhetriRoute.entries.filter { it.group == group }.forEach { route ->
            val selected = route == currentRoute
            SidebarNavItem(
              label = route.label(copy),
              icon = route.icon,
              selected = selected,
              onClick = { onNavigate(route) },
              testTag = "sidebar_nav_${route.route}",
            )
          }
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(Modifier.height(8.dp))
      OskhetriButton(
        text = copy.logout,
        onClick = onLogout,
        variant = OskhetriButtonVariant.OUTLINE,
        leadingIcon = Icons.AutoMirrored.Outlined.Logout,
        modifier = Modifier.fillMaxWidth(),
        testTag = "sidebar_logout_button",
      )
    }
  }
}

@Composable
private fun SidebarNavItem(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.small)
      .background(if (selected) OskhetriColors.EmeraldSubtle else MaterialTheme.colorScheme.surface)
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 10.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (selected) OskhetriColors.Emerald else OskhetriColors.NeutralGrey,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge.copy(
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      ),
      color = if (selected) OskhetriColors.Emerald else MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun TabletNavigationRail(
  currentRoute: OskhetriRoute,
  onNavigate: (OskhetriRoute) -> Unit,
  onOpenMore: () -> Unit,
) {
  val copy = LocalOskhetriCopy.current
  NavigationRail(
    modifier = Modifier.fillMaxHeight().testTag("tablet_nav_rail"),
    containerColor = MaterialTheme.colorScheme.surface,
    header = {
      Box(modifier = Modifier.padding(top = 12.dp)) {
        OskhetriBrandMark(compact = true)
      }
    },
  ) {
    OskhetriRoute.primaryMobileTabs.forEach { route ->
      NavigationRailItem(
        selected = currentRoute == route,
        onClick = { onNavigate(route) },
        icon = { Icon(route.icon, contentDescription = route.label(copy)) },
        label = { Text(route.label(copy), maxLines = 1) },
        colors = NavigationRailItemDefaults.colors(
          selectedIconColor = OskhetriColors.Emerald,
          selectedTextColor = OskhetriColors.Emerald,
          indicatorColor = OskhetriColors.EmeraldSubtle,
        ),
      )
    }
    NavigationRailItem(
      selected = !currentRoute.isPrimaryMobileTab,
      onClick = onOpenMore,
      icon = { Icon(Icons.Outlined.Menu, contentDescription = copy.navMore) },
      label = { Text(copy.navMore) },
      colors = NavigationRailItemDefaults.colors(
        selectedIconColor = OskhetriColors.Emerald,
        selectedTextColor = OskhetriColors.Emerald,
        indicatorColor = OskhetriColors.EmeraldSubtle,
      ),
    )
  }
}

@Composable
private fun MobileBottomBar(
  currentRoute: OskhetriRoute,
  onNavigate: (OskhetriRoute) -> Unit,
  onOpenMore: () -> Unit,
) {
  val copy = LocalOskhetriCopy.current
  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    NavigationBar(
      modifier = Modifier
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("mobile_bottom_nav"),
      containerColor = MaterialTheme.colorScheme.surface,
      tonalElevation = 0.dp,
    ) {
      OskhetriRoute.primaryMobileTabs.forEach { route ->
        NavigationBarItem(
          selected = currentRoute == route,
          onClick = { onNavigate(route) },
          icon = { Icon(route.icon, contentDescription = route.label(copy)) },
          label = { Text(route.label(copy), maxLines = 1, overflow = TextOverflow.Ellipsis) },
          modifier = Modifier.testTag("bottom_nav_${route.route}"),
          colors = NavigationBarItemDefaults.colors(
            selectedIconColor = OskhetriColors.Emerald,
            selectedTextColor = OskhetriColors.Emerald,
            indicatorColor = OskhetriColors.EmeraldSubtle,
            unselectedIconColor = OskhetriColors.NeutralGrey,
            unselectedTextColor = OskhetriColors.NeutralGrey,
          ),
        )
      }
      NavigationBarItem(
        selected = !currentRoute.isPrimaryMobileTab,
        onClick = onOpenMore,
        icon = { Icon(Icons.Outlined.Menu, contentDescription = copy.navMore) },
        label = { Text(copy.navMore) },
        modifier = Modifier.testTag("bottom_nav_more"),
        colors = NavigationBarItemDefaults.colors(
          selectedIconColor = OskhetriColors.Emerald,
          selectedTextColor = OskhetriColors.Emerald,
          indicatorColor = OskhetriColors.EmeraldSubtle,
          unselectedIconColor = OskhetriColors.NeutralGrey,
          unselectedTextColor = OskhetriColors.NeutralGrey,
        ),
      )
    }
  }
}

@Composable
private fun MoreNavigationDrawerContent(
  currentRoute: OskhetriRoute,
  shopName: String,
  roleName: String,
  onSelectRoute: (OskhetriRoute) -> Unit,
  onLogout: () -> Unit,
) {
  val copy = LocalOskhetriCopy.current
  var query by remember { mutableStateOf("") }
  val filteredRoutes = remember(query, copy) {
    val q = query.trim().lowercase()
    if (q.isEmpty()) OskhetriRoute.entries
    else OskhetriRoute.entries.filter { it.label(copy).lowercase().contains(q) || it.group.title.lowercase().contains(q) }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(horizontal = 16.dp, vertical = 8.dp)
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text("All OSKHETRI Modules", style = MaterialTheme.typography.titleLarge)
        Text("$shopName • $roleName", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      }
      OskhetriStatusBadge(text = "18 ROUTES", highlighted = true)
    }

    OskhetriSearchBar(
      query = query,
      onQueryChange = { query = it },
      placeholder = "Jump to Billing, Khata, GST, Staff...",
      testTag = "drawer_search_input",
    )

    NavGroup.entries.forEach { group ->
      val routesInGroup = filteredRoutes.filter { it.group == group }
      if (routesInGroup.isNotEmpty()) {
        Text(
          text = group.title.uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = OskhetriColors.NeutralGrey,
        )
        routesInGroup.forEach { route ->
          val selected = route == currentRoute
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.small)
              .background(if (selected) OskhetriColors.EmeraldSubtle else MaterialTheme.colorScheme.background)
              .border(
                1.dp,
                if (selected) OskhetriColors.Emerald else MaterialTheme.colorScheme.outline,
                MaterialTheme.shapes.small,
              )
              .clickable { onSelectRoute(route) }
              .padding(horizontal = 12.dp, vertical = 12.dp)
              .testTag("drawer_nav_${route.route}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (selected) OskhetriColors.Emerald else MaterialTheme.colorScheme.surface),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = route.icon,
                contentDescription = null,
                tint = if (selected) OskhetriColors.WarmWhite else OskhetriColors.NeutralGrey,
                modifier = Modifier.size(16.dp),
              )
            }
            Text(
              text = route.label(copy),
              style = MaterialTheme.typography.titleSmall,
              color = if (selected) OskhetriColors.Emerald else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            if (selected) {
              OskhetriStatusBadge(text = "ACTIVE", highlighted = true)
            }
          }
        }
      }
    }

    OskhetriButton(
      text = copy.logout,
      onClick = onLogout,
      variant = OskhetriButtonVariant.OUTLINE,
      leadingIcon = Icons.AutoMirrored.Outlined.Logout,
      modifier = Modifier.fillMaxWidth(),
      testTag = "drawer_logout_button",
    )
    Spacer(Modifier.height(12.dp))
  }
}
