package com.gestaobem.codeusage

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
  private val faker = seededFaker()

  @Test
  fun rendersCostsCompactly() {
    assertEquals("$0", formatCost(0.0))
    assertEquals("$0.42", formatCost(0.4242))
    assertEquals("$1.03", formatCost(1.034))
    assertEquals("$12.40", formatCost(12.4))
    val amount = faker.random.nextInt(100, 999) / 10.0
    assertEquals("\$" + String.format(java.util.Locale.US, "%.2f", amount), formatCost(amount))
  }

  @Test
  fun formatsTokensWithSuffixes() {
    assertEquals("0", formatTokens(0))
    assertEquals("856", formatTokens(856))
    assertEquals("1.0k", formatTokens(1_000))
    assertEquals("12.5k", formatTokens(12_500))
    assertEquals("1.2M", formatTokens(1_200_000))
    assertEquals("999", formatTokens(999))
  }

  @Test
  fun roundsPercentToWholeNumber() {
    assertEquals("46%", formatPercent(46.4))
    assertEquals("0%", formatPercent(0.0))
    assertEquals("45%", formatPercent(44.9))
    assertEquals("100%", formatPercent(100.0))
  }

  @Test
  fun groupsThousandsWithDots() {
    assertEquals("0", formatNumber(0))
    assertEquals("42", formatNumber(42))
    assertEquals("7.776", formatNumber(7_776))
    assertEquals("1.234.567", formatNumber(1_234_567))

    val count = faker.random.nextLong(9_000_000L) + 1_000_000L
    assertEquals(count.toString(), formatNumber(count).replace(".", ""))
  }

  @Test
  fun describesRelativeTime() {
    assertEquals("agora", formatRelativeTime(FIXED_NOW_MS - 20_000, FIXED_NOW_MS))
    assertEquals("há 30 min", formatRelativeTime(FIXED_NOW_MS - 30 * 60_000, FIXED_NOW_MS))
    assertEquals("há 3 h", formatRelativeTime(FIXED_NOW_MS - 3 * 3_600_000, FIXED_NOW_MS))
    assertEquals("há 2 d", formatRelativeTime(FIXED_NOW_MS - 2 * 86_400_000L, FIXED_NOW_MS))
    assertEquals("há 59 min", formatRelativeTime(FIXED_NOW_MS - 59 * 60_000, FIXED_NOW_MS))
    assertEquals("há 23 h", formatRelativeTime(FIXED_NOW_MS - 23 * 3_600_000L, FIXED_NOW_MS))
  }

  @Test
  fun countsDownResetWindows() {
    assertEquals(
      "reseta em 6d 18h",
      formatResetCountdown(FIXED_NOW_MS + 6 * 86_400_000L + 18 * 3_600_000L, FIXED_NOW_MS),
    )
    assertEquals("reseta em 2h 30min", formatResetCountdown(FIXED_NOW_MS + 150 * 60_000L, FIXED_NOW_MS))
    assertEquals("reseta em 42min", formatResetCountdown(FIXED_NOW_MS + 42 * 60_000L, FIXED_NOW_MS))
    assertEquals("expirado", formatResetCountdown(FIXED_NOW_MS - 60_000, FIXED_NOW_MS))
  }

  @Test
  fun formatsCreditsWithOneDecimalWhenNeeded() {
    assertEquals("38.5", formatCredits(38.5456648998))
    assertEquals("70", formatCredits(70.0))
    assertEquals("0", formatCredits(0.0))
    val value = faker.random.nextInt(10, 99) + 0.25
    assertEquals("${value.toInt()}.3", formatCredits(value))
  }

  @Test
  fun sumsTokenTotalsAndLabelsThem() {
    val tokens = TokenTotals(input = 1_000, output = 200, cacheRead = 300, cacheWrite = 40, reasoning = 60)

    assertEquals(1_600L, tokens.total())
    assertEquals("1.6k tokens", tokensLabel(tokens))
  }
}
