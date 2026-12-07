package com.example.core.network

import com.example.data.local.NetworkMerchantProfileEntity
import com.example.data.local.NetworkNodeType
import com.example.data.local.ShopEntity
import java.net.InetAddress
import java.net.URL

sealed interface BackendSyncResult<out T> {
  data class Success<T>(val data: T) : BackendSyncResult<T>
  data class BackendNotConfigured(val reason: String) : BackendSyncResult<Nothing>
  data class Failure(val message: String) : BackendSyncResult<Nothing>
}

data class NetworkStockQuote(
  val merchantId: String,
  val shopCode: String,
  val businessName: String,
  val city: String,
  val productSummary: String,
  val availableForExchange: Boolean,
  val deliverySupported: Boolean,
  val syncedAt: Long,
)

/**
 * Server-backed adapter interface for Kirana-to-Kirana merchant discovery,
 * opt-in availability, distributor directory, and aggregated demand feeds.
 * Implementations MUST never fabricate fake nearby shops or fake availability.
 */
interface KiranaNetworkBackendAdapter {
  val isServerConfigured: Boolean

  suspend fun fetchParticipatingNodes(
    city: String,
    state: String,
    radiusKm: Int,
    includeDistributors: Boolean = true,
  ): BackendSyncResult<List<NetworkMerchantProfileEntity>>

  suspend fun queryOptInStockAvailability(
    query: String,
    city: String,
  ): BackendSyncResult<List<NetworkStockQuote>>

  suspend fun registerOptInStore(
    shop: ShopEntity,
    optInStockSummary: String,
  ): BackendSyncResult<NetworkMerchantProfileEntity>
}

/**
 * Default adapter when no live OSKHETRI Network backend endpoint is provisioned.
 * Explicitly reports unconfigured backend state rather than inventing mock stores.
 */
class UnconfiguredKiranaNetworkAdapter : KiranaNetworkBackendAdapter {
  override val isServerConfigured: Boolean = false

  override suspend fun fetchParticipatingNodes(
    city: String,
    state: String,
    radiusKm: Int,
    includeDistributors: Boolean,
  ): BackendSyncResult<List<NetworkMerchantProfileEntity>> {
    return BackendSyncResult.BackendNotConfigured(
      "Live Kirana Network server endpoint is not configured yet. Connect an authorized OSKHETRI Network server URL to discover verified nearby stores and distributors.",
    )
  }

  override suspend fun queryOptInStockAvailability(
    query: String,
    city: String,
  ): BackendSyncResult<List<NetworkStockQuote>> {
    return BackendSyncResult.BackendNotConfigured(
      "Opt-in availability lookup requires a live OSKHETRI Network server connection.",
    )
  }

  override suspend fun registerOptInStore(
    shop: ShopEntity,
    optInStockSummary: String,
  ): BackendSyncResult<NetworkMerchantProfileEntity> {
    if (!shop.networkDiscoverable) {
      return BackendSyncResult.Failure("Enable store network discoverability before registering.")
    }
    return BackendSyncResult.BackendNotConfigured(
      "Opt-in preferences saved locally for ${shop.name}. Live server publishing will activate once the OSKHETRI Network endpoint is connected.",
    )
  }
}

object NetworkUrlSecurityValidator {
  fun validatePublicHttpsEndpoint(rawUrl: String): Result<URL> = runCatching {
    val parsed = URL(rawUrl.trim())
    require(parsed.protocol.equals("https", ignoreCase = true)) {
      "Only HTTPS network endpoints are permitted."
    }
    val host = parsed.host.lowercase()
    require(host.isNotBlank()) { "Endpoint host is missing." }
    require(host != "localhost" && !host.endsWith(".local")) {
      "Localhost and private .local hosts are blocked."
    }
    val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
    if (addr != null) {
      require(!addr.isLoopbackAddress && !addr.isSiteLocalAddress && !addr.isLinkLocalAddress && !addr.isAnyLocalAddress) {
        "Loopback, private RFC1918, and link-local IP addresses are blocked."
      }
    }
    parsed
  }
}
