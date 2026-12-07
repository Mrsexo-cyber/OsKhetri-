package com.example

import com.example.core.security.PasswordHasher
import com.example.core.security.TokenGenerator
import com.example.core.security.TotpAuthenticator
import com.example.core.security.Validators
import com.example.data.ai.OfflinePlaceholderAiRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndAuthUnitTest {

  @Test
  fun `pbkdf2 hashes with unique salts and verifies correctly`() {
    val first = PasswordHasher.hashPassword("Kirana@2026")
    val second = PasswordHasher.hashPassword("Kirana@2026")

    assertNotEquals(first.saltHex, second.saltHex)
    assertNotEquals(first.hashHex, second.hashHex)
    assertTrue(PasswordHasher.verifyPassword("Kirana@2026", first.hashHex, first.saltHex))
    assertFalse(PasswordHasher.verifyPassword("WrongPass1", first.hashHex, first.saltHex))
  }

  @Test
  fun `session token sha256 digest is deterministic and distinct from raw token`() {
    val raw = TokenGenerator.newSessionToken()
    val hash1 = TokenGenerator.sha256(raw)
    val hash2 = TokenGenerator.sha256(raw)

    assertNotEquals(raw, hash1)
    assertEquals(hash1, hash2)
    assertEquals(64, hash1.length)
  }

  @Test
  fun `rfc6238 totp generates and validates 6-digit codes within drift window`() {
    val secret = TotpAuthenticator.generateSecret()
    val fixedNow = 1_765_000_000_000L
    val code = TotpAuthenticator.currentCode(secret, fixedNow)

    assertEquals(6, code.length)
    assertTrue(code.all { it.isDigit() })
    assertTrue(TotpAuthenticator.verifyCode(secret, code, fixedNow))
    assertTrue(TotpAuthenticator.verifyCode(secret, code, fixedNow + 29_000L))
    assertFalse(TotpAuthenticator.verifyCode(secret, "000000", fixedNow + 600_000L))
  }

  @Test
  fun `validators enforce email, 10-digit indian phone, and password strength`() {
    assertNull(Validators.validateEmail("owner@oskhetri.in"))
    assertNotNull(Validators.validateEmail("bad-email"))

    assertNull(Validators.validateIndianPhone("+91 9876543210"))
    assertNotNull(Validators.validateIndianPhone("12345"))

    assertNull(Validators.validatePassword("Strong123"))
    assertNotNull(Validators.validatePassword("short"))
    assertNotNull(Validators.validatePassword("NoDigitsHere"))
  }

  @Test
  fun `offline placeholder ai repository labels sample responses clearly`() = runTest {
    val repo = OfflinePlaceholderAiRepository()
    assertFalse(repo.isLiveGeminiConnected)

    val result = repo.askKiranaAssistant("Gupta Mart", "Top staples to stock?")
    assertTrue(result.isSuccess)
    val reply = result.getOrThrow()
    assertTrue(reply.isPlaceholder)
    assertTrue(reply.answer.contains("Sample Assistant Preview"))
    assertTrue(reply.notice.contains("Firebase"))
  }
}
