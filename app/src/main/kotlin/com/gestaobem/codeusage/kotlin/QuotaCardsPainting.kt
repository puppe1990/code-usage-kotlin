package com.gestaobem.codeusage.kotlin

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.gestaobem.codeusage.PanelCard
import com.gestaobem.codeusage.PanelHeadline
import com.gestaobem.codeusage.PanelWindowRow

internal const val CARD_GAP = 10f

private const val CARD_PAD = 12f
private const val HEADER_H = 24f
private const val SUB_H = 20f
private const val NOTICE_H = 20f
private const val HEADLINE_H = 20f
private const val BAR_H = 7f
private const val BAR_GAP = 7f
private const val WINDOW_ROW_H = 20f
private const val FOOTER_H = 20f
private const val STATS_GAP = 6f
private const val STAT_ROW_H = 18f
private const val CARD_BOTTOM_PAD = 10f

internal fun cardHeight(card: PanelCard): Float {
  var height = CARD_PAD + HEADER_H + SUB_H
  if (card.statusNotice != null) height += NOTICE_H
  card.headline?.let {
    height += HEADLINE_H
    if (it.percent != null) height += BAR_H + BAR_GAP
  }
  height += card.windowRows.size * WINDOW_ROW_H
  if (card.creditsLabel != null || card.requestsLabel != null) height += FOOTER_H
  height += STATS_GAP + 3 * STAT_ROW_H + CARD_BOTTOM_PAD
  return height
}

internal fun QuotaView.drawProviderCard(
  canvas: Canvas,
  left: Float,
  right: Float,
  top: Float,
  card: PanelCard,
): Float {
  val bottom = top + cardHeight(card)
  val pressed = pressedRegion == "card:${card.provider.key}" || pressedRegion == "star:${card.provider.key}"
  val fill = if (pressed) SURFACE_PRESS else SURFACE
  val stroke = if (card.selected) ACCENT else LINE
  drawBox(canvas, left, top, right, bottom, 14f, fill, stroke, if (card.selected) 1.4f else 1f)

  val contentLeft = left + CARD_PAD
  val contentRight = right - CARD_PAD
  val contentWidth = contentRight - contentLeft
  cardRects[card.provider] = RectF(left, top, right, bottom)
  var cursor = top + CARD_PAD

  cursor = drawCardHeader(canvas, contentLeft, contentRight, contentWidth, cursor, card)
  cursor = drawCardSubRow(canvas, contentLeft, contentRight, contentWidth, cursor, card)
  if (card.statusNotice != null) {
    drawLabel(canvas, card.statusNotice, contentLeft, cursor + 13f, 11f, WARN, maxWidth = contentWidth)
    cursor += NOTICE_H
  }
  cursor = drawCardLimits(canvas, contentLeft, contentWidth, cursor, card)
  cursor = drawCardFooter(canvas, contentLeft, contentRight, contentWidth, cursor, card)
  drawCardStats(canvas, contentLeft, contentRight, contentWidth, cursor + STATS_GAP, card)
  return bottom
}

private fun QuotaView.drawCardHeader(
  canvas: Canvas,
  left: Float,
  right: Float,
  width: Float,
  top: Float,
  card: PanelCard,
): Float {
  val centerY = top + 12f
  val starCx = right - 8f
  drawStar(canvas, starCx, centerY, 7f, if (card.favorite) ACCENT else STAR_OFF)
  starRects[card.provider] = RectF(starCx - 15f, top - 2f, starCx + 15f, top + 26f)

  var titleRight = starCx - 16f
  val account = card.account
  if (account != null) {
    val chipTextW = measureLabel(account, 10f)
    val chipW = minOf(chipTextW + 16f, width * 0.42f)
    val chipLeft = titleRight - chipW
    val chipRect = RectF(chipLeft, top + 1f, titleRight, top + 21f)
    drawBox(canvas, chipLeft, top + 1f, titleRight, top + 21f, 10f, null, LINE_STRONG)
    drawLabel(
      canvas,
      account,
      (chipRect.left + chipRect.right) / 2f,
      top + 14f,
      10f,
      INK_DIM,
      align = Paint.Align.CENTER,
      maxWidth = chipW - 6f,
    )
    titleRight = chipLeft - 8f
  }

  drawProviderIcon(canvas, card.provider, left + 9f, centerY, 17f)
  val titleMax = titleRight - (left + 24f)
  drawLabel(canvas, card.title, left + 24f, top + 17f, 15.5f, INK, bold = true, maxWidth = titleMax)
  return top + HEADER_H
}

private fun QuotaView.drawCardSubRow(
  canvas: Canvas,
  left: Float,
  right: Float,
  width: Float,
  top: Float,
  card: PanelCard,
): Float {
  val baseline = top + 14f
  prepareText(10.5f, INK_DIM, align = Paint.Align.RIGHT)
  val updatedWidth = textPaint.measureText(card.updatedLabel)
  canvas.drawText(card.updatedLabel, right, baseline, textPaint)
  textPaint.textAlign = Paint.Align.LEFT

  val plan = card.planLabel
  if (plan != null) {
    val badge = plan.uppercase()
    val badgeMax = width - updatedWidth - 14f
    prepareText(9.5f, BADGE_FG, bold = true)
    val badgeText = fitLabel(badge, badgeMax - 12f)
    val badgeW = textPaint.measureText(badgeText) + 12f
    drawBox(canvas, left, top + 1f, left + badgeW, top + 17f, 8f, BADGE_BG)
    canvas.drawText(badgeText, left + 6f, top + 13f, textPaint)
    textPaint.textAlign = Paint.Align.LEFT
  }
  return top + SUB_H
}

private fun QuotaView.drawCardLimits(
  canvas: Canvas,
  left: Float,
  width: Float,
  top: Float,
  card: PanelCard,
): Float {
  var cursor = top
  val headline = card.headline
  if (headline != null) {
    cursor = drawHeadline(canvas, left, width, cursor, headline)
  }
  for (row in card.windowRows) {
    drawWindowRow(canvas, left, width, cursor, row)
    cursor += WINDOW_ROW_H
  }
  return cursor
}

private fun QuotaView.drawHeadline(
  canvas: Canvas,
  left: Float,
  width: Float,
  top: Float,
  headline: PanelHeadline,
): Float {
  prepareText(11f, INK_DIM, align = Paint.Align.RIGHT)
  val detailWidth = textPaint.measureText(headline.detail)
  canvas.drawText(headline.detail, left + width, top + 14f, textPaint)
  textPaint.textAlign = Paint.Align.LEFT
  val textMax = width - detailWidth - if (headline.detail.isEmpty()) 0f else 10f
  drawLabel(canvas, headline.text, left, top + 14f, 13f, INK, bold = true, maxWidth = textMax)
  var cursor = top + HEADLINE_H
  val percent = headline.percent
  if (percent != null) {
    drawLimitBar(canvas, left, cursor, width, BAR_H, percent)
    cursor += BAR_H + BAR_GAP
  }
  return cursor
}

private fun QuotaView.drawWindowRow(
  canvas: Canvas,
  left: Float,
  width: Float,
  top: Float,
  row: PanelWindowRow,
) {
  val baseline = top + 13f
  val labelWidth = measureLabel(row.label, 11f)
  drawLabel(canvas, row.label, left, baseline, 11f, INK_DIM)
  val meta = "${Math.round(row.percent)}% · ${row.detail}"
  prepareText(11f, INK_SOFT, align = Paint.Align.RIGHT)
  val metaWidth = textPaint.measureText(meta)
  canvas.drawText(meta, left + width, baseline, textPaint)
  textPaint.textAlign = Paint.Align.LEFT
  val barLeft = left + labelWidth + 10f
  val barRight = left + width - metaWidth - 12f
  if (barRight - barLeft >= 22f) {
    drawLimitBar(canvas, barLeft, top + 7f, barRight - barLeft, 4f, row.percent)
  }
}

private fun QuotaView.drawCardFooter(
  canvas: Canvas,
  left: Float,
  right: Float,
  width: Float,
  top: Float,
  card: PanelCard,
): Float {
  val credits = card.creditsLabel
  val requests = card.requestsLabel
  if (credits == null && requests == null) return top
  val baseline = top + 13f
  if (requests != null) {
    prepareText(10.5f, INK_DIM, align = Paint.Align.RIGHT)
    val requestWidth = textPaint.measureText(requests)
    canvas.drawText(requests, right, baseline, textPaint)
    textPaint.textAlign = Paint.Align.LEFT
    if (credits != null) {
      drawLabel(canvas, credits, left, baseline, 10.5f, INK_DIM, maxWidth = width - requestWidth - 12f)
    }
  } else if (credits != null) {
    drawLabel(canvas, credits, left, baseline, 10.5f, INK_DIM, maxWidth = width)
  }
  return top + FOOTER_H
}

private fun QuotaView.drawCardStats(
  canvas: Canvas,
  left: Float,
  right: Float,
  width: Float,
  top: Float,
  card: PanelCard,
) {
  val valueRight = left + width * 0.58f
  var cursor = top
  for (stat in card.stats) {
    val baseline = cursor + 12f
    drawLabel(canvas, stat.label.uppercase(), left, baseline, 10f, QUIET, letterSpacing = 0.08f)
    drawLabel(
      canvas,
      stat.value,
      valueRight,
      baseline,
      12f,
      INK,
      bold = true,
      align = Paint.Align.RIGHT,
      maxWidth =
        width * 0.42f,
    )
    drawLabel(canvas, stat.detail, right, baseline, 10.5f, INK_DIM, align = Paint.Align.RIGHT, maxWidth = width * 0.4f)
    cursor += STAT_ROW_H
  }
}
