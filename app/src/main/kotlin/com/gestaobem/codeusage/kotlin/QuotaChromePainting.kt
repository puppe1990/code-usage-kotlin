package com.gestaobem.codeusage.kotlin

import android.graphics.Canvas
import android.graphics.Paint
import com.gestaobem.codeusage.PanelModel
import com.gestaobem.codeusage.QuotaState

internal const val HEADER_HEIGHT = 54f
internal const val BAR_HEIGHT = 62f
internal const val NOTICE_HEIGHT = 30f
internal const val FOOTER_HEIGHT = 26f

internal fun QuotaView.drawChromeHeader(
  canvas: Canvas,
  left: Float,
  right: Float,
  state: QuotaState,
  model: PanelModel?,
): Float {
  drawLabel(canvas, "Code Usage", left, 30f, 20f, INK, bold = true)
  val subtitle =
    when {
      model != null -> "cotas de IA · ${model.generatedLabel}"
      state.loading -> "cotas de IA · carregando…"
      else -> "cotas de IA · aguardando bridge"
    }
  drawLabel(canvas, subtitle, left, 47f, 10.5f, INK_DIM, maxWidth = right - left - 104f)

  val cx = right - 20f
  val cy = 24f
  val pressed = pressedRegion == "refresh"
  drawBox(
    canvas,
    cx - 17f,
    cy - 17f,
    cx + 17f,
    cy + 17f,
    17f,
    if (pressed) SURFACE_PRESS else SURFACE_RAISED,
    LINE,
  )
  drawRefreshIcon(canvas, cx, cy, state.loading)
  refreshRect.set(cx - 24f, cy - 24f, cx + 24f, cy + 24f)

  val floatCx = right - 60f
  val floatPressed = pressedRegion == "float"
  drawBox(
    canvas,
    floatCx - 17f,
    cy - 17f,
    floatCx + 17f,
    cy + 17f,
    17f,
    when {
      floatingActive -> ACCENT
      floatPressed -> SURFACE_PRESS
      else -> SURFACE_RAISED
    },
    if (floatingActive) ACCENT else LINE,
  )
  drawFloatingIcon(canvas, floatCx, cy, floatingActive)
  floatRect.set(floatCx - 24f, cy - 24f, floatCx + 24f, cy + 24f)
  return HEADER_HEIGHT
}

internal fun QuotaView.drawChromeBar(
  canvas: Canvas,
  left: Float,
  right: Float,
  top: Float,
  state: QuotaState,
  model: PanelModel?,
): Float {
  val bottom = top + BAR_HEIGHT
  val pressed = pressedRegion == "bar"
  drawBox(canvas, left, top, right, bottom, 14f, if (pressed) SURFACE_PRESS else SURFACE, LINE)

  val harness = state.harness
  val cy = (top + bottom) / 2f
  drawProviderIcon(canvas, harness, left + 25f, cy - 4f, 19f)

  val value = model?.bar?.value ?: "–"
  prepareText(13f, ACCENT, bold = true, align = Paint.Align.RIGHT)
  val valueWidth = textPaint.measureText(value)
  canvas.drawText(value, right - 14f, top + 26f, textPaint)
  textPaint.textAlign = Paint.Align.LEFT

  val titleLeft = left + 44f
  val titleMax = right - 14f - valueWidth - 12f - titleLeft
  drawLabel(canvas, harness.displayName, titleLeft, top + 25f, 13.5f, INK, bold = true, maxWidth = titleMax)
  drawLabel(canvas, "toque para trocar o harness", titleLeft, top + 43f, 10f, QUIET, maxWidth = right - titleLeft - 14f)
  barRect.set(left, top, right, bottom)
  return bottom
}

internal fun QuotaView.drawChromeNotice(
  canvas: Canvas,
  left: Float,
  right: Float,
  top: Float,
  notice: String,
): Float {
  val bottom = top + NOTICE_HEIGHT
  drawBox(canvas, left, top, right, bottom, 9f, NOTICE_BG)
  fillPaint.color = NOTICE_FG
  canvas.drawCircle(left + 14f, top + NOTICE_HEIGHT / 2f, 3f, fillPaint)
  drawLabel(canvas, notice, left + 24f, top + 19f, 11f, NOTICE_FG, maxWidth = right - left - 36f)
  return bottom
}

internal fun QuotaView.drawEmptyState(
  canvas: Canvas,
  left: Float,
  right: Float,
  state: QuotaState,
  top: Float,
): Float {
  val centerX = (left + right) / 2f
  val width = right - left
  val title = if (state.error != null) "sem dados do bridge" else "carregando cotas…"
  drawLabel(canvas, title, centerX, top + 46f, 15f, INK, bold = true, align = Paint.Align.CENTER, maxWidth = width)
  val detail = state.error ?: "iniciando o bridge local no Termux"
  drawLabel(canvas, detail, centerX, top + 68f, 11.5f, INK_DIM, align = Paint.Align.CENTER, maxWidth = width - 20f)
  drawLabel(
    canvas,
    "toque em ↻ para tentar de novo",
    centerX,
    top + 90f,
    10.5f,
    QUIET,
    align = Paint.Align.CENTER,
    maxWidth = width,
  )
  return top + 110f
}

internal fun QuotaView.drawFooter(
  canvas: Canvas,
  left: Float,
  right: Float,
  top: Float,
  model: PanelModel,
): Float {
  val centerX = (left + right) / 2f
  drawLabel(
    canvas,
    "★ fixa o harness na barra · toque na barra para trocar",
    centerX,
    top + 16f,
    10f,
    QUIET,
    align = Paint.Align.CENTER,
    maxWidth = right - left,
  )
  return top + FOOTER_HEIGHT
}
