package com.gestaobem.codeusage

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotJsonTest {
  private val faker = seededFaker(20261110L)

  private fun fullSnapshot(): JSONObject {
    val now = FIXED_NOW_MS
    val account = faker.randomAlpha()
    val generated = now - faker.random.nextInt(1, 120) * 60_000L
    val tokens =
      JSONObject()
        .put(
          "input",
          3_000,
        ).put("output", 300)
        .put("cacheRead", 150)
        .put("cacheWrite", 30)
        .put("reasoning", 0)

    val commandCode =
      JSONObject()
        .put("plan", "GOAT")
        .put("planId", "individual-goat")
        .put("status", "active")
        .put("usagePercent", 45.7)
        .put("creditsTotal", 70.0)
        .put("creditsRemaining", 38.5)
        .put("requestsThisPeriod", 7_776)
        .put("periodBasis", "billing-period")
        .put("renewsAtMs", now + 23 * 86_400_000L)
        .put("daysToRenew", 23)
        .put(
          "fiveHour",
          JSONObject().put("percentUsed", 10.2).put("used", 1.0).put("cap", 14.0).put(
            "resetAtMs",
            now + 3_600_000,
          ),
        ).put(
          "weekly",
          JSONObject().put("percentUsed", 1.9).put("used", 0.6).put("cap", 35.0).put(
            "resetAtMs",
            now + 86_400_000,
          ),
        ).put("fetchedAtMs", now - 47 * 60_000L)

    val provider =
      JSONObject()
        .put("provider", "commandCode")
        .put("status", JSONObject().put("state", "ok"))
        .put("account", account)
        .put("today", JSONObject().put("costUsd", 0.3).put("tokens", tokens).put("records", 2))
        .put("last7d", JSONObject().put("costUsd", 0.35).put("tokens", tokens).put("records", 3))
        .put("last30d", JSONObject().put("costUsd", 1.35).put("tokens", tokens).put("records", 4))
        .put("lastRecordAtMs", now - 47 * 60_000L)
        .put("commandCode", commandCode)

    val grok =
      JSONObject()
        .put("creditUsagePercent", JSONObject.NULL)
        .put("periodStartMs", now)
        .put("periodEndMs", now + 7 * 86_400_000L)
        .put("tier", "SuperGrok Plus")
        .put("fetchedAtMs", now)

    val codex =
      JSONObject()
        .put(
          "primary",
          JSONObject().put("percentUsed", 18.0).put("windowMinutes", 300).put(
            "resetsAtMs",
            now + 3_600_000,
          ),
        ).put("plan", "plus")
        .put("fetchedAtMs", now)

    val providers =
      JSONArray()
        .put(provider)
        .put(
          JSONObject()
            .put("provider", "grok")
            .put("status", JSONObject().put("state", "ok"))
            .put("today", JSONObject().put("costUsd", 0.0).put("tokens", JSONObject()).put("records", 0))
            .put("last7d", JSONObject())
            .put("last30d", JSONObject())
            .put("grok", grok),
        ).put(
          JSONObject()
            .put("provider", "openCode")
            .put("status", JSONObject().put("state", "notFound").put("path", "/missing.db"))
            .put("today", JSONObject())
            .put("last7d", JSONObject())
            .put("last30d", JSONObject()),
        ).put(
          JSONObject()
            .put("provider", "codex")
            .put("status", JSONObject().put("state", "error").put("message", "boom"))
            .put("today", JSONObject())
            .put("last7d", JSONObject())
            .put("last30d", JSONObject())
            .put("codex", codex),
        )

    return JSONObject().put("generatedAtMs", generated).put("providers", providers).put("accountExpected", account)
  }

  @Test
  fun parsesAllProvidersAndLimits() {
    val raw = fullSnapshot()
    val generated = raw.getLong("generatedAtMs")
    val snapshot = parseSnapshot(raw.toString())

    assertEquals(generated, snapshot.generatedAtMs)
    assertEquals(4, snapshot.providers.size)

    val cc = snapshot.usage(Provider.COMMAND_CODE)!!
    assertEquals(ProviderStatus.Ok, cc.status)
    assertEquals(raw.getString("accountExpected"), cc.account)
    assertEquals(0.3, cc.today.costUsd, 1e-9)
    assertEquals(2, cc.today.records)
    assertEquals(3_000L, cc.today.tokens.input)
    assertEquals(FIXED_NOW_MS - 47 * 60_000L, cc.lastRecordAtMs)
    val limits = cc.commandCode!!
    assertEquals("GOAT", limits.plan)
    assertEquals("individual-goat", limits.planId)
    assertEquals("active", limits.status)
    assertEquals(45.7, limits.usagePercent, 1e-9)
    assertEquals(70.0, limits.creditsTotal, 1e-9)
    assertEquals(38.5, limits.creditsRemaining, 1e-9)
    assertEquals(7_776L, limits.requestsThisPeriod)
    assertEquals("billing-period", limits.periodBasis)
    assertEquals(23L, limits.daysToRenew)
    assertEquals(FIXED_NOW_MS + 23 * 86_400_000L, limits.renewsAtMs)
    assertEquals(10.2, limits.fiveHour!!.percentUsed, 1e-9)
    assertEquals(FIXED_NOW_MS + 3_600_000, limits.fiveHour!!.resetAtMs)
    assertEquals(1.9, limits.weekly!!.percentUsed, 1e-9)

    val grok = snapshot.usage(Provider.GROK)!!
    assertEquals(ProviderStatus.Ok, grok.status)
    assertNull(grok.account)
    assertNull(grok.lastRecordAtMs)
    assertNull(grok.grok!!.creditUsagePercent)
    assertEquals("SuperGrok Plus", grok.grok!!.tier)
    assertEquals(0L, grok.today.tokens.total())

    val openCode = snapshot.usage(Provider.OPEN_CODE)!!
    assertEquals(ProviderStatus.NotFound("/missing.db"), openCode.status)

    val codex = snapshot.usage(Provider.CODEX)!!
    assertEquals(ProviderStatus.Error("boom"), codex.status)
    assertEquals("plus", codex.codex!!.plan)
    assertEquals(18.0, codex.codex!!.primary!!.percentUsed, 1e-9)
    assertEquals(300L, codex.codex!!.primary!!.windowMinutes)
    assertNull(codex.codex!!.secondary)
    assertNull(codex.codex!!.monthly)
  }

  @Test
  fun parsesOpenCodeGoWindowsAndTiers() {
    val limits =
      JSONObject()
        .put("rolling", JSONObject().put("percent", 11.0).put("status", "ok").put("resetsAtMs", FIXED_NOW_MS + 1_000))
        .put("weekly", JSONObject().put("percent", 21.0).put("resetsAtMs", FIXED_NOW_MS + 2_000))
        .put("monthly", JSONObject().put("percent", 140.0).put("resetsAtMs", FIXED_NOW_MS + 3_000))
        .put("fetchedAtMs", FIXED_NOW_MS)

    val json =
      JSONObject()
        .put("generatedAtMs", FIXED_NOW_MS)
        .put(
          "providers",
          JSONArray().put(
            JSONObject()
              .put("provider", "openCode")
              .put("status", JSONObject().put("state", "ok"))
              .put("openCodeGo", limits),
          ),
        )

    val usage = parseSnapshot(json.toString()).usage(Provider.OPEN_CODE)!!

    assertEquals(11.0, usage.openCodeGo!!.rolling!!.percent, 1e-9)
    assertEquals("ok", usage.openCodeGo!!.rolling!!.status)
    assertNull(usage.openCodeGo!!.weekly!!.status)
    assertEquals(140.0, usage.openCodeGo!!.monthly!!.percent, 1e-9)
    assertEquals(FIXED_NOW_MS + 3_000, usage.openCodeGo!!.monthly!!.resetsAtMs)
  }

  @Test
  fun skipsUnknownProviders() {
    val json =
      JSONObject()
        .put("generatedAtMs", FIXED_NOW_MS)
        .put(
          "providers",
          JSONArray()
            .put(JSONObject().put("provider", "futureHarness").put("status", JSONObject().put("state", "ok")))
            .put(
              JSONObject()
                .put("provider", "grok")
                .put("status", JSONObject().put("state", "ok")),
            ),
        )

    val snapshot = parseSnapshot(json.toString())

    assertEquals(1, snapshot.providers.size)
    assertEquals(Provider.GROK, snapshot.providers.first().provider)
    assertEquals(
      0L,
      snapshot.providers
        .first()
        .today.records
        .toLong(),
    )
  }

  @Test
  fun treatsUnknownStatusAsError() {
    val json =
      JSONObject()
        .put("generatedAtMs", FIXED_NOW_MS)
        .put(
          "providers",
          JSONArray().put(
            JSONObject()
              .put("provider", "codex")
              .put("status", JSONObject().put("state", "mystery")),
          ),
        )

    val usage = parseSnapshot(json.toString()).providers.first()

    assertTrue(usage.status is ProviderStatus.Error)
  }

  @Test
  fun rejectsMalformedSnapshots() {
    assertThrows(SnapshotParseError::class.java) { parseSnapshot("not json") }
    assertThrows(SnapshotParseError::class.java) { parseSnapshot("{}") }
    assertThrows(SnapshotParseError::class.java) { parseSnapshot("{\"generatedAtMs\":1}") }

    val badLimit =
      JSONObject()
        .put("generatedAtMs", FIXED_NOW_MS)
        .put(
          "providers",
          JSONArray().put(
            JSONObject()
              .put("provider", "commandCode")
              .put("status", JSONObject().put("state", "ok"))
              .put("commandCode", JSONObject().put("plan", "GOAT")),
          ),
        )
    val error = assertThrows(SnapshotParseError::class.java) { parseSnapshot(badLimit.toString()) }
    assertTrue(error.message!!.contains("commandCode"))
    assertTrue(error.message!!.contains("usagePercent"))
  }
}
