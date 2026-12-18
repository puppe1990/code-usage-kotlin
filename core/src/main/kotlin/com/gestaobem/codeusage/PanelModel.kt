package com.gestaobem.codeusage

data class PanelWindowRow(
  val label: String,
  val percent: Double,
  val detail: String,
)

data class PanelHeadline(
  val text: String,
  val detail: String,
  val percent: Double?,
)

data class PanelStat(
  val label: String,
  val value: String,
  val detail: String,
)

data class PanelCard(
  val provider: Provider,
  val title: String,
  val account: String?,
  val planLabel: String?,
  val updatedLabel: String,
  val statusNotice: String?,
  val headline: PanelHeadline?,
  val windowRows: List<PanelWindowRow>,
  val creditsLabel: String?,
  val requestsLabel: String?,
  val stats: List<PanelStat>,
  val selected: Boolean,
  val favorite: Boolean = false,
)

data class PanelBar(
  val harness: Provider,
  val title: String,
  val value: String,
)

data class PanelModel(
  val generatedLabel: String,
  val bar: PanelBar,
  val cards: List<PanelCard>,
  val notice: String?,
)

object PanelModelBuilder {
  fun build(
    snapshot: UsageSnapshot,
    selected: Provider,
    nowMs: Long,
    notice: String? = null,
    favorites: Set<Provider> = emptySet(),
  ): PanelModel =
    PanelModel(
      generatedLabel = "gerado ${formatRelativeTime(snapshot.generatedAtMs, nowMs)}",
      bar = PanelBar(selected, selected.displayName, BarTitle.format(snapshot, selected)),
      cards = snapshot.providers.map { buildCard(it, selected, favorites, nowMs) },
      notice = notice,
    )

  fun accountLabel(
    provider: Provider,
    account: String?,
  ): String? {
    if (account == null) return null
    val label = provider.displayName
    if (!account.startsWith(label)) return account
    val rest = account.removePrefix(label).trim()
    return rest.ifEmpty { account }
  }

  private fun buildCard(
    usage: ProviderUsage,
    selected: Provider,
    favorites: Set<Provider>,
    nowMs: Long,
  ): PanelCard {
    val block =
      usage.commandCode?.let { commandCodeBlock(it, nowMs) }
        ?: usage.openCodeGo?.let { openCodeGoBlock(it, nowMs) }
        ?: usage.codex?.let { codexBlock(it, nowMs) }
        ?: usage.grok?.let { grokBlock(it, nowMs) }
    return PanelCard(
      provider = usage.provider,
      title = usage.provider.displayName,
      account = accountLabel(usage.provider, usage.account),
      planLabel = planLabel(usage),
      updatedLabel = updatedLabel(usage.lastRecordAtMs, nowMs),
      statusNotice = statusNotice(usage.status),
      headline = block?.headline,
      windowRows = block?.rows ?: emptyList(),
      creditsLabel = block?.creditsLabel,
      requestsLabel = block?.requestsLabel,
      stats = stats(usage),
      selected = usage.provider == selected,
      favorite = usage.provider in favorites,
    )
  }

  private fun updatedLabel(
    lastRecordAtMs: Long?,
    nowMs: Long,
  ): String = lastRecordAtMs?.let { "atualizado ${formatRelativeTime(it, nowMs)}" } ?: "sem dados"

  private fun statusNotice(status: ProviderStatus): String? =
    when (status) {
      ProviderStatus.Ok -> null
      is ProviderStatus.NotFound -> "não encontrado em ${status.path}"
      is ProviderStatus.Error -> "erro: ${status.message}"
    }

  private fun planLabel(usage: ProviderUsage): String? {
    val commandCode = usage.commandCode
    if (commandCode?.plan != null) {
      val status = commandCode.status?.let { " · $it" } ?: ""
      return "${commandCode.plan}$status"
    }
    if (usage.grok?.tier != null) return usage.grok.tier
    if (usage.openCodeGo != null) return "OpenCode Go"
    if (usage.codex?.plan != null) return usage.codex.plan
    return null
  }

  private fun stats(usage: ProviderUsage): List<PanelStat> {
    val showCost = usage.provider != Provider.GROK && usage.provider != Provider.CODEX
    return listOf(
      statRow("hoje", usage.today, showCost),
      statRow("7 dias", usage.last7d, showCost),
      statRow("30 dias", usage.last30d, showCost),
    )
  }

  private fun statRow(
    label: String,
    window: UsageWindow,
    showCost: Boolean,
  ): PanelStat =
    if (showCost) {
      PanelStat(label, formatCost(window.costUsd), tokensLabel(window.tokens))
    } else {
      PanelStat(label, tokensLabel(window.tokens), turnsLabel(window.records))
    }

  private fun turnsLabel(records: Int): String = if (records == 1) "1 turno" else "$records turnos"

  private fun renewalText(daysToRenew: Long?): String =
    when {
      daysToRenew == null -> ""
      daysToRenew <= 0 -> "renova hoje"
      else -> "renova em $daysToRenew dias"
    }

  private fun commandCodeBlock(
    limits: CommandCodeLimits,
    nowMs: Long,
  ): LimitBlock {
    val headline =
      limits.weekly?.let {
        PanelHeadline(
          "${formatPercent(it.percentUsed)} do período semanal",
          formatResetCountdown(it.resetAtMs, nowMs),
          it.percentUsed,
        )
      } ?: PanelHeadline(
        "${formatPercent(limits.usagePercent)} usado",
        renewalText(limits.daysToRenew),
        limits.usagePercent,
      )
    val rows =
      buildList {
        limits.fiveHour?.let {
          add(PanelWindowRow("5h", it.percentUsed, formatResetCountdown(it.resetAtMs, nowMs)))
        }
        if (limits.weekly != null) {
          add(PanelWindowRow("mensal", limits.usagePercent, renewalText(limits.daysToRenew)))
        }
      }
    return LimitBlock(
      headline,
      rows,
      creditsLabel = "saldo ${formatCredits(
        limits.creditsRemaining,
      )} de ${formatCredits(limits.creditsTotal)} créditos",
      requestsLabel = "${formatNumber(limits.requestsThisPeriod)} requests este mês",
    )
  }

  private fun openCodeGoBlock(
    limits: OpenCodeGoLimits,
    nowMs: Long,
  ): LimitBlock? {
    val headline =
      limits.weekly?.let {
        PanelHeadline(
          "${formatPercent(it.percent)} do período semanal",
          formatResetCountdown(it.resetsAtMs, nowMs),
          it.percent,
        )
      }
    val rows =
      buildList {
        limits.rolling?.let {
          add(PanelWindowRow("5h", it.percent, formatResetCountdown(it.resetsAtMs, nowMs)))
        }
        limits.monthly?.let {
          add(PanelWindowRow("mensal", it.percent, formatResetCountdown(it.resetsAtMs, nowMs)))
        }
      }
    if (headline == null && rows.isEmpty()) return null
    return LimitBlock(headline, rows)
  }

  private fun codexBlock(
    limits: CodexLimits,
    nowMs: Long,
  ): LimitBlock? {
    val buckets = codexBuckets(limits)
    val headline =
      buckets.weekly?.let {
        PanelHeadline(
          "${formatPercent(it.percentUsed)} do período semanal",
          codexReset(it, nowMs),
          it.percentUsed,
        )
      } ?: buckets.monthly?.let {
        PanelHeadline(
          "${formatPercent(it.percentUsed)} usado",
          codexReset(it, nowMs),
          it.percentUsed,
        )
      }
    val rows =
      buildList {
        buckets.fiveHour?.let {
          add(PanelWindowRow("5h", it.percentUsed, codexReset(it, nowMs)))
        }
        if (buckets.weekly != null) {
          buckets.monthly?.let {
            add(PanelWindowRow("mensal", it.percentUsed, codexReset(it, nowMs)))
          }
        }
      }
    if (headline == null && rows.isEmpty()) return null
    return LimitBlock(headline, rows)
  }

  private fun codexReset(
    window: CodexWindow,
    nowMs: Long,
  ): String = window.resetsAtMs?.let { formatResetCountdown(it, nowMs) } ?: "sem reset informado"

  private fun codexBuckets(limits: CodexLimits): CodexBuckets {
    var fiveHour: CodexWindow? = null
    var weekly: CodexWindow? = null
    var monthly: CodexWindow? = null
    val slots =
      listOf(
        limits.primary to CodexSlot.FIVE_HOUR,
        limits.secondary to CodexSlot.WEEKLY,
        limits.monthly to CodexSlot.MONTHLY,
      )
    for ((window, fallback) in slots) {
      if (window == null) continue
      when (codexSlot(window, fallback)) {
        CodexSlot.FIVE_HOUR -> if (fiveHour == null) fiveHour = window
        CodexSlot.WEEKLY -> if (weekly == null) weekly = window
        CodexSlot.MONTHLY -> if (monthly == null) monthly = window
      }
    }
    return CodexBuckets(fiveHour, weekly, monthly)
  }

  private fun codexSlot(
    window: CodexWindow,
    fallback: CodexSlot,
  ): CodexSlot {
    val minutes = window.windowMinutes ?: return fallback
    return when {
      minutes <= 6 * 60 -> CodexSlot.FIVE_HOUR
      minutes <= 7 * 24 * 60 -> CodexSlot.WEEKLY
      else -> CodexSlot.MONTHLY
    }
  }

  private fun grokBlock(
    limits: GrokLimits,
    nowMs: Long,
  ): LimitBlock {
    val detail = formatResetCountdown(limits.periodEndMs, nowMs)
    val percent = limits.creditUsagePercent
    val headline =
      if (percent == null) {
        PanelHeadline("Uso semanal não informado pela conta", detail, null)
      } else {
        PanelHeadline("${formatPercent(percent)} do período semanal", detail, percent)
      }
    return LimitBlock(headline, emptyList())
  }

  private data class LimitBlock(
    val headline: PanelHeadline?,
    val rows: List<PanelWindowRow>,
    val creditsLabel: String? = null,
    val requestsLabel: String? = null,
  )

  private data class CodexBuckets(
    val fiveHour: CodexWindow?,
    val weekly: CodexWindow?,
    val monthly: CodexWindow?,
  )

  private enum class CodexSlot { FIVE_HOUR, WEEKLY, MONTHLY }
}
