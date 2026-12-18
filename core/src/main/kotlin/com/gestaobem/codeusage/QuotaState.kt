package com.gestaobem.codeusage

const val REFRESH_INTERVAL_MS = 60_000L
const val ERROR_RETRY_MS = 5_000L

data class QuotaState(
  val snapshot: UsageSnapshot? = null,
  val harness: Provider = Provider.COMMAND_CODE,
  val loading: Boolean = false,
  val error: String? = null,
  val lastLoadedAtMs: Long? = null,
  val nowMs: Long = 0L,
) {
  fun refreshStarted(nowMs: Long): QuotaState = copy(loading = true, nowMs = nowMs)

  fun loaded(
    snapshot: UsageSnapshot,
    nowMs: Long,
  ): QuotaState =
    copy(
      snapshot = snapshot,
      loading = false,
      error = null,
      lastLoadedAtMs = nowMs,
      nowMs = nowMs,
    )

  fun failed(
    message: String,
    nowMs: Long,
  ): QuotaState = copy(loading = false, error = message, nowMs = nowMs)

  fun withHarness(provider: Provider): QuotaState = copy(harness = provider)

  fun nextHarness(): QuotaState = copy(harness = nextHarness(harness))
}

fun nextHarness(current: Provider): Provider {
  val all = Provider.values()
  return all[(current.ordinal + 1) % all.size]
}

fun parseHarness(raw: String?): Provider = Provider.fromKey(raw ?: "") ?: Provider.COMMAND_CODE
