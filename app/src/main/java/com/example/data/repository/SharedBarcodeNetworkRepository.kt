package com.example.data.repository

import com.example.core.i18n.AppLanguage
import com.example.core.i18n.KiranaTransliterator
import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.core.serialization.JsonCodec
import com.example.core.serialization.SimpleJsonParser
import com.example.data.local.AuditEventEntity
import com.example.data.local.CatalogInventoryDao
import com.example.data.local.Part4NetworkGovernanceDao
import com.example.data.local.PermissionKey
import com.example.data.local.ProductEntity
import com.example.data.local.SharedBarcodeCatalogEntity
import com.example.data.local.SharedCatalogStatus
import com.example.data.local.StockBatchEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockMovementType
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import kotlinx.coroutines.flow.Flow

/**
 * Strict public-only DTO for Universal Shared Barcode Network contributions.
 * Shop purchase price, selling price, margin, stock, and customer ledgers are NEVER included.
 */
data class SharedCatalogContributionInput(
  val barcode: String,
  val productName: String,
  val brand: String,
  val category: String,
  val packSize: String,
  val variantLabel: String,
  val unit: String,
  val imageUri: String = "",
  val mrpPaise: Long,
  val regionalNames: Map<AppLanguage, String> = emptyMap(),
)

data class DuplicateCheckResult(
  val isDuplicate: Boolean,
  val matchedEntry: SharedBarcodeCatalogEntity? = null,
  val reason: String? = null,
)

class SharedBarcodeNetworkRepository(
  private val part4Dao: Part4NetworkGovernanceDao,
  private val tenantDao: TenantOperationsDao,
  private val catalogDao: CatalogInventoryDao,
  private val guard: TenantAuthorizationGuard,
) {
  companion object {
    private val BARCODE_REGEX = Regex("^[A-Za-z0-9\\-]{6,20}$")
    private val PACK_SIZE_REGEX = Regex("^\\d+(\\.\\d+)?\\s*(g|gm|gms|kg|ml|l|ltr|litre|pcs|pc|pack|pkt|tab|unit|box|bottle|btl|pouch|bar|tin)$", RegexOption.IGNORE_CASE)

    fun buildDedupKey(brand: String, productName: String, packSize: String, variantLabel: String): String {
      fun clean(v: String) = v.lowercase().replace(Regex("[^a-z0-9]"), "")
      return listOf(clean(brand), clean(productName), clean(packSize), clean(variantLabel)).joinToString("|")
    }

    fun parseRegionalNames(json: String): Map<AppLanguage, String> {
      if (json.isBlank() || json == "{}") return emptyMap()
      return runCatching {
        val raw = SimpleJsonParser.parseObject(json)
        raw.entries.mapNotNull { (k, v) ->
          val lang = AppLanguage.entries.firstOrNull { it.code.equals(k, ignoreCase = true) } ?: return@mapNotNull null
          val text = v?.toString()?.trim().orEmpty()
          if (text.isBlank()) null else lang to text
        }.toMap()
      }.getOrDefault(emptyMap())
    }
  }

  fun observeSharedCatalog(): Flow<List<SharedBarcodeCatalogEntity>> = part4Dao.observeSharedCatalog()

  fun validateVariantAndPackSize(input: SharedCatalogContributionInput): String? {
    val barcode = input.barcode.trim()
    if (!BARCODE_REGEX.matches(barcode)) {
      return "Enter a valid EAN/UPC barcode (6–20 alphanumeric characters)."
    }
    if (input.productName.trim().length < 2) {
      return "Product name must be at least 2 characters."
    }
    if (input.brand.trim().isEmpty()) {
      return "Brand name is required for shared catalog verification."
    }
    if (input.packSize.trim().isEmpty() || !PACK_SIZE_REGEX.matches(input.packSize.trim())) {
      return "Enter a valid pack size with unit (e.g. 500g, 1kg, 250ml, 1L, 12pcs)."
    }
    if (input.variantLabel.trim().isEmpty()) {
      return "Specify variant label (e.g. Classic, Masala, Refill Pouch, Family Pack)."
    }
    if (input.mrpPaise <= 0L) {
      return "MRP reference must be greater than ₹0."
    }
    return null
  }

  suspend fun checkDuplicate(input: SharedCatalogContributionInput): DuplicateCheckResult {
    val cleanBarcode = input.barcode.trim()
    val existingByBarcode = part4Dao.findCatalogByBarcode(cleanBarcode)
      .firstOrNull { it.status != SharedCatalogStatus.REJECTED.name && it.status != SharedCatalogStatus.MERGED_DUPLICATE.name }
    if (existingByBarcode != null) {
      return DuplicateCheckResult(
        isDuplicate = true,
        matchedEntry = existingByBarcode,
        reason = "Barcode $cleanBarcode already exists in catalog as '${existingByBarcode.productName} (${existingByBarcode.packSize})'.",
      )
    }

    val dedupKey = buildDedupKey(input.brand, input.productName, input.packSize, input.variantLabel)
    val existingByVariant = part4Dao.findCatalogByDedupKey(dedupKey)
    if (existingByVariant != null && existingByVariant.status != SharedCatalogStatus.REJECTED.name) {
      return DuplicateCheckResult(
        isDuplicate = true,
        matchedEntry = existingByVariant,
        reason = "Product variant '${input.brand} ${input.productName} ${input.packSize} (${input.variantLabel})' already exists.",
      )
    }
    return DuplicateCheckResult(isDuplicate = false)
  }

  suspend fun submitContribution(
    actorUserId: String,
    shopId: String,
    input: SharedCatalogContributionInput,
    allowDuplicateRecordAsMerged: Boolean = false,
  ): Result<SharedBarcodeCatalogEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    validateVariantAndPackSize(input)?.let { throw IllegalArgumentException(it) }

    val dup = checkDuplicate(input)
    if (dup.isDuplicate && !allowDuplicateRecordAsMerged) {
      throw IllegalArgumentException(dup.reason ?: "Duplicate shared catalog entry detected.")
    }

    val now = System.currentTimeMillis()
    val cleanRegional = input.regionalNames
      .filterValues { it.isNotBlank() }
      .entries
      .associate { it.key.code to it.value.trim() }

    val entry = SharedBarcodeCatalogEntity(
      id = IdGenerator.newUuid(),
      barcode = input.barcode.trim(),
      productName = input.productName.trim(),
      brand = input.brand.trim(),
      category = input.category.trim().ifEmpty { "Staples" },
      packSize = input.packSize.trim(),
      variantLabel = input.variantLabel.trim(),
      unit = input.unit.trim().ifEmpty { "pcs" },
      imageUri = input.imageUri.trim(),
      mrpPaise = input.mrpPaise,
      regionalNamesJson = JsonCodec.encode(cleanRegional, pretty = false),
      normalizedDedupKey = buildDedupKey(input.brand, input.productName, input.packSize, input.variantLabel),
      status = if (dup.isDuplicate) SharedCatalogStatus.MERGED_DUPLICATE.name else SharedCatalogStatus.PENDING_MODERATION.name,
      catalogVersion = 1,
      contributedByShopId = shopId,
      contributedByUserId = actorUserId,
      moderationNotes = if (dup.isDuplicate) dup.reason.orEmpty() else "Submitted for community verification",
      duplicateOfId = dup.matchedEntry?.id,
      cachedOffline = true,
      createdAt = now,
      updatedAt = now,
    )
    part4Dao.upsertSharedCatalogEntry(entry)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "SHARED_CATALOG_CONTRIBUTION",
        entityType = "shared_barcode_catalog",
        entityId = entry.id,
        summary = "Contributed ${entry.productName} (${entry.barcode}, MRP ₹${entry.mrpPaise / 100.0}) -> ${entry.status}",
        createdAt = now,
      ),
    )
    entry
  }

  suspend fun moderateContribution(
    moderatorUserId: String,
    shopId: String,
    entryId: String,
    approve: Boolean,
    notes: String = "",
  ): Result<SharedBarcodeCatalogEntity> = runCatching {
    guard.authorize(moderatorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    val existing = part4Dao.findCatalogEntry(entryId)
      ?: throw IllegalArgumentException("Catalog contribution not found.")
    if (existing.status == SharedCatalogStatus.MERGED_DUPLICATE.name && approve) {
      throw IllegalArgumentException("Duplicate entry cannot be verified; use primary entry instead.")
    }
    val now = System.currentTimeMillis()
    val updated = existing.copy(
      status = if (approve) SharedCatalogStatus.VERIFIED.name else SharedCatalogStatus.REJECTED.name,
      catalogVersion = existing.catalogVersion + 1,
      verifiedByUserId = moderatorUserId,
      moderationNotes = notes.trim().ifEmpty {
        if (approve) "Verified variant, barcode & MRP reference" else "Rejected during moderation"
      },
      cachedOffline = true,
      updatedAt = now,
    )
    part4Dao.upsertSharedCatalogEntry(updated)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = moderatorUserId,
        action = if (approve) "SHARED_CATALOG_VERIFIED" else "SHARED_CATALOG_REJECTED",
        entityType = "shared_barcode_catalog",
        entityId = updated.id,
        summary = "${updated.productName} v${updated.catalogVersion} -> ${updated.status}",
        createdAt = now,
      ),
    )
    updated
  }

  suspend fun addOrUpdateRegionalName(
    actorUserId: String,
    shopId: String,
    entryId: String,
    language: AppLanguage,
    localizedName: String,
  ): Result<SharedBarcodeCatalogEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    val cleanText = localizedName.trim()
    require(cleanText.isNotEmpty()) { "Enter localized product name." }
    val existing = part4Dao.findCatalogEntry(entryId)
      ?: throw IllegalArgumentException("Catalog entry not found.")
    val merged = parseRegionalNames(existing.regionalNamesJson).toMutableMap()
    merged[language] = cleanText
    val encoded = JsonCodec.encode(merged.entries.associate { it.key.code to it.value }, pretty = false)
    val updated = existing.copy(
      regionalNamesJson = encoded,
      catalogVersion = existing.catalogVersion + 1,
      updatedAt = System.currentTimeMillis(),
    )
    part4Dao.upsertSharedCatalogEntry(updated)
    updated
  }

  /**
   * Adopts ONLY public verified metadata from the shared catalog into the calling shop's private
   * inventory table. The merchant explicitly supplies their own private purchase cost, selling price,
   * and stock quantity — keeping shop economics isolated.
   */
  suspend fun adoptVerifiedEntryToPrivateShop(
    actorUserId: String,
    shopId: String,
    entryId: String,
    sku: String,
    privatePurchaseCostPaise: Long,
    privateSellingPricePaise: Long,
    openingStockMilli: Long,
  ): Result<ProductEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    val entry = part4Dao.findCatalogEntry(entryId)
      ?: throw IllegalArgumentException("Shared catalog entry not found.")
    require(entry.status == SharedCatalogStatus.VERIFIED.name) {
      "Only verified shared catalog entries can be imported into your store catalog."
    }
    require(privatePurchaseCostPaise >= 0L && privateSellingPricePaise > 0L) {
      "Provide valid private purchase cost and selling price."
    }
    val now = System.currentTimeMillis()
    val productId = IdGenerator.newUuid()
    val cleanSku = sku.trim().uppercase().ifEmpty { "SH-${entry.barcode.takeLast(6)}" }
    val product = ProductEntity(
      id = productId,
      shopId = shopId,
      sku = cleanSku,
      barcode = entry.barcode,
      name = "${entry.productName} ${entry.packSize}".trim(),
      category = entry.category,
      brand = entry.brand,
      packSize = entry.packSize,
      unit = entry.unit,
      purchaseCostPaise = privatePurchaseCostPaise,
      mrpPaise = entry.mrpPaise,
      sellingPricePaise = privateSellingPricePaise,
      imageUri = entry.imageUri,
      stockQty = openingStockMilli / 1000.0,
      syncStatus = SyncStatus.PENDING.name,
      createdAt = now,
      updatedAt = now,
    )
    tenantDao.upsertProduct(product)
    if (openingStockMilli > 0L) {
      val batch = StockBatchEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        productId = productId,
        batchNumber = "OPEN-${cleanSku.take(6)}",
        purchaseCostPaise = privatePurchaseCostPaise,
        qtyInitialMilli = openingStockMilli,
        qtyRemainingMilli = openingStockMilli,
        receivedAt = now,
      )
      catalogDao.upsertBatch(batch)
      catalogDao.insertMovement(
        StockMovementEntity(
          id = IdGenerator.newUuid(),
          shopId = shopId,
          productId = productId,
          productName = product.name,
          batchId = batch.id,
          movementType = StockMovementType.OPENING.name,
          deltaMilli = openingStockMilli,
          balanceAfterMilli = openingStockMilli,
          referenceType = "shared_catalog_import",
          referenceId = entry.id,
          reason = "Adopted from Verified Shared Catalog v${entry.catalogVersion}",
          actorUserId = actorUserId,
          createdAt = now,
        ),
      )
    }
    product
  }

  fun searchSharedCatalogOffline(
    entries: List<SharedBarcodeCatalogEntity>,
    query: String,
    includePending: Boolean = true,
  ): List<SharedBarcodeCatalogEntity> {
    val pool = if (includePending) entries else entries.filter { it.status == SharedCatalogStatus.VERIFIED.name }
    if (query.isBlank()) return pool
    return pool.filter { entry ->
      val regionalTexts = parseRegionalNames(entry.regionalNamesJson).values.toTypedArray()
      KiranaTransliterator.matchesRegionalQuery(
        query,
        entry.barcode,
        entry.productName,
        entry.brand,
        entry.category,
        entry.packSize,
        entry.variantLabel,
        *regionalTexts,
      )
    }
  }
}
