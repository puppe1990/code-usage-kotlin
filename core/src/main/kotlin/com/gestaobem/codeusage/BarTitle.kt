package com.gestaobem.codeusage

const val BAR_PLACEHOLDER = "–"
const val BAR_SEPARATOR = " · "
const val BAR_LOADING = "…"

fun floatingValue(
  snapshot: UsageSnapshot?,
  harness: Provider,
  error: String?,
): String =
  when {
    snapshot != null -> BarTitle.format(snapshot, harness)
    error != null -> BAR_PLACEHOLDER
    else -> BAR_LOADING
  }

object BarTitle {
  fun format(
    snapshot: UsageSnapshot,
    harness: Provider,
  ): String = values(snapshot, harness).joinToString(BAR_SEPARATOR)

  fun values(
    snapshot: UsageSnapshot,
    provider: Provider,
  ): List<String> =
    when (provider) {
      Provider.GROK -> grokValues(snapshot)
      Provider.COMMAND_CODE -> commandCodeValues(snapshot)
      Provider.OPEN_CODE -> openCodeValues(snapshot)
      Provider.CODEX -> codexValues(snapshot)
    }

  private fun percent(value: Double): String = "${Math.round(value)}%"

  private fun windowValue(
    label: String,
    value: Double,
  ): String = "$label ${percent(value)}"

  private fun grokValues(snapshot: UsageSnapshot): List<String> {
    val usage = snapshot.usage(Provider.GROK)?.takeIf { it.status == ProviderStatus.Ok }
    val percent = usage?.grok?.creditUsagePercent
    return if (percent == null) listOf(BAR_PLACEHOLDER) else listOf(windowValue("W", percent))
  }

  private fun commandCodeValues(snapshot: UsageSnapshot): List<String> {
    val limits = snapshot.usage(Provider.COMMAND_CODE)?.commandCode
    val windows =
      if (limits == null) {
        emptyList()
      } else {
        buildList {
          limits.fiveHour?.let { add(windowValue("5h", it.percentUsed)) }
          limits.weekly?.let { add(windowValue("W", it.percentUsed)) }
          add(windowValue("M", limits.usagePercent))
        }
      }
    return fallbackToTodayCost(windows, snapshot, Provider.COMMAND_CODE)
  }

  private fun openCodeValues(snapshot: UsageSnapshot): List<String> {
    val limits = snapshot.usage(Provider.OPEN_CODE)?.openCodeGo
    val windows =
      if (limits == null) {
        emptyList()
      } else {
        buildList {
          limits.rolling?.let { add(windowValue("5h", it.percent)) }
          limits.weekly?.let { add(windowValue("W", it.percent)) }
          limits.monthly?.let { add(windowValue("M", it.percent)) }
        }
      }
    return fallbackToTodayCost(windows, snapshot, Provider.OPEN_CODE)
  }

  private fun codexValues(snapshot: UsageSnapshot): List<String> {
    val limits = snapshot.usage(Provider.CODEX)?.codex
    val windows =
      if (limits == null) {
        emptyList()
      } else {
        codexWindows(limits)
      }
    return windows.ifEmpty { listOf(BAR_PLACEHOLDER) }
  }

  private fun codexWindows(limits: CodexLimits): List<String> {
    var fiveHour: String? = null
    var weekly: String? = null
    var monthly: String? = null
    val slots =
      listOf(
        Triple("5h", limits.primary, ProviderSlot.FIVE_HOUR),
        Triple("W", limits.secondary, ProviderSlot.WEEKLY),
        Triple("M", limits.monthly, ProviderSlot.MONTHLY),
      )
    for ((fallback, window, slot) in slots) {
      if (window == null) continue
      val label = windowLabel(window.windowMinutes, fallback)
      val value = windowValue(label, window.percentUsed)
      val bucket = slotForLabel(label, slot)
      when (bucket) {
        ProviderSlot.FIVE_HOUR -> if (fiveHour == null) fiveHour = value
        ProviderSlot.WEEKLY -> if (weekly == null) weekly = value
        ProviderSlot.MONTHLY -> if (monthly == null) monthly = value
      }
    }
    return listOfNotNull(fiveHour, weekly, monthly)
  }

  private fun slotForLabel(
    label: String,
    fallback: ProviderSlot,
  ): ProviderSlot =
    when (label) {
      "5h" -> ProviderSlot.FIVE_HOUR
      "W" -> ProviderSlot.WEEKLY
      "M" -> ProviderSlot.MONTHLY
      else -> fallback
    }

  private fun windowLabel(
    windowMinutes: Long?,
    fallback: String,
  ): String =
    when {
      windowMinutes == null -> fallback
      windowMinutes <= 6 * 60 -> "5h"
      windowMinutes <= 7 * 24 * 60 -> "W"
      else -> "M"
    }

  private fun fallbackToTodayCost(
    windows: List<String>,
    snapshot: UsageSnapshot,
    kind: Provider,
  ): List<String> = if (windows.isEmpty()) listOf(todayCost(snapshot, kind)) else windows

  private fun todayCost(
    snapshot: UsageSnapshot,
    kind: Provider,
  ): String {
    val usage = snapshot.usage(kind) ?: return BAR_PLACEHOLDER
    return if (usage.status == ProviderStatus.Ok) formatCost(usage.today.costUsd) else BAR_PLACEHOLDER
  }

  private enum class ProviderSlot { FIVE_HOUR, WEEKLY, MONTHLY }
}
