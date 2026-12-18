package com.gestaobem.codeusage

const val REFRESH_INTERVAL_MS = 60_000L
const val ERROR_RETRY_MS = 5_000L

data class QuotaState(
  val snapshot: UsageSnapshot? = null,
  val harness: Provider = Provider.COMMAND_CODE,
  val favorites: Set<Provider> = emptySet(),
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

  fun withFavorites(favorites: Set<Provider>): QuotaState = copy(favorites = favorites)

  fun toggleFavorite(provider: Provider): QuotaState =
    copy(
      favorites =
        if (provider in favorites) {
          favorites - provider
        } else {
          favorites + provider
        },
    )

  fun nextHarness(): QuotaState = copy(harness = nextHarness(harness, favorites))
}

fun nextHarness(
  current: Provider,
  favorites: Set<Provider> = emptySet(),
): Provider {
  val pool =
    if (favorites.isEmpty()) {
      Provider.values().toList()
    } else {
      Provider.values().filter { it in favorites }
    }
  if (pool.isEmpty()) return current
  return pool[(pool.indexOf(current) + 1) % pool.size]
}

fun parseHarness(raw: String?): Provider = Provider.fromKey(raw ?: "") ?: Provider.COMMAND_CODE

fun parseFavorites(raw: String?): Set<Provider> =
  raw
    .orEmpty()
    .split(",")
    .map { Provider.fromKey(it.trim()) }
    .filterNotNull()
    .toSet()

fun formatFavorites(favorites: Set<Provider>): String =
  Provider.values().filter { it in favorites }.joinToString(",") { it.key }
