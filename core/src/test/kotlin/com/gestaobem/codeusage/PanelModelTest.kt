package com.gestaobem.codeusage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelModelTest {
  private val faker = seededFaker()
  private val day = 86_400_000L

  private fun card(
    model: PanelModel,
    provider: Provider,
  ): PanelCard = model.cards.first { it.provider == provider }

  @Test
  fun buildsCommandCodeCardWithWindowsCreditsAndStats() {
    val now = FIXED_NOW_MS
    val limits =
      CommandCodeLimits(
        plan = "GOAT",
        planId = "individual-goat",
        status = "active",
        usagePercent = 45.7,
        creditsTotal = 70.0,
        creditsRemaining = 38.5456648998,
        requestsThisPeriod = 7_776,
        periodBasis = "billing-period",
        renewsAtMs = now + 23 * day,
        daysToRenew = 23,
        fiveHour = WindowLimit(10.2, 1.0, 14.0, now + 5 * 3_600_000L),
        weekly = WindowLimit(1.9, 0.6, 35.0, now + 150 * 60_000L),
        fetchedAtMs = now - 47 * 60_000L,
      )
    val snapshot =
      snapshotOf(
        providerUsage(
          Provider.COMMAND_CODE,
          account = "matheuspuppe1whs",
          today = UsageWindow(0.3, TokenTotals(3_000, 300, 150, 30), 2),
          last7d = UsageWindow(0.35, TokenTotals(4_000, 400, 200, 40), 3),
          last30d = UsageWindow(1.35, TokenTotals(10_000, 1_000, 500, 100), 4),
          lastRecordAtMs = now - 47 * 60_000L,
          commandCode = limits,
        ),
        generatedAtMs = now - 120_000L,
      )

    val model = PanelModelBuilder.build(snapshot, Provider.COMMAND_CODE, now)
    val card = card(model, Provider.COMMAND_CODE)

    assertEquals("gerado há 2 min", model.generatedLabel)
    assertEquals(PanelBar(Provider.COMMAND_CODE, "Command Code", "5h 10% · W 2% · M 46%"), model.bar)
    assertEquals("Command Code", card.title)
    assertEquals("matheuspuppe1whs", card.account)
    assertEquals("GOAT · active", card.planLabel)
    assertEquals("atualizado há 47 min", card.updatedLabel)
    assertNull(card.statusNotice)
    assertEquals(PanelHeadline("2% do período semanal", "reseta em 2h 30min", 1.9), card.headline)
    assertEquals(
      listOf(
        PanelWindowRow("5h", 10.2, "reseta em 5h 0min"),
        PanelWindowRow("mensal", 45.7, "renova em 23 dias"),
      ),
      card.windowRows,
    )
    assertEquals("saldo 38.5 de 70 créditos", card.creditsLabel)
    assertEquals("7.776 requests este mês", card.requestsLabel)
    assertEquals(
      listOf(
        PanelStat("hoje", "$0.30", "3.5k tokens"),
        PanelStat("7 dias", "$0.35", "4.6k tokens"),
        PanelStat("30 dias", "$1.35", "11.6k tokens"),
      ),
      card.stats,
    )
    assertTrue(card.selected)
  }

  @Test
  fun commandCodeWithoutWeeklyFallsBackToUsagePercent() {
    val now = FIXED_NOW_MS
    val limits =
      CommandCodeLimits(
        plan = "GOAT",
        planId = "individual-goat",
        status = "active",
        usagePercent = 44.93,
        creditsTotal = 70.0,
        creditsRemaining = 40.0,
        requestsThisPeriod = 100,
        periodBasis = null,
        renewsAtMs = now,
        daysToRenew = 0,
        fiveHour = WindowLimit(10.2, 1.0, 14.0, now + 3_600_000L),
        weekly = null,
        fetchedAtMs = now,
      )
    val snapshot = snapshotOf(providerUsage(Provider.COMMAND_CODE, commandCode = limits))

    val card = card(PanelModelBuilder.build(snapshot, Provider.COMMAND_CODE, now), Provider.COMMAND_CODE)

    assertEquals(PanelHeadline("45% usado", "renova hoje", 44.93), card.headline)
    assertEquals(listOf(PanelWindowRow("5h", 10.2, "reseta em 1h 0min")), card.windowRows)
    assertEquals("saldo 40 de 70 créditos", card.creditsLabel)
  }

  @Test
  fun commandCodeWithoutRenewalDayHasBlankDetail() {
    val now = FIXED_NOW_MS
    val limits =
      CommandCodeLimits(
        plan = null,
        planId = null,
        status = null,
        usagePercent = 10.0,
        creditsTotal = 10.0,
        creditsRemaining = 9.0,
        requestsThisPeriod = 1,
        periodBasis = null,
        renewsAtMs = null,
        daysToRenew = null,
        fiveHour = null,
        weekly = null,
        fetchedAtMs = now,
      )
    val snapshot = snapshotOf(providerUsage(Provider.COMMAND_CODE, commandCode = limits))

    val card = card(PanelModelBuilder.build(snapshot, Provider.COMMAND_CODE, now), Provider.COMMAND_CODE)

    assertEquals(PanelHeadline("10% usado", "", 10.0), card.headline)
    assertTrue(card.windowRows.isEmpty())
  }

  @Test
  fun buildsOpenCodeGoCard() {
    val now = FIXED_NOW_MS
    val limits =
      OpenCodeGoLimits(
        rolling = OpenCodeGoWindow(11.0, "ok", now + 130 * 60_000L),
        weekly = OpenCodeGoWindow(21.0, "ok", now + 3 * day + 3_600_000L),
        monthly = OpenCodeGoWindow(10.0, "ok", now + 29 * day),
        fetchedAtMs = now,
      )
    val tokens = TokenTotals(1_000, 100, 0, 0)
    val snapshot =
      snapshotOf(
        providerUsage(
          Provider.OPEN_CODE,
          account = "OpenCode Go",
          today = UsageWindow(0.64, tokens, 1),
          last7d = UsageWindow(0.64, tokens, 1),
          last30d = UsageWindow(2.95, tokens, 2),
          lastRecordAtMs = now,
          openCodeGo = limits,
        ),
      )

    val model = PanelModelBuilder.build(snapshot, Provider.OPEN_CODE, now)
    val card = card(model, Provider.OPEN_CODE)

    assertEquals("OpenCode", card.title)
    assertEquals("Go", card.account)
    assertEquals("OpenCode Go", card.planLabel)
    assertEquals("atualizado agora", card.updatedLabel)
    assertEquals(PanelHeadline("21% do período semanal", "reseta em 3d 1h", 21.0), card.headline)
    assertEquals(
      listOf(
        PanelWindowRow("5h", 11.0, "reseta em 2h 10min"),
        PanelWindowRow("mensal", 10.0, "reseta em 29d 0h"),
      ),
      card.windowRows,
    )
    assertEquals("$0.64", card.stats[0].value)
    assertEquals("$2.95", card.stats[2].value)
    assertEquals("5h 11% · W 21% · M 10%", model.bar.value)
    assertEquals("OpenCode", model.bar.title)
  }

  @Test
  fun buildsCodexCardWithBucketsAndTurnStats() {
    val now = FIXED_NOW_MS
    val limits =
      CodexLimits(
        primary = CodexWindow(18.0, 300, now + 3 * 3_600_000L),
        secondary = CodexWindow(4.6, 10_080, null),
        monthly = CodexWindow(12.0, 43_200, now + 10 * day),
        plan = "plus",
        fetchedAtMs = now,
      )
    val tokens = TokenTotals(1_500, 200, 100, 0, 50)
    val snapshot =
      snapshotOf(
        providerUsage(
          Provider.CODEX,
          account = "puppe@example.com",
          today = UsageWindow(0.0, tokens, 2),
          last7d = UsageWindow(0.0, tokens, 2),
          last30d = UsageWindow(0.0, tokens, 1),
          codex = limits,
        ),
      )

    val model = PanelModelBuilder.build(snapshot, Provider.CODEX, now)
    val card = card(model, Provider.CODEX)

    assertEquals("plus", card.planLabel)
    assertEquals(PanelHeadline("5% do período semanal", "sem reset informado", 4.6), card.headline)
    assertEquals(
      listOf(
        PanelWindowRow("5h", 18.0, "reseta em 3h 0min"),
        PanelWindowRow("mensal", 12.0, "reseta em 10d 0h"),
      ),
      card.windowRows,
    )
    assertEquals(
      listOf(
        PanelStat("hoje", "1.9k tokens", "2 turnos"),
        PanelStat("7 dias", "1.9k tokens", "2 turnos"),
        PanelStat("30 dias", "1.9k tokens", "1 turno"),
      ),
      card.stats,
    )
    assertFalse(card.stats.any { it.value.startsWith("$") })
    assertEquals("5h 18% · W 5% · M 12%", model.bar.value)
  }

  @Test
  fun codexFreePlanUsesSingleMonthlyWindow() {
    val now = FIXED_NOW_MS
    val limits =
      CodexLimits(
        primary = CodexWindow(100.0, 43_200, now + day),
        secondary = null,
        monthly = null,
        plan = "free",
        fetchedAtMs = now,
      )
    val snapshot =
      snapshotOf(
        providerUsage(Provider.CODEX, codex = limits),
      )

    val card = card(PanelModelBuilder.build(snapshot, Provider.CODEX, now), Provider.CODEX)

    assertEquals(PanelHeadline("100% usado", "reseta em 1d 0h", 100.0), card.headline)
    assertTrue(card.windowRows.isEmpty())
    assertEquals("M 100%", PanelModelBuilder.build(snapshot, Provider.CODEX, now).bar.value)
  }

  @Test
  fun codexWindowWithoutLengthKeepsSlotFallback() {
    val now = FIXED_NOW_MS
    val limits =
      CodexLimits(
        primary = CodexWindow(12.4, null, now + 180 * 60_000L),
        secondary = null,
        monthly = null,
        plan = "plus",
        fetchedAtMs = now,
      )
    val snapshot = snapshotOf(providerUsage(Provider.CODEX, codex = limits))

    val card = card(PanelModelBuilder.build(snapshot, Provider.CODEX, now), Provider.CODEX)

    assertNull(card.headline)
    assertEquals(listOf(PanelWindowRow("5h", 12.4, "reseta em 3h 0min")), card.windowRows)
  }

  @Test
  fun buildsGrokCardWithAndWithoutWeeklyPercent() {
    val now = FIXED_NOW_MS
    val tokens = TokenTotals(1_000, 200, 0, 0)
    val withPercent =
      GrokLimits(
        creditUsagePercent = 46.4,
        periodStartMs = now - 7 * day,
        periodEndMs = now + 6 * day + 18 * 3_600_000L,
        tier = "SuperGrok Plus",
        fetchedAtMs = now,
      )
    val withoutPercent = withPercent.copy(creditUsagePercent = null)
    val baseUsage =
      providerUsage(
        Provider.GROK,
        account = "puppe@example.com",
        today = UsageWindow(0.0, tokens, 1),
        grok = withPercent,
      )

    val withCard =
      card(
        PanelModelBuilder.build(snapshotOf(baseUsage), Provider.GROK, now),
        Provider.GROK,
      )
    assertEquals("SuperGrok Plus", withCard.planLabel)
    assertEquals(PanelHeadline("46% do período semanal", "reseta em 6d 18h", 46.4), withCard.headline)
    assertEquals(PanelStat("hoje", "1.2k tokens", "1 turno"), withCard.stats[0])

    val withoutCard =
      card(
        PanelModelBuilder.build(snapshotOf(baseUsage.copy(grok = withoutPercent)), Provider.GROK, now),
        Provider.GROK,
      )
    assertEquals(
      PanelHeadline("Uso semanal não informado pela conta", "reseta em 6d 18h", null),
      withoutCard.headline,
    )
  }

  @Test
  fun showsStatusNoticesAndAccountLabels() {
    val missing =
      providerUsage(
        Provider.COMMAND_CODE,
        status = ProviderStatus.NotFound("/home/.commandcode/projects"),
      )
    val broken =
      providerUsage(
        Provider.OPEN_CODE,
        status = ProviderStatus.Error("no such table: message"),
        account = "OpenCode Go",
      )
    val snapshot = snapshotOf(missing, broken)

    val model = PanelModelBuilder.build(snapshot, Provider.OPEN_CODE, FIXED_NOW_MS, notice = "bridge indisponível")

    assertEquals("bridge indisponível", model.notice)
    assertEquals("não encontrado em /home/.commandcode/projects", card(model, Provider.COMMAND_CODE).statusNotice)
    assertEquals("erro: no such table: message", card(model, Provider.OPEN_CODE).statusNotice)
    assertEquals("sem dados", card(model, Provider.COMMAND_CODE).updatedLabel)
    assertEquals("Go", card(model, Provider.OPEN_CODE).account)
    assertNull(card(model, Provider.COMMAND_CODE).account)

    assertEquals("Go", PanelModelBuilder.accountLabel(Provider.OPEN_CODE, "OpenCode Go"))
    assertEquals("Zen", PanelModelBuilder.accountLabel(Provider.OPEN_CODE, "OpenCode Zen"))
    assertEquals("a@b.c", PanelModelBuilder.accountLabel(Provider.GROK, "a@b.c"))
    assertNull(PanelModelBuilder.accountLabel(Provider.CODEX, null))
  }

  @Test
  fun emptySnapshotStillBuildsBarPlaceholder() {
    val account = faker.name.name()
    assertTrue(account.isNotEmpty())
    val model = PanelModelBuilder.build(UsageSnapshot(FIXED_NOW_MS, emptyList()), Provider.CODEX, FIXED_NOW_MS)

    assertTrue(model.cards.isEmpty())
    assertEquals("–", model.bar.value)
    assertEquals("gerado agora", model.generatedLabel)
    assertNull(model.notice)
  }

  @Test
  fun marksFavoritesAndSelectedIndependently() {
    val snapshot =
      snapshotOf(
        providerUsage(Provider.COMMAND_CODE),
        providerUsage(Provider.GROK),
        providerUsage(Provider.CODEX),
      )

    val model =
      PanelModelBuilder.build(
        snapshot,
        Provider.COMMAND_CODE,
        FIXED_NOW_MS,
        favorites = setOf(Provider.COMMAND_CODE, Provider.CODEX),
      )

    val commandCode = card(model, Provider.COMMAND_CODE)
    assertTrue(commandCode.selected)
    assertTrue(commandCode.favorite)

    val grok = card(model, Provider.GROK)
    assertFalse(grok.selected)
    assertFalse(grok.favorite)

    val codex = card(model, Provider.CODEX)
    assertFalse(codex.selected)
    assertTrue(codex.favorite)
  }
}
