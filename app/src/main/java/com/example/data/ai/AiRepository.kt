package com.example.data.ai

interface AiRepository {
  val isLiveGeminiConnected: Boolean
  suspend fun askKiranaAssistant(shopName: String, prompt: String): Result<AiAssistantReply>
  suspend fun askWithContext(context: VerifiedShopAiContext, prompt: String): Result<AiAssistantReply> =
    askKiranaAssistant(context.shopName, prompt)
}

data class AiAssistantReply(
  val answer: String,
  val isPlaceholder: Boolean,
  val notice: String,
)

/**
 * Placeholder implementation used when Firebase AI Logic is not enabled.
 * Clearly labels sample responses and explains Firebase requirement.
 */
class OfflinePlaceholderAiRepository : AiRepository {
  override val isLiveGeminiConnected: Boolean = false

  override suspend fun askKiranaAssistant(
    shopName: String,
    prompt: String,
  ): Result<AiAssistantReply> {
    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isEmpty()) {
      return Result.failure(IllegalArgumentException("Enter a Kirana business question first."))
    }

    val sampleResponse = buildString {
      appendLine("[Sample Assistant Preview for $shopName]")
      appendLine()
      appendLine("Question: \"$cleanPrompt\"")
      appendLine()
      appendLine("Suggested Kirana Action Plan:")
      appendLine("1. Review fast-moving staples (Atta, Cooking Oil, Toor Dal) and keep reorder thresholds at 5+ units.")
      appendLine("2. Send polite WhatsApp Khata reminders for balances older than 14 days.")
      appendLine("3. Reconcile daily UPI + Cash drawer totals before closing.")
    }

    return Result.success(
      AiAssistantReply(
        answer = sampleResponse,
        isPlaceholder = true,
        notice = "AI Assistant is running in local preview mode. Live Gemini AI features require enabling Firebase AI Logic.",
      ),
    )
  }
}
