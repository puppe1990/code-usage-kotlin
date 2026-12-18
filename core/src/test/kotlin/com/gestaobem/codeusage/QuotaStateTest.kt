package com.gestaobem.codeusage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotaStateTest {
  private val faker = seededFaker()

  @Test
  fun initialAndLoadingStates() {
    val initial = QuotaState()

    assertEquals(Provider.COMMAND_CODE, initial.harness)
    assertNull(initial.snapshot)
    assertFalse(initial.loading)
    assertNull(initial.error)

    val started = initial.refreshStarted(FIXED_NOW_MS)
    assertTrue(started.loading)
    assertEquals(FIXED_NOW_MS, started.nowMs)
  }

  @Test
  fun loadedSnapshotClearsErrorAndKeepsHarness() {
    val snapshot = snapshotOf(providerUsage(Provider.GROK), generatedAtMs = FIXED_NOW_MS)

    val state =
      QuotaState()
        .withHarness(Provider.GROK)
        .refreshStarted(FIXED_NOW_MS)
        .failed("boom", FIXED_NOW_MS)
        .loaded(snapshot, FIXED_NOW_MS + 1_000)

    assertEquals(Provider.GROK, state.harness)
    assertEquals(snapshot, state.snapshot)
    assertFalse(state.loading)
    assertNull(state.error)
    assertEquals(FIXED_NOW_MS + 1_000, state.lastLoadedAtMs)
    assertEquals(FIXED_NOW_MS + 1_000, state.nowMs)
  }

  @Test
  fun failureKeepsTheLastSnapshot() {
    val snapshot = snapshotOf(providerUsage(Provider.GROK), generatedAtMs = FIXED_NOW_MS)
    val loaded = QuotaState().loaded(snapshot, FIXED_NOW_MS)

    val failed = loaded.refreshStarted(FIXED_NOW_MS + 60_000).failed("bridge indisponível", FIXED_NOW_MS + 61_000)

    assertEquals(snapshot, failed.snapshot)
    assertEquals("bridge indisponível", failed.error)
    assertFalse(failed.loading)
  }

  @Test
  fun nextHarnessCyclesThroughEveryProvider() {
    val harnesses =
      generateSequence(Provider.COMMAND_CODE) { nextHarness(it) }
        .take(Provider.values().size + 1)
        .toList()

    assertEquals(
      listOf(Provider.COMMAND_CODE, Provider.GROK, Provider.OPEN_CODE, Provider.CODEX, Provider.COMMAND_CODE),
      harnesses,
    )
  }

  @Test
  fun withHarnessUpdatesSelection() {
    val state = QuotaState().withHarness(Provider.CODEX)

    assertEquals(Provider.CODEX, state.harness)
    assertEquals(Provider.COMMAND_CODE, state.nextHarness().harness)
  }

  @Test
  fun parsesHarnessKeysFromPreferences() {
    Provider.values().forEach { provider ->
      assertEquals(provider, parseHarness(provider.key))
      assertEquals(provider, Provider.fromKey(provider.key))
    }
    assertEquals(Provider.COMMAND_CODE, parseHarness(null))
    assertEquals(Provider.COMMAND_CODE, parseHarness(faker.randomAlpha()))
    assertNull(Provider.fromKey(faker.randomAlpha()))
  }

  @Test
  fun nextHarnessCyclesOnlyFavorites() {
    val favorites = setOf(Provider.COMMAND_CODE, Provider.CODEX)

    assertEquals(Provider.CODEX, nextHarness(Provider.COMMAND_CODE, favorites))
    assertEquals(Provider.COMMAND_CODE, nextHarness(Provider.CODEX, favorites))
    assertEquals(Provider.COMMAND_CODE, nextHarness(Provider.GROK, favorites))
    assertEquals(Provider.GROK, nextHarness(Provider.COMMAND_CODE, emptySet()))
    assertEquals(Provider.CODEX, nextHarness(Provider.CODEX, setOf(Provider.CODEX)))
  }

  @Test
  fun togglesFavoritesWithoutChangingTheActiveHarness() {
    val initial = QuotaState().withHarness(Provider.GROK)

    val once = initial.toggleFavorite(Provider.COMMAND_CODE).toggleFavorite(Provider.CODEX)
    assertEquals(setOf(Provider.COMMAND_CODE, Provider.CODEX), once.favorites)
    assertEquals(Provider.GROK, once.harness)

    val removed = once.toggleFavorite(Provider.COMMAND_CODE)
    assertEquals(setOf(Provider.CODEX), removed.favorites)
    assertEquals(Provider.CODEX, removed.nextHarness().harness)
  }

  @Test
  fun stateNextHarnessRespectsFavorites() {
    val state =
      QuotaState()
        .withHarness(Provider.COMMAND_CODE)
        .withFavorites(setOf(Provider.COMMAND_CODE, Provider.OPEN_CODE))

    assertEquals(Provider.OPEN_CODE, state.nextHarness().harness)
    assertEquals(Provider.COMMAND_CODE, state.nextHarness().nextHarness().harness)
  }

  @Test
  fun parsesAndFormatsFavoriteKeys() {
    val raw = faker.randomAlpha()
    assertTrue(parseFavorites(null).isEmpty())
    assertTrue(parseFavorites(raw).isEmpty())
    assertEquals(
      setOf(Provider.COMMAND_CODE, Provider.CODEX),
      parseFavorites("commandCode,codex"),
    )
    assertEquals(setOf(Provider.GROK), parseFavorites("bogus, grok"))
    assertEquals("commandCode,codex", formatFavorites(setOf(Provider.CODEX, Provider.COMMAND_CODE)))
    assertEquals(
      setOf(Provider.COMMAND_CODE, Provider.GROK, Provider.OPEN_CODE, Provider.CODEX),
      parseFavorites(Provider.values().joinToString(",") { it.key }),
    )
  }
}
