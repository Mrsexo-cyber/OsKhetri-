package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GrowthCommsCashDao {
  // WhatsApp Templates & Quick Replies
  @Query("SELECT * FROM whatsapp_templates WHERE shop_id = :shopId ORDER BY is_quick_reply ASC, updated_at DESC")
  fun observeWhatsAppTemplates(shopId: String): Flow<List<WhatsAppTemplateEntity>>

  @Query("SELECT * FROM whatsapp_templates WHERE shop_id = :shopId")
  suspend fun getWhatsAppTemplatesSnapshot(shopId: String): List<WhatsAppTemplateEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertWhatsAppTemplate(template: WhatsAppTemplateEntity)

  @Query("DELETE FROM whatsapp_templates WHERE shop_id = :shopId AND id = :templateId")
  suspend fun deleteWhatsAppTemplate(shopId: String, templateId: String)

  // WhatsApp Communication History
  @Query("SELECT * FROM whatsapp_message_logs WHERE shop_id = :shopId ORDER BY created_at DESC LIMIT 250")
  fun observeWhatsAppLogs(shopId: String): Flow<List<WhatsAppMessageLogEntity>>

  @Query("SELECT * FROM whatsapp_message_logs WHERE shop_id = :shopId ORDER BY created_at DESC")
  suspend fun getWhatsAppLogsSnapshot(shopId: String): List<WhatsAppMessageLogEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertWhatsAppLog(log: WhatsAppMessageLogEntity)

  // Customer Rewards, Points & Targeted Offers
  @Query("SELECT * FROM customer_reward_offers WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observeCustomerRewards(shopId: String): Flow<List<CustomerRewardOfferEntity>>

  @Query("SELECT * FROM customer_reward_offers WHERE shop_id = :shopId AND customer_id = :customerId ORDER BY created_at DESC")
  suspend fun getCustomerRewards(shopId: String, customerId: String): List<CustomerRewardOfferEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCustomerRewardOffer(entry: CustomerRewardOfferEntity)

  // Cash Drawer Sessions & Cash/Expense Ledger
  @Query("SELECT * FROM cash_drawer_sessions WHERE shop_id = :shopId ORDER BY business_date DESC, opened_at DESC")
  fun observeCashDrawerSessions(shopId: String): Flow<List<CashDrawerSessionEntity>>

  @Query("SELECT * FROM cash_drawer_sessions WHERE shop_id = :shopId AND business_date = :businessDate LIMIT 1")
  suspend fun findCashDrawerByDate(shopId: String, businessDate: String): CashDrawerSessionEntity?

  @Query("SELECT * FROM cash_drawer_sessions WHERE shop_id = :shopId AND id = :sessionId LIMIT 1")
  suspend fun findCashDrawerById(shopId: String, sessionId: String): CashDrawerSessionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCashDrawerSession(session: CashDrawerSessionEntity)

  @Query("SELECT * FROM cash_ledger_entries WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observeCashLedgerEntries(shopId: String): Flow<List<CashLedgerEntryEntity>>

  @Query("SELECT * FROM cash_ledger_entries WHERE shop_id = :shopId ORDER BY created_at DESC")
  suspend fun getCashLedgerSnapshot(shopId: String): List<CashLedgerEntryEntity>

  @Query("SELECT * FROM cash_ledger_entries WHERE shop_id = :shopId AND idempotency_key = :key LIMIT 1")
  suspend fun findCashEntryByIdempotencyKey(shopId: String, key: String): CashLedgerEntryEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCashLedgerEntry(entry: CashLedgerEntryEntity)
}
