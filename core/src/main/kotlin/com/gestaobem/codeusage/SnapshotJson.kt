package com.gestaobem.codeusage

import org.json.JSONException
import org.json.JSONObject

class SnapshotParseError(
  message: String,
) : RuntimeException(message)

fun parseSnapshot(text: String): UsageSnapshot {
  val root =
    try {
      JSONObject(text)
    } catch (err: JSONException) {
      throw SnapshotParseError("snapshot inválido: ${err.message}")
    }
  val generatedAtMs = requiredLong(root, "generatedAtMs", "snapshot")
  val providersJson = root.optJSONArray("providers") ?: throw SnapshotParseError("snapshot sem providers")
  val providers = mutableListOf<ProviderUsage>()

  for (index in 0 until providersJson.length()) {
    val item = providersJson.optJSONObject(index) ?: throw SnapshotParseError("providers[$index] não é objeto")
    val provider = Provider.fromKey(item.optString("provider")) ?: continue
    providers += parseProvider(provider, item)
  }
  return UsageSnapshot(generatedAtMs, providers)
}

private fun parseProvider(
  provider: Provider,
  item: JSONObject,
): ProviderUsage {
  val label = provider.key
  val statusJson = item.optJSONObject("status") ?: throw SnapshotParseError("$label: status ausente")
  val status = parseStatus(statusJson)
  val commandCode = item.optJSONObject("commandCode")?.let { parseCommandCodeLimits(it) }
  val grok = item.optJSONObject("grok")?.let { parseGrokLimits(it) }
  val openCodeGo = item.optJSONObject("openCodeGo")?.let { parseOpenCodeGoLimits(it) }
  val codex = item.optJSONObject("codex")?.let { parseCodexLimits(it) }

  return ProviderUsage(
    provider = provider,
    status = status,
    account = optionalString(item, "account", label),
    today = parseUsageWindow(item.optJSONObject("today")),
    last7d = parseUsageWindow(item.optJSONObject("last7d")),
    last30d = parseUsageWindow(item.optJSONObject("last30d")),
    lastRecordAtMs = optionalLong(item, "lastRecordAtMs", label),
    grok = grok,
    commandCode = commandCode,
    openCodeGo = openCodeGo,
    codex = codex,
  )
}

private fun parseStatus(statusJson: JSONObject): ProviderStatus =
  when (val state = statusJson.optString("state")) {
    "ok" -> ProviderStatus.Ok
    "notFound" -> ProviderStatus.NotFound(statusJson.optString("path"))
    "error" -> ProviderStatus.Error(statusJson.optString("message"))
    else -> ProviderStatus.Error("estado desconhecido: $state")
  }

private fun parseUsageWindow(value: JSONObject?): UsageWindow {
  if (value == null) return UsageWindow()
  val tokensJson = value.optJSONObject("tokens")
  val tokens =
    if (tokensJson == null) {
      TokenTotals()
    } else {
      TokenTotals(
        input = optionalLong(tokensJson, "input", "tokens") ?: 0,
        output = optionalLong(tokensJson, "output", "tokens") ?: 0,
        cacheRead = optionalLong(tokensJson, "cacheRead", "tokens") ?: 0,
        cacheWrite = optionalLong(tokensJson, "cacheWrite", "tokens") ?: 0,
        reasoning = optionalLong(tokensJson, "reasoning", "tokens") ?: 0,
      )
    }
  return UsageWindow(
    costUsd = optionalDouble(value, "costUsd", "window") ?: 0.0,
    tokens = tokens,
    records = optionalLong(value, "records", "window")?.toInt() ?: 0,
  )
}

private fun parseWindowLimit(value: JSONObject): WindowLimit =
  WindowLimit(
    percentUsed = requiredDouble(value, "percentUsed", "windowLimit"),
    used = requiredDouble(value, "used", "windowLimit"),
    cap = requiredDouble(value, "cap", "windowLimit"),
    resetAtMs = requiredLong(value, "resetAtMs", "windowLimit"),
  )

private fun parseCommandCodeLimits(value: JSONObject): CommandCodeLimits {
  val context = "commandCode"
  return CommandCodeLimits(
    plan = optionalString(value, "plan", context),
    planId = optionalString(value, "planId", context),
    status = optionalString(value, "status", context),
    usagePercent = requiredDouble(value, "usagePercent", context),
    creditsTotal = requiredDouble(value, "creditsTotal", context),
    creditsRemaining = requiredDouble(value, "creditsRemaining", context),
    requestsThisPeriod = optionalLong(value, "requestsThisPeriod", context) ?: 0,
    periodBasis = optionalString(value, "periodBasis", context),
    renewsAtMs = optionalLong(value, "renewsAtMs", context),
    daysToRenew = optionalLong(value, "daysToRenew", context),
    fiveHour = value.optJSONObject("fiveHour")?.let { parseWindowLimit(it) },
    weekly = value.optJSONObject("weekly")?.let { parseWindowLimit(it) },
    fetchedAtMs = requiredLong(value, "fetchedAtMs", context),
  )
}

private fun parseGrokLimits(value: JSONObject): GrokLimits {
  val context = "grok"
  return GrokLimits(
    creditUsagePercent = optionalDouble(value, "creditUsagePercent", context),
    periodStartMs = requiredLong(value, "periodStartMs", context),
    periodEndMs = requiredLong(value, "periodEndMs", context),
    tier = optionalString(value, "tier", context),
    fetchedAtMs = requiredLong(value, "fetchedAtMs", context),
  )
}

private fun parseOpenCodeGoWindow(value: JSONObject): OpenCodeGoWindow =
  OpenCodeGoWindow(
    percent = requiredDouble(value, "percent", "openCodeGo.window"),
    status = optionalString(value, "status", "openCodeGo.window"),
    resetsAtMs = requiredLong(value, "resetsAtMs", "openCodeGo.window"),
  )

private fun parseOpenCodeGoLimits(value: JSONObject): OpenCodeGoLimits {
  val context = "openCodeGo"
  return OpenCodeGoLimits(
    rolling = value.optJSONObject("rolling")?.let { parseOpenCodeGoWindow(it) },
    weekly = value.optJSONObject("weekly")?.let { parseOpenCodeGoWindow(it) },
    monthly = value.optJSONObject("monthly")?.let { parseOpenCodeGoWindow(it) },
    fetchedAtMs = requiredLong(value, "fetchedAtMs", context),
  )
}

private fun parseCodexWindow(value: JSONObject): CodexWindow =
  CodexWindow(
    percentUsed = requiredDouble(value, "percentUsed", "codex.window"),
    windowMinutes = optionalLong(value, "windowMinutes", "codex.window"),
    resetsAtMs = optionalLong(value, "resetsAtMs", "codex.window"),
  )

private fun parseCodexLimits(value: JSONObject): CodexLimits {
  val context = "codex"
  return CodexLimits(
    primary = value.optJSONObject("primary")?.let { parseCodexWindow(it) },
    secondary = value.optJSONObject("secondary")?.let { parseCodexWindow(it) },
    monthly = value.optJSONObject("monthly")?.let { parseCodexWindow(it) },
    plan = optionalString(value, "plan", context),
    fetchedAtMs = requiredLong(value, "fetchedAtMs", context),
  )
}

private fun requiredNumber(
  obj: JSONObject,
  key: String,
  context: String,
): Number = optionalNumber(obj, key, context) ?: throw SnapshotParseError("$context.$key ausente ou inválido")

private fun requiredDouble(
  obj: JSONObject,
  key: String,
  context: String,
): Double = requiredNumber(obj, key, context).toDouble()

private fun requiredLong(
  obj: JSONObject,
  key: String,
  context: String,
): Long = requiredNumber(obj, key, context).toLong()

private fun optionalNumber(
  obj: JSONObject,
  key: String,
  context: String,
): Number? {
  if (!obj.has(key) || obj.isNull(key)) return null
  val raw = obj.opt(key)
  return raw as? Number ?: throw SnapshotParseError("$context.$key inválido: $raw")
}

private fun optionalDouble(
  obj: JSONObject,
  key: String,
  context: String,
): Double? = optionalNumber(obj, key, context)?.toDouble()

private fun optionalLong(
  obj: JSONObject,
  key: String,
  context: String,
): Long? = optionalNumber(obj, key, context)?.toLong()

private fun optionalString(
  obj: JSONObject,
  key: String,
  context: String,
): String? {
  if (!obj.has(key) || obj.isNull(key)) return null
  val raw = obj.opt(key)
  return raw as? String ?: throw SnapshotParseError("$context.$key inválido: $raw")
}
