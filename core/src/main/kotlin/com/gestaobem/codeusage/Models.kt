package com.gestaobem.codeusage

enum class Provider(
  val key: String,
  val displayName: String,
) {
  COMMAND_CODE("commandCode", "Command Code"),
  GROK("grok", "Grok"),
  OPEN_CODE("openCode", "OpenCode"),
  CODEX("codex", "Codex"),
  ;

  companion object {
    fun fromKey(key: String): Provider? = values().firstOrNull { it.key == key }
  }
}

sealed class ProviderStatus {
  object Ok : ProviderStatus()

  data class NotFound(
    val path: String,
  ) : ProviderStatus()

  data class Error(
    val message: String,
  ) : ProviderStatus()
}

data class TokenTotals(
  val input: Long = 0,
  val output: Long = 0,
  val cacheRead: Long = 0,
  val cacheWrite: Long = 0,
  val reasoning: Long = 0,
) {
  fun total(): Long = input + output + cacheRead + cacheWrite + reasoning
}

data class UsageWindow(
  val costUsd: Double = 0.0,
  val tokens: TokenTotals = TokenTotals(),
  val records: Int = 0,
)

data class WindowLimit(
  val percentUsed: Double,
  val used: Double,
  val cap: Double,
  val resetAtMs: Long,
)

data class CommandCodeLimits(
  val plan: String?,
  val planId: String?,
  val status: String?,
  val usagePercent: Double,
  val creditsTotal: Double,
  val creditsRemaining: Double,
  val requestsThisPeriod: Long,
  val periodBasis: String?,
  val renewsAtMs: Long?,
  val daysToRenew: Long?,
  val fiveHour: WindowLimit?,
  val weekly: WindowLimit?,
  val fetchedAtMs: Long,
)

data class GrokLimits(
  val creditUsagePercent: Double?,
  val periodStartMs: Long,
  val periodEndMs: Long,
  val tier: String?,
  val fetchedAtMs: Long,
)

data class OpenCodeGoWindow(
  val percent: Double,
  val status: String?,
  val resetsAtMs: Long,
)

data class OpenCodeGoLimits(
  val rolling: OpenCodeGoWindow?,
  val weekly: OpenCodeGoWindow?,
  val monthly: OpenCodeGoWindow?,
  val fetchedAtMs: Long,
)

data class CodexWindow(
  val percentUsed: Double,
  val windowMinutes: Long?,
  val resetsAtMs: Long?,
)

data class CodexLimits(
  val primary: CodexWindow?,
  val secondary: CodexWindow?,
  val monthly: CodexWindow?,
  val plan: String?,
  val fetchedAtMs: Long,
)

data class ProviderUsage(
  val provider: Provider,
  val status: ProviderStatus,
  val account: String?,
  val today: UsageWindow,
  val last7d: UsageWindow,
  val last30d: UsageWindow,
  val lastRecordAtMs: Long?,
  val grok: GrokLimits?,
  val commandCode: CommandCodeLimits?,
  val openCodeGo: OpenCodeGoLimits?,
  val codex: CodexLimits?,
)

data class UsageSnapshot(
  val generatedAtMs: Long,
  val providers: List<ProviderUsage>,
) {
  fun usage(provider: Provider): ProviderUsage? = providers.firstOrNull { it.provider == provider }
}
