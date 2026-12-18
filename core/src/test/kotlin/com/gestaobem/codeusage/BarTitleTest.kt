package com.gestaobem.codeusage

import org.junit.Assert.assertEquals
import org.junit.Test

class BarTitleTest {
  private val faker = seededFaker()

  private fun grokLimits(percent: Double?): GrokLimits =
    GrokLimits(
      creditUsagePercent = percent,
      periodStartMs = FIXED_NOW_MS - 7 * 86_400_000L,
      periodEndMs = FIXED_NOW_MS + 7 * 86_400_000L,
      tier = "SuperGrok Plus",
      fetchedAtMs = FIXED_NOW_MS,
    )

  private fun commandCodeLimits(
    fiveHour: Double?,
    weekly: Double?,
    usagePercent: Double = 45.7,
  ): CommandCodeLimits =
    CommandCodeLimits(
      plan = "GOAT",
      planId = "individual-goat",
      status = "active",
      usagePercent = usagePercent,
      creditsTotal = 70.0,
      creditsRemaining = 38.0,
      requestsThisPeriod = 7_945,
      periodBasis = "billing-period",
      renewsAtMs = null,
      daysToRenew = 23,
      fiveHour = fiveHour?.let { WindowLimit(it, 1.0, 14.0, FIXED_NOW_MS) },
      weekly = weekly?.let { WindowLimit(it, 1.0, 35.0, FIXED_NOW_MS) },
      fetchedAtMs = FIXED_NOW_MS,
    )

  private fun openCodeLimits(
    rolling: Double?,
    weekly: Double?,
    monthly: Double?,
  ): OpenCodeGoLimits =
    OpenCodeGoLimits(
      rolling = rolling?.let { OpenCodeGoWindow(it, "ok", FIXED_NOW_MS) },
      weekly = weekly?.let { OpenCodeGoWindow(it, "ok", FIXED_NOW_MS) },
      monthly = monthly?.let { OpenCodeGoWindow(it, "ok", FIXED_NOW_MS) },
      fetchedAtMs = FIXED_NOW_MS,
    )

  private fun codexWindow(
    percent: Double,
    minutes: Long?,
  ): CodexWindow = CodexWindow(percent, minutes, FIXED_NOW_MS)

  private fun codexLimits(
    primary: CodexWindow?,
    secondary: CodexWindow?,
    monthly: CodexWindow? = null,
  ): CodexLimits =
    CodexLimits(
      primary = primary,
      secondary = secondary,
      monthly = monthly,
      plan = "plus",
      fetchedAtMs = FIXED_NOW_MS,
    )

  private fun healthySnapshot(): UsageSnapshot =
    snapshotOf(
      providerUsage(Provider.COMMAND_CODE, today = UsageWindow(costUsd = 0.42)),
      providerUsage(Provider.GROK, grok = grokLimits(46.4)),
      providerUsage(Provider.OPEN_CODE, today = UsageWindow(costUsd = 1.034)),
    )

  @Test
  fun rendersOnlyTheSelectedHarness() {
    val snapshot = healthySnapshot()

    assertEquals("$0.42", BarTitle.format(snapshot, Provider.COMMAND_CODE))
    assertEquals("W 46%", BarTitle.format(snapshot, Provider.GROK))
    assertEquals("$1.03", BarTitle.format(snapshot, Provider.OPEN_CODE))
    assertEquals("–", BarTitle.format(snapshot, Provider.CODEX))
  }

  @Test
  fun rendersPlanWindowsWhenTheyExist() {
    val snapshot =
      snapshotOf(
        providerUsage(
          Provider.COMMAND_CODE,
          today = UsageWindow(costUsd = 1.09),
          commandCode = commandCodeLimits(10.2, 4.6),
        ),
        providerUsage(Provider.GROK, grok = grokLimits(92.3)),
        providerUsage(
          Provider.OPEN_CODE,
          today = UsageWindow(costUsd = 3.434),
          openCodeGo = openCodeLimits(11.4, 21.2, 9.6),
        ),
      )

    assertEquals("5h 10% · W 5% · M 46%", BarTitle.format(snapshot, Provider.COMMAND_CODE))
    assertEquals("5h 11% · W 21% · M 10%", BarTitle.format(snapshot, Provider.OPEN_CODE))
    assertEquals("W 92%", BarTitle.format(snapshot, Provider.GROK))
  }

  @Test
  fun rendersCommandCodeBillingPeriodAsMonthlyWindow() {
    val snapshot =
      snapshotOf(
        providerUsage(
          Provider.COMMAND_CODE,
          today = UsageWindow(costUsd = 1.09),
          commandCode = commandCodeLimits(null, null),
        ),
      )

    assertEquals("M 46%", BarTitle.format(snapshot, Provider.COMMAND_CODE))
  }

  @Test
  fun rendersOnlyTheWindowsAHarnessHas() {
    val snapshot =
      snapshotOf(
        providerUsage(Provider.OPEN_CODE, openCodeGo = openCodeLimits(null, null, 9.6)),
      )

    assertEquals("M 10%", BarTitle.format(snapshot, Provider.OPEN_CODE))
  }

  @Test
  fun fallsBackToTodayCostWithoutWindows() {
    val snapshot =
      snapshotOf(
        providerUsage(Provider.COMMAND_CODE, today = UsageWindow(costUsd = 1.09)),
        providerUsage(
          Provider.OPEN_CODE,
          today = UsageWindow(costUsd = 3.434),
          openCodeGo = openCodeLimits(null, null, null),
        ),
      )

    assertEquals("$1.09", BarTitle.format(snapshot, Provider.COMMAND_CODE))
    assertEquals("$3.43", BarTitle.format(snapshot, Provider.OPEN_CODE))
  }

  @Test
  fun labelsCodexWindowsByTheirOwnLength() {
    val snapshot =
      snapshotOf(
        providerUsage(
          Provider.CODEX,
          codex = codexLimits(codexWindow(18.0, 300), codexWindow(4.6, 10_080)),
        ),
      )

    assertEquals("5h 18% · W 5%", BarTitle.format(snapshot, Provider.CODEX))
  }

  @Test
  fun rendersCodexMonthlyCreditCap() {
    val snapshot =
      snapshotOf(
        providerUsage(
          Provider.CODEX,
          codex =
            codexLimits(
              codexWindow(18.0, 300),
              codexWindow(4.6, 10_080),
              codexWindow(12.0, 43_200),
            ),
        ),
      )

    assertEquals("5h 18% · W 5% · M 12%", BarTitle.format(snapshot, Provider.CODEX))
  }

  @Test
  fun rendersSingleMonthlyWindowOfFreePlan() {
    val snapshot =
      snapshotOf(
        providerUsage(Provider.CODEX, codex = codexLimits(codexWindow(100.0, 43_200), null)),
      )

    assertEquals("M 100%", BarTitle.format(snapshot, Provider.CODEX))
  }

  @Test
  fun codexWindowWithoutLengthKeepsSlotLabel() {
    val snapshot =
      snapshotOf(
        providerUsage(
          Provider.CODEX,
          codex = codexLimits(codexWindow(12.4, null), null),
        ),
      )

    assertEquals("5h 12%", BarTitle.format(snapshot, Provider.CODEX))
  }

  @Test
  fun codexWithoutLimitsRendersPlaceholder() {
    val snapshot = snapshotOf(providerUsage(Provider.CODEX, today = UsageWindow(costUsd = 5.0)))

    assertEquals("–", BarTitle.format(snapshot, Provider.CODEX))
  }

  @Test
  fun missingProvidersAndFailedStatusesRenderPlaceholders() {
    val snapshot =
      snapshotOf(
        providerUsage(Provider.COMMAND_CODE, today = UsageWindow(costUsd = 0.42)),
        providerUsage(Provider.GROK, status = ProviderStatus.NotFound("/missing")),
        providerUsage(Provider.OPEN_CODE, status = ProviderStatus.Error("boom"), today = UsageWindow(costUsd = 2.0)),
      )

    assertEquals("–", BarTitle.format(snapshot, Provider.GROK))
    assertEquals("–", BarTitle.format(snapshot, Provider.OPEN_CODE))
    assertEquals("–", BarTitle.format(snapshot, Provider.CODEX))
  }

  @Test
  fun grokWithoutLimitsOrPercentageRendersPlaceholder() {
    val withoutLimits = snapshotOf(providerUsage(Provider.GROK))
    val withoutPercent = snapshotOf(providerUsage(Provider.GROK, grok = grokLimits(null)))

    assertEquals("–", BarTitle.format(withoutLimits, Provider.GROK))
    assertEquals("–", BarTitle.format(withoutPercent, Provider.GROK))
  }

  @Test
  fun valuesStayStableForGeneratedCosts() {
    val cost = faker.random.nextInt(100, 900) / 100.0
    val snapshot = snapshotOf(providerUsage(Provider.COMMAND_CODE, today = UsageWindow(costUsd = cost)))

    assertEquals(formatCost(cost), BarTitle.format(snapshot, Provider.COMMAND_CODE))
  }

  @Test
  fun floatingValueShowsTheSelectedHarnessTitle() {
    val snapshot = snapshotOf(providerUsage(Provider.GROK, grok = grokLimits(46.4)))

    assertEquals("W 46%", floatingValue(snapshot, Provider.GROK, null))
    assertEquals("–", floatingValue(snapshot, Provider.CODEX, null))
  }

  @Test
  fun floatingValueFallsBackWhileLoadingOrOffline() {
    assertEquals(BAR_LOADING, floatingValue(null, Provider.COMMAND_CODE, null))
    assertEquals(BAR_PLACEHOLDER, floatingValue(null, Provider.COMMAND_CODE, "connection refused"))
    val snapshot = snapshotOf(providerUsage(Provider.COMMAND_CODE, today = UsageWindow(costUsd = 2.5)))
    assertEquals("$2.50", floatingValue(snapshot, Provider.COMMAND_CODE, "connection refused"))
  }
}
