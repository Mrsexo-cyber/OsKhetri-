package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LayoutWidthClass
import com.example.ui.theme.LocalOskhetriTokens
import com.example.ui.theme.OskhetriColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatInr(paise: Long): String {
  val rupees = paise / 100.0
  val formatter = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
  return formatter.format(rupees)
}

fun formatTimestamp(millis: Long): String {
  val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
  return sdf.format(Date(millis))
}

@Composable
fun OskhetriBrandMark(
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier = Modifier
        .size(if (compact) 30.dp else 36.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(OskhetriColors.Graphite)
        .border(1.dp, OskhetriColors.Emerald, RoundedCornerShape(8.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "OK",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = OskhetriColors.WarmWhite,
      )
    }
    if (!compact) {
      Column {
        Text(
          text = "OSKHETRI",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "KIRANA OS",
          style = MaterialTheme.typography.labelSmall,
          color = OskhetriColors.Emerald,
        )
      }
    }
  }
}

enum class OskhetriButtonVariant {
  PRIMARY,
  SECONDARY,
  OUTLINE,
  GHOST,
}

@Composable
fun OskhetriButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  variant: OskhetriButtonVariant = OskhetriButtonVariant.PRIMARY,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  leadingIcon: ImageVector? = null,
  testTag: String? = null,
) {
  val taggedModifier = if (testTag != null) modifier.testTag(testTag) else modifier
  val shapedModifier = taggedModifier.heightIn(min = 48.dp)
  val content: @Composable () -> Unit = {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      if (isLoading) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = when (variant) {
            OskhetriButtonVariant.PRIMARY, OskhetriButtonVariant.SECONDARY -> OskhetriColors.WarmWhite
            else -> OskhetriColors.Emerald
          },
        )
        Spacer(Modifier.width(8.dp))
      } else if (leadingIcon != null) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }

  when (variant) {
    OskhetriButtonVariant.PRIMARY -> Button(
      onClick = onClick,
      enabled = enabled && !isLoading,
      modifier = shapedModifier,
      shape = MaterialTheme.shapes.small,
      colors = ButtonDefaults.buttonColors(
        containerColor = OskhetriColors.Emerald,
        contentColor = OskhetriColors.WarmWhite,
      ),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) { content() }

    OskhetriButtonVariant.SECONDARY -> Button(
      onClick = onClick,
      enabled = enabled && !isLoading,
      modifier = shapedModifier,
      shape = MaterialTheme.shapes.small,
      colors = ButtonDefaults.buttonColors(
        containerColor = OskhetriColors.Charcoal,
        contentColor = OskhetriColors.WarmWhite,
      ),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) { content() }

    OskhetriButtonVariant.OUTLINE -> OutlinedButton(
      onClick = onClick,
      enabled = enabled && !isLoading,
      modifier = shapedModifier,
      shape = MaterialTheme.shapes.small,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      colors = ButtonDefaults.outlinedButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurface,
      ),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) { content() }

    OskhetriButtonVariant.GHOST -> TextButton(
      onClick = onClick,
      enabled = enabled && !isLoading,
      modifier = shapedModifier,
      shape = MaterialTheme.shapes.small,
      colors = ButtonDefaults.textButtonColors(
        contentColor = OskhetriColors.Emerald,
      ),
    ) { content() }
  }
}

@Composable
fun OskhetriTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  errorText: String? = null,
  leadingIcon: ImageVector? = null,
  trailingContent: (@Composable () -> Unit)? = null,
  singleLine: Boolean = true,
  enabled: Boolean = true,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  testTag: String? = null,
) {
  val fieldModifier = (if (testTag != null) modifier.testTag(testTag) else modifier).fillMaxWidth()
  Column(modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = { Text(label) },
      placeholder = if (placeholder.isNotEmpty()) {
        { Text(placeholder, color = OskhetriColors.NeutralGrey) }
      } else null,
      leadingIcon = leadingIcon?.let { icon ->
        { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
      },
      trailingIcon = trailingContent,
      isError = errorText != null,
      singleLine = singleLine,
      enabled = enabled,
      keyboardOptions = keyboardOptions,
      visualTransformation = visualTransformation,
      shape = MaterialTheme.shapes.small,
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = OskhetriColors.Emerald,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedLabelColor = OskhetriColors.Emerald,
        unfocusedLabelColor = OskhetriColors.NeutralGrey,
        errorBorderColor = MaterialTheme.colorScheme.onSurface,
      ),
      modifier = fieldModifier,
    )
    if (errorText != null) {
      Spacer(Modifier.height(4.dp))
      Text(
        text = errorText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
fun OskhetriSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
  testTag: String = "search_input",
) {
  OskhetriTextField(
    value = query,
    onValueChange = onQueryChange,
    label = "Search",
    placeholder = placeholder,
    leadingIcon = Icons.Outlined.Search,
    trailingContent = if (query.isNotEmpty()) {
      {
        IconButton(onClick = { onQueryChange("") }) {
          Icon(Icons.Outlined.Close, contentDescription = "Clear search")
        }
      }
    } else null,
    modifier = modifier,
    testTag = testTag,
  )
}

@Composable
fun OskhetriCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = LocalOskhetriTokens.current
  val baseModifier = modifier
    .fillMaxWidth()
    .clip(MaterialTheme.shapes.medium)
    .let { mod -> if (onClick != null) mod.clickable(onClick = onClick) else mod }
  Surface(
    modifier = baseModifier,
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outline),
  ) {
    Column(
      modifier = Modifier.padding(tokens.spaceLg),
      content = content,
    )
  }
}

@Composable
fun OskhetriMetricTile(
  label: String,
  value: String,
  caption: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  accent: Boolean = false,
) {
  OskhetriCard(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = OskhetriColors.NeutralGrey,
      )
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (accent) OskhetriColors.Emerald else OskhetriColors.NeutralGrey,
        modifier = Modifier.size(18.dp),
      )
    }
    Spacer(Modifier.height(8.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.headlineSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(4.dp))
    Text(
      text = caption,
      style = MaterialTheme.typography.bodySmall,
      color = if (accent) OskhetriColors.Emerald else OskhetriColors.NeutralGrey,
    )
  }
}

@Composable
fun OskhetriStatusBadge(
  text: String,
  highlighted: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val bg = if (highlighted) OskhetriColors.EmeraldSubtle else MaterialTheme.colorScheme.background
  val border = if (highlighted) OskhetriColors.Emerald else MaterialTheme.colorScheme.outline
  val fg = if (highlighted) OskhetriColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = bg,
    border = BorderStroke(1.dp, border),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = fg,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      maxLines = 1,
    )
  }
}

enum class NoticeTone {
  INFO,
  SUCCESS,
  WARNING,
  ERROR,
}

@Composable
fun OskhetriNotificationBanner(
  message: String,
  tone: NoticeTone = NoticeTone.INFO,
  modifier: Modifier = Modifier,
  onDismiss: (() -> Unit)? = null,
) {
  val icon = when (tone) {
    NoticeTone.INFO -> Icons.Outlined.Info
    NoticeTone.SUCCESS -> Icons.Outlined.CheckCircle
    NoticeTone.WARNING -> Icons.Outlined.WarningAmber
    NoticeTone.ERROR -> Icons.Outlined.ErrorOutline
  }
  val border = when (tone) {
    NoticeTone.SUCCESS -> OskhetriColors.Emerald
    NoticeTone.ERROR -> OskhetriColors.Graphite
    else -> MaterialTheme.colorScheme.outline
  }
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    color = if (tone == NoticeTone.SUCCESS) OskhetriColors.EmeraldSubtle else MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, border),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (tone == NoticeTone.SUCCESS) OskhetriColors.Emerald else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      if (onDismiss != null) {
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Outlined.Close, contentDescription = "Dismiss notification", modifier = Modifier.size(16.dp))
        }
      }
    }
  }
}

data class TableColumn(
  val title: String,
  val weight: Float = 1f,
)

@Composable
fun <T> OskhetriDataTable(
  columns: List<TableColumn>,
  rows: List<T>,
  rowCells: (T) -> List<String>,
  modifier: Modifier = Modifier,
  onRowClick: ((T) -> Unit)? = null,
) {
  val tokens = LocalOskhetriTokens.current
  val isCompact = tokens.widthClass == LayoutWidthClass.COMPACT
  OskhetriCard(modifier = modifier) {
    if (!isCompact) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        columns.forEach { col ->
          Text(
            text = col.title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = OskhetriColors.NeutralGrey,
            modifier = Modifier.weight(col.weight),
          )
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }

    rows.forEachIndexed { index, item ->
      val cells = rowCells(item)
      val rowModifier = Modifier
        .fillMaxWidth()
        .let { mod -> if (onRowClick != null) mod.clickable { onRowClick(item) } else mod }
        .padding(vertical = 12.dp)

      if (isCompact) {
        Column(modifier = rowModifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = cells.firstOrNull().orEmpty(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            cells.drop(1).forEachIndexed { cIdx, cellValue ->
              val label = columns.getOrNull(cIdx + 1)?.title.orEmpty()
              Text(
                text = if (label.isNotEmpty()) "$label: $cellValue" else cellValue,
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
            }
          }
        }
      } else {
        Row(
          modifier = rowModifier,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          columns.forEachIndexed { cIdx, col ->
            Text(
              text = cells.getOrNull(cIdx).orEmpty(),
              style = if (cIdx == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(col.weight),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (index < rows.lastIndex) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      }
    }
  }
}

@Composable
fun OskhetriDialog(
  title: String,
  onDismiss: () -> Unit,
  confirmLabel: String,
  onConfirm: () -> Unit,
  confirmEnabled: Boolean = true,
  dismissLabel: String = "Cancel",
  content: @Composable ColumnScope.() -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    textContentColor = MaterialTheme.colorScheme.onSurface,
    title = {
      Text(text = title, style = MaterialTheme.typography.titleLarge)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    },
    confirmButton = {
      OskhetriButton(
        text = confirmLabel,
        onClick = onConfirm,
        enabled = confirmEnabled,
        testTag = "dialog_confirm_button",
      )
    },
    dismissButton = {
      OskhetriButton(
        text = dismissLabel,
        onClick = onDismiss,
        variant = OskhetriButtonVariant.GHOST,
        testTag = "dialog_dismiss_button",
      )
    },
  )
}

@Composable
fun OskhetriLoadingState(
  label: String = "Loading store workspace...",
  modifier: Modifier = Modifier,
) {
  OskhetriCard(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircularProgressIndicator(
        modifier = Modifier.size(22.dp),
        strokeWidth = 2.5.dp,
        color = OskhetriColors.Emerald,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun OskhetriEmptyState(
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  icon: ImageVector = Icons.Outlined.Inbox,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  OskhetriCard(modifier = modifier) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.background)
          .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, contentDescription = null, tint = OskhetriColors.NeutralGrey)
      }
      Text(title, style = MaterialTheme.typography.titleMedium)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = OskhetriColors.NeutralGrey,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(Modifier.height(4.dp))
        OskhetriButton(
          text = actionLabel,
          onClick = onAction,
          variant = OskhetriButtonVariant.OUTLINE,
        )
      }
    }
  }
}

@Composable
fun OskhetriErrorState(
  title: String,
  message: String,
  modifier: Modifier = Modifier,
  retryLabel: String? = null,
  onRetry: (() -> Unit)? = null,
) {
  OskhetriCard(modifier = modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.ErrorOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
        )
        Text(title, style = MaterialTheme.typography.titleMedium)
      }
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = OskhetriColors.NeutralGrey,
      )
      if (retryLabel != null && onRetry != null) {
        OskhetriButton(
          text = retryLabel,
          onClick = onRetry,
          variant = OskhetriButtonVariant.OUTLINE,
        )
      }
    }
  }
}
