package com.gestaobem.codeusage

import java.util.Locale

fun formatCost(value: Double): String = if (value == 0.0) "\$0" else "\$" + String.format(Locale.US, "%.2f", value)

fun formatTokens(value: Long): String =
  when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0)
    else -> value.toString()
  }

fun formatPercent(value: Double): String = "${Math.round(value)}%"

fun formatNumber(value: Long): String {
  val digits = Math.abs(value).toString()
  val grouped =
    buildString {
      for ((index, char) in digits.withIndex()) {
        if (index > 0 && (digits.length - index) % 3 == 0) append('.')
        append(char)
      }
    }
  return if (value < 0) "-$grouped" else grouped
}

fun formatCredits(value: Double): String {
  val rounded = Math.rint(value)
  return if (Math.abs(value - rounded) < 1e-9) {
    rounded.toLong().toString()
  } else {
    String.format(Locale.US, "%.1f", value)
  }
}

fun formatRelativeTime(
  isoMs: Long,
  nowMs: Long,
): String {
  val minutes = Math.floorDiv(nowMs - isoMs, 60_000L)
  if (minutes < 1) return "agora"
  if (minutes < 60) return "há $minutes min"
  val hours = minutes / 60
  if (hours < 24) return "há $hours h"
  return "há ${hours / 24} d"
}

fun formatResetCountdown(
  atMs: Long,
  nowMs: Long,
): String {
  val totalMinutes = Math.floorDiv(atMs - nowMs, 60_000L)
  if (totalMinutes <= 0) return "expirado"
  val days = totalMinutes / 1440
  val hours = (totalMinutes % 1440) / 60
  val minutes = totalMinutes % 60
  return when {
    days > 0 -> "reseta em ${days}d ${hours}h"
    hours > 0 -> "reseta em ${hours}h ${minutes}min"
    else -> "reseta em ${minutes}min"
  }
}

fun tokensLabel(tokens: TokenTotals): String = "${formatTokens(tokens.total())} tokens"
