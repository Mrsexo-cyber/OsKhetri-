package com.example.core.security

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object IdGenerator {
  fun newUuid(): String = UUID.randomUUID().toString()

  fun newShopCode(shopName: String): String {
    val prefix = shopName.uppercase()
      .filter { it.isLetterOrDigit() }
      .take(4)
      .ifEmpty { "KRN" }
    val suffix = (1000..9999).random()
    return "$prefix-$suffix"
  }

  fun newReferenceNumber(prefix: String): String {
    val randomPart = (100000..999999).random()
    return "$prefix-${System.currentTimeMillis() % 1000000}-$randomPart"
  }
}

object PasswordHasher {
  private const val ITERATIONS = 65_536
  private const val KEY_LENGTH_BITS = 256
  private const val ALGORITHM = "PBKDF2WithHmacSHA256"
  private val secureRandom = SecureRandom()

  data class SaltedHash(val hashHex: String, val saltHex: String)

  fun hashPassword(password: String): SaltedHash {
    val salt = ByteArray(16)
    secureRandom.nextBytes(salt)
    val hash = deriveKey(password.toCharArray(), salt)
    return SaltedHash(hashHex = hash.toHex(), saltHex = salt.toHex())
  }

  fun verifyPassword(password: String, expectedHashHex: String, saltHex: String): Boolean {
    val salt = hexToBytes(saltHex) ?: return false
    val expected = hexToBytes(expectedHashHex) ?: return false
    val actual = deriveKey(password.toCharArray(), salt)
    return MessageDigest.isEqual(actual, expected)
  }

  private fun deriveKey(chars: CharArray, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
    return try {
      SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
    }
  }
}

object TokenGenerator {
  private val secureRandom = SecureRandom()

  fun newSessionToken(): String {
    val bytes = ByteArray(32)
    secureRandom.nextBytes(bytes)
    return bytes.toHex()
  }

  fun newNumericCode(digits: Int = 6): String {
    val bound = Math.pow(10.0, digits.toDouble()).toInt()
    val value = secureRandom.nextInt(bound)
    return value.toString().padStart(digits, '0')
  }

  fun sha256(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.toHex()
  }
}

/**
 * RFC 6238 TOTP (30-second time step, HMAC-SHA1, 6 digits).
 */
object TotpAuthenticator {
  private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
  private const val TIME_STEP_SECONDS = 30L
  private val secureRandom = SecureRandom()

  fun generateSecret(length: Int = 16): String {
    return buildString(length) {
      repeat(length) {
        append(BASE32_ALPHABET[secureRandom.nextInt(BASE32_ALPHABET.length)])
      }
    }
  }

  fun generateRecoveryCodes(count: Int = 6): List<String> {
    return (1..count).map {
      val left = TokenGenerator.newNumericCode(4)
      val right = TokenGenerator.newNumericCode(4)
      "$left-$right"
    }
  }

  fun currentCode(secret: String, timeMillis: Long = System.currentTimeMillis()): String {
    val counter = (timeMillis / 1000L) / TIME_STEP_SECONDS
    return generateOtpForCounter(secret, counter)
  }

  fun verifyCode(
    secret: String,
    code: String,
    timeMillis: Long = System.currentTimeMillis(),
    windowSteps: Int = 1,
  ): Boolean {
    val cleanCode = code.trim()
    if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) return false
    val currentCounter = (timeMillis / 1000L) / TIME_STEP_SECONDS
    for (offset in -windowSteps..windowSteps) {
      if (generateOtpForCounter(secret, currentCounter + offset) == cleanCode) {
        return true
      }
    }
    return false
  }

  internal fun generateOtpForCounter(base32Secret: String, counter: Long): String {
    val key = decodeBase32(base32Secret)
    val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
    val mac = Mac.getInstance("HmacSHA1").apply {
      init(SecretKeySpec(key, "HmacSHA1"))
    }
    val hash = mac.doFinal(counterBytes)
    val offset = hash.last().toInt() and 0x0F
    val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
      ((hash[offset + 1].toInt() and 0xFF) shl 16) or
      ((hash[offset + 2].toInt() and 0xFF) shl 8) or
      (hash[offset + 3].toInt() and 0xFF)
    val otp = binary % 1_000_000
    return otp.toString().padStart(6, '0')
  }

  private fun decodeBase32(input: String): ByteArray {
    val clean = input.uppercase().filter { it in BASE32_ALPHABET }
    if (clean.isEmpty()) return ByteArray(10)
    val out = ArrayList<Byte>((clean.length * 5) / 8)
    var buffer = 0
    var bitsLeft = 0
    for (ch in clean) {
      val value = BASE32_ALPHABET.indexOf(ch)
      buffer = (buffer shl 5) or value
      bitsLeft += 5
      if (bitsLeft >= 8) {
        out.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
        bitsLeft -= 8
      }
    }
    return out.toByteArray()
  }
}

object Validators {
  private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
  private val PHONE_REGEX = Regex("^[0-9]{10}$")

  fun validateEmail(email: String): String? {
    val trimmed = email.trim()
    return when {
      trimmed.isEmpty() -> "Email is required"
      !EMAIL_REGEX.matches(trimmed) -> "Enter a valid email address"
      else -> null
    }
  }

  fun validateIndianPhone(phone: String): String? {
    val digits = phone.filter { it.isDigit() }.takeLast(10)
    return if (PHONE_REGEX.matches(digits)) null else "Enter a valid 10-digit mobile number"
  }

  fun validatePassword(password: String): String? = when {
    password.length < 8 -> "Password must be at least 8 characters"
    !password.any { it.isDigit() } -> "Include at least one number"
    !password.any { it.isLetter() } -> "Include at least one letter"
    else -> null
  }
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

private fun hexToBytes(hex: String): ByteArray? {
  if (hex.length % 2 != 0) return null
  return try {
    ByteArray(hex.length / 2) { idx ->
      hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
  } catch (_: NumberFormatException) {
    null
  }
}
