package com.example.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalOskhetriCopy
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriBrandMark
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.AuthUiState
import com.example.ui.viewmodel.BannerNotice

@Composable
fun AuthScreen(
  authState: AuthUiState.Unauthenticated,
  isBusy: Boolean,
  notice: BannerNotice?,
  onDismissNotice: () -> Unit,
  onLogin: (email: String, password: String, twoFactorCode: String?) -> Unit,
  onSignup: (
    fullName: String,
    email: String,
    phone: String,
    password: String,
    shopName: String,
    city: String,
    state: String,
  ) -> Unit,
  onRequestReset: (email: String) -> Unit,
  onResetPassword: (token: String, newPassword: String) -> Unit,
) {
  val copy = LocalOskhetriCopy.current
  var selectedTab by rememberSaveable { mutableIntStateOf(0) }

  // Login state
  var loginEmail by rememberSaveable { mutableStateOf("") }
  var loginPassword by rememberSaveable { mutableStateOf("") }
  var twoFactorCode by rememberSaveable { mutableStateOf("") }

  // Signup state
  var fullName by rememberSaveable { mutableStateOf("") }
  var signupEmail by rememberSaveable { mutableStateOf("") }
  var signupPhone by rememberSaveable { mutableStateOf("") }
  var signupPassword by rememberSaveable { mutableStateOf("") }
  var shopName by rememberSaveable { mutableStateOf("") }
  var city by rememberSaveable { mutableStateOf("Bengaluru") }
  var stateName by rememberSaveable { mutableStateOf("Karnataka") }

  // Password reset state
  var resetEmail by rememberSaveable { mutableStateOf("") }
  var resetCode by rememberSaveable { mutableStateOf("") }
  var newPassword by rememberSaveable { mutableStateOf("") }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding()
      .padding(16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 520.dp)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OskhetriBrandMark()
        OskhetriStatusBadge(text = "PART 1 FOUNDATION", highlighted = true)
      }

      Text(
        text = copy.brandSubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = OskhetriColors.NeutralGrey,
      )

      if (notice != null) {
        OskhetriNotificationBanner(
          message = notice.message,
          tone = notice.tone,
          onDismiss = onDismissNotice,
        )
      }

      OskhetriCard {
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = MaterialTheme.colorScheme.surface,
          contentColor = OskhetriColors.Emerald,
          indicator = { tabPositions ->
            TabRowDefaults.SecondaryIndicator(
              modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
              color = OskhetriColors.Emerald,
            )
          },
        ) {
          Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Sign In") })
          Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Create Store") })
          Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Reset") })
        }

        Spacer(Modifier.height(16.dp))

        when (selectedTab) {
          0 -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Text(copy.loginTitle, style = MaterialTheme.typography.titleLarge)
              OskhetriTextField(
                value = loginEmail,
                onValueChange = { loginEmail = it },
                label = "Email",
                placeholder = "owner@kirana.in",
                leadingIcon = Icons.Outlined.Email,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                testTag = "login_email_input",
              )
              OskhetriTextField(
                value = loginPassword,
                onValueChange = { loginPassword = it },
                label = "Password",
                leadingIcon = Icons.Outlined.Lock,
                visualTransformation = PasswordVisualTransformation(),
                testTag = "login_password_input",
              )
              if (authState.twoFactorChallengeEmail != null) {
                OskhetriNotificationBanner(
                  message = buildString {
                    append("2FA required for ${authState.twoFactorChallengeEmail}.")
                    authState.twoFactorHintCode?.let { append(" Current TOTP: $it") }
                  },
                  tone = NoticeTone.INFO,
                )
                OskhetriTextField(
                  value = twoFactorCode,
                  onValueChange = { twoFactorCode = it },
                  label = "6-digit 2FA or Recovery Code",
                  leadingIcon = Icons.Outlined.Security,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  testTag = "login_2fa_input",
                )
              }
              OskhetriButton(
                text = if (authState.twoFactorChallengeEmail != null) "Verify & Sign In" else "Sign In",
                onClick = { onLogin(loginEmail, loginPassword, twoFactorCode.ifBlank { null }) },
                isLoading = isBusy,
                modifier = Modifier.fillMaxWidth(),
                testTag = "login_submit_button",
              )
            }
          }

          1 -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Text(copy.signupTitle, style = MaterialTheme.typography.titleLarge)
              Text(
                text = "Creates an Owner account, primary Kirana store, Starter subscription, and offline SQLite workspace.",
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
              OskhetriTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = "Owner Full Name",
                placeholder = "Ramesh Gupta",
                leadingIcon = Icons.Outlined.Person,
                testTag = "signup_name_input",
              )
              OskhetriTextField(
                value = signupEmail,
                onValueChange = { signupEmail = it },
                label = "Email Address",
                placeholder = "ramesh@guptakirana.in",
                leadingIcon = Icons.Outlined.Email,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                testTag = "signup_email_input",
              )
              OskhetriTextField(
                value = signupPhone,
                onValueChange = { signupPhone = it },
                label = "10-Digit Mobile",
                placeholder = "9876543210",
                leadingIcon = Icons.Outlined.Phone,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                testTag = "signup_phone_input",
              )
              OskhetriTextField(
                value = signupPassword,
                onValueChange = { signupPassword = it },
                label = "Password (8+ chars, letter + digit)",
                leadingIcon = Icons.Outlined.Lock,
                visualTransformation = PasswordVisualTransformation(),
                testTag = "signup_password_input",
              )
              OskhetriTextField(
                value = shopName,
                onValueChange = { shopName = it },
                label = "Kirana Store Name",
                placeholder = "Gupta Super Mart",
                leadingIcon = Icons.Outlined.Storefront,
                testTag = "signup_shop_input",
              )
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                  OskhetriTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = "City",
                    testTag = "signup_city_input",
                  )
                }
                Box(Modifier.weight(1f)) {
                  OskhetriTextField(
                    value = stateName,
                    onValueChange = { stateName = it },
                    label = "State",
                    testTag = "signup_state_input",
                  )
                }
              }
              OskhetriButton(
                text = "Create Owner Account & Store",
                onClick = {
                  onSignup(fullName, signupEmail, signupPhone, signupPassword, shopName, city, stateName)
                },
                isLoading = isBusy,
                modifier = Modifier.fillMaxWidth(),
                testTag = "signup_submit_button",
              )
            }
          }

          else -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("Forgot & Reset Password", style = MaterialTheme.typography.titleLarge)
              OskhetriTextField(
                value = resetEmail,
                onValueChange = { resetEmail = it },
                label = "Account Email",
                leadingIcon = Icons.Outlined.Email,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                testTag = "forgot_email_input",
              )
              OskhetriButton(
                text = "Generate Reset Code",
                onClick = { onRequestReset(resetEmail) },
                variant = OskhetriButtonVariant.OUTLINE,
                isLoading = isBusy,
                modifier = Modifier.fillMaxWidth(),
                testTag = "forgot_request_button",
              )
              if (authState.resetCodePreview != null) {
                OskhetriNotificationBanner(
                  message = "Active reset token: ${authState.resetCodePreview}",
                  tone = NoticeTone.SUCCESS,
                )
              }
              OskhetriTextField(
                value = resetCode,
                onValueChange = { resetCode = it },
                label = "6-Digit Reset Code",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                testTag = "reset_code_input",
              )
              OskhetriTextField(
                value = newPassword,
                onValueChange = { newPassword = it },
                label = "New Password",
                visualTransformation = PasswordVisualTransformation(),
                testTag = "reset_new_password_input",
              )
              OskhetriButton(
                text = "Reset Password & Revoke Sessions",
                onClick = { onResetPassword(resetCode, newPassword) },
                isLoading = isBusy,
                modifier = Modifier.fillMaxWidth(),
                testTag = "reset_submit_button",
              )
            }
          }
        }
      }
    }
  }
}
