package com.gestaobem.codeusage

internal fun providerUsage(
  provider: Provider,
  status: ProviderStatus = ProviderStatus.Ok,
  account: String? = null,
  today: UsageWindow = UsageWindow(),
  last7d: UsageWindow = UsageWindow(),
  last30d: UsageWindow = UsageWindow(),
  lastRecordAtMs: Long? = null,
  grok: GrokLimits? = null,
  commandCode: CommandCodeLimits? = null,
  openCodeGo: OpenCodeGoLimits? = null,
  codex: CodexLimits? = null,
): ProviderUsage =
  ProviderUsage(
    provider = provider,
    status = status,
    account = account,
    today = today,
    last7d = last7d,
    last30d = last30d,
    lastRecordAtMs = lastRecordAtMs,
    grok = grok,
    commandCode = commandCode,
    openCodeGo = openCodeGo,
    codex = codex,
  )

internal fun snapshotOf(
  vararg providers: ProviderUsage,
  generatedAtMs: Long = 0L,
): UsageSnapshot = UsageSnapshot(generatedAtMs, providers.toList())

internal const val FIXED_NOW_MS = 1_789_668_000_000L // 2026-09-17T18:00:00Z
