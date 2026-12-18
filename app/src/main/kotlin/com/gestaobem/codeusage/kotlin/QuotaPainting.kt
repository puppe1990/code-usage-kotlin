package com.gestaobem.codeusage.kotlin

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.gestaobem.codeusage.Provider

internal fun QuotaPaints.drawBox(
  canvas: Canvas,
  left: Float,
  top: Float,
  right: Float,
  bottom: Float,
  radius: Float,
  fillColor: Int?,
  strokeColor: Int? = null,
  strokeWidth: Float = 1f,
) {
  val rect = RectF(left, top, right, bottom)
  if (fillColor != null) {
    fillPaint.color = fillColor
    canvas.drawRoundRect(rect, radius, radius, fillPaint)
  }
  if (strokeColor != null) {
    strokePaint.color = strokeColor
    strokePaint.strokeWidth = strokeWidth
    canvas.drawRoundRect(rect, radius, radius, strokePaint)
  }
}

internal fun QuotaPaints.prepareText(
  size: Float,
  color: Int,
  bold: Boolean = false,
  align: Paint.Align = Paint.Align.LEFT,
  letterSpacing: Float = 0f,
) {
  textPaint.textSize = size
  textPaint.color = color
  textPaint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
  textPaint.textAlign = align
  textPaint.letterSpacing = letterSpacing
}

internal fun QuotaPaints.fitLabel(
  label: String,
  maxWidth: Float,
): String {
  if (maxWidth <= 0f) return ""
  if (textPaint.measureText(label) <= maxWidth) return label
  var cut = label.length
  while (cut > 1 && textPaint.measureText(label.substring(0, cut) + "…") > maxWidth) cut--
  return label.substring(0, cut) + "…"
}

internal fun QuotaPaints.drawLabel(
  canvas: Canvas,
  label: String,
  x: Float,
  baseline: Float,
  size: Float,
  color: Int,
  bold: Boolean = false,
  align: Paint.Align = Paint.Align.LEFT,
  letterSpacing: Float = 0f,
  maxWidth: Float = 0f,
) {
  prepareText(size, color, bold, align = align, letterSpacing = letterSpacing)
  val shown = if (maxWidth > 0f) fitLabel(label, maxWidth) else label
  canvas.drawText(shown, x, baseline, textPaint)
  textPaint.letterSpacing = 0f
  textPaint.textAlign = Paint.Align.LEFT
}

internal fun QuotaPaints.measureLabel(
  label: String,
  size: Float,
  bold: Boolean = false,
): Float {
  prepareText(size, INK, bold)
  return textPaint.measureText(label)
}

internal fun QuotaPaints.drawLimitBar(
  canvas: Canvas,
  left: Float,
  top: Float,
  width: Float,
  height: Float,
  percent: Double,
) {
  val radius = height / 2f
  fillPaint.color = TRACK
  canvas.drawRoundRect(RectF(left, top, left + width, top + height), radius, radius, fillPaint)
  val clamped = percent.coerceIn(0.0, 100.0)
  val filled = width * (clamped / 100.0).toFloat()
  if (filled < 1f) return
  val shader =
    LinearGradient(
      left,
      top,
      left + filled,
      top,
      intArrayOf(GOOD, WARN, DANGER),
      floatArrayOf(0f, 0.6f, 1f),
      Shader.TileMode.CLAMP,
    )
  barShaderPaint.shader = shader
  canvas.drawRoundRect(RectF(left, top, left + filled, top + height), radius, radius, barShaderPaint)
  barShaderPaint.shader = null
}

internal fun QuotaPaints.drawProviderIcon(
  canvas: Canvas,
  provider: Provider,
  cx: Float,
  cy: Float,
  size: Float,
) {
  val half = size / 2f
  when (provider) {
    Provider.COMMAND_CODE -> drawCommandCodeIcon(canvas, cx, cy, half)
    Provider.GROK -> drawGrokIcon(canvas, cx, cy, half)
    Provider.OPEN_CODE -> drawOpenCodeIcon(canvas, cx, cy, half)
    Provider.CODEX -> drawCodexIcon(canvas, cx, cy, half)
  }
}

private fun QuotaPaints.drawCommandCodeIcon(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  half: Float,
) {
  fillPaint.color = INK
  canvas.drawRoundRect(RectF(cx - half, cy - half, cx + half, cy + half), half * 0.3f, half * 0.3f, fillPaint)
  strokePaint.color = BG
  strokePaint.strokeWidth = half * 0.34f
  val arm = half * 0.56f
  canvas.drawLine(cx - arm, cy, cx + arm, cy, strokePaint)
  canvas.drawLine(cx, cy - arm, cx, cy + arm, strokePaint)
  val diag = arm * 0.7f
  canvas.drawLine(cx - diag, cy - diag, cx + diag, cy + diag, strokePaint)
  canvas.drawLine(cx - diag, cy + diag, cx + diag, cy - diag, strokePaint)
}

private fun QuotaPaints.drawGrokIcon(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  half: Float,
) {
  strokePaint.color = INK
  strokePaint.strokeWidth = half * 0.28f
  canvas.drawCircle(cx, cy, half * 0.74f, strokePaint)
  canvas.drawLine(cx - half * 0.6f, cy + half * 0.6f, cx + half * 0.6f, cy - half * 0.6f, strokePaint)
}

private fun QuotaPaints.drawOpenCodeIcon(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  half: Float,
) {
  strokePaint.color = INK
  strokePaint.strokeWidth = half * 0.24f
  canvas.drawRect(cx - half * 0.82f, cy - half * 0.82f, cx + half * 0.82f, cy + half * 0.82f, strokePaint)
  fillPaint.color = INK
  canvas.drawRect(cx - half * 0.42f, cy - half * 0.42f, cx + half * 0.42f, cy + half * 0.42f, fillPaint)
}

private fun QuotaPaints.drawCodexIcon(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  half: Float,
) {
  strokePaint.color = INK
  strokePaint.strokeWidth = half * 0.22f
  canvas.drawCircle(cx, cy, half * 0.84f, strokePaint)
  val chevron = Path()
  chevron.moveTo(cx - half * 0.36f, cy - half * 0.24f)
  chevron.lineTo(cx - half * 0.06f, cy)
  chevron.lineTo(cx - half * 0.36f, cy + half * 0.24f)
  canvas.drawPath(chevron, strokePaint)
  canvas.drawLine(cx + half * 0.06f, cy + half * 0.24f, cx + half * 0.4f, cy + half * 0.24f, strokePaint)
}

internal fun QuotaPaints.drawStar(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  radius: Float,
  color: Int,
) {
  val path = Path()
  val inner = radius * 0.46f
  for (index in 0 until 10) {
    val angle = Math.toRadians(-90.0 + index * 36.0)
    val r = if (index % 2 == 0) radius else inner
    val x = cx + (r * Math.cos(angle)).toFloat()
    val y = cy + (r * Math.sin(angle)).toFloat()
    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
  }
  path.close()
  fillPaint.color = color
  canvas.drawPath(path, fillPaint)
}

internal fun QuotaPaints.drawRefreshIcon(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  spinning: Boolean,
  color: Int = INK,
) {
  val radius = 6.5f
  strokePaint.color = color
  strokePaint.strokeWidth = 1.8f
  if (spinning) {
    val start = (System.currentTimeMillis() / 8 % 360).toFloat()
    canvas.drawArc(RectF(cx - radius, cy - radius, cx + radius, cy + radius), start, 250f, false, strokePaint)
    return
  }
  canvas.drawArc(RectF(cx - radius, cy - radius, cx + radius, cy + radius), -50f, 290f, false, strokePaint)
  val angle = Math.toRadians(240.0)
  val ax = cx + (radius * Math.cos(angle)).toFloat()
  val ay = cy + (radius * Math.sin(angle)).toFloat()
  val dirX = (-Math.sin(angle)).toFloat()
  val dirY = Math.cos(angle).toFloat()
  val perpX = -dirY
  val perpY = dirX
  val arrow = Path()
  arrow.moveTo(ax + dirX * 3.4f, ay + dirY * 3.4f)
  arrow.lineTo(ax - dirX * 1.2f + perpX * 3.2f, ay - dirY * 1.2f + perpY * 3.2f)
  arrow.lineTo(ax - dirX * 1.2f - perpX * 3.2f, ay - dirY * 1.2f - perpY * 3.2f)
  arrow.close()
  fillPaint.color = color
  canvas.drawPath(arrow, fillPaint)
}

internal fun QuotaPaints.drawFloatingIcon(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  active: Boolean,
) {
  val color = if (active) BG else INK
  strokePaint.color = color
  strokePaint.strokeWidth = 1.6f
  canvas.drawRoundRect(RectF(cx - 7f, cy - 6f, cx + 7f, cy + 6f), 2.5f, 2.5f, strokePaint)
  fillPaint.color = color
  canvas.drawRoundRect(RectF(cx - 4.5f, cy + 1.5f, cx + 4.5f, cy + 4.2f), 1.2f, 1.2f, fillPaint)
}

internal fun QuotaPaints.drawCycleIcon(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  color: Int = INK_DIM,
) {
  strokePaint.color = color
  strokePaint.strokeWidth = 1.6f
  canvas.drawLine(cx - 5.5f, cy - 2.5f, cx + 5.5f, cy - 2.5f, strokePaint)
  val top = Path()
  top.moveTo(cx + 2.8f, cy - 5f)
  top.lineTo(cx + 5.5f, cy - 2.5f)
  top.lineTo(cx + 2.8f, cy)
  canvas.drawPath(top, strokePaint)
  canvas.drawLine(cx + 5.5f, cy + 2.5f, cx - 5.5f, cy + 2.5f, strokePaint)
  val bottom = Path()
  bottom.moveTo(cx - 2.8f, cy)
  bottom.lineTo(cx - 5.5f, cy + 2.5f)
  bottom.lineTo(cx - 2.8f, cy + 5f)
  canvas.drawPath(bottom, strokePaint)
}

internal fun QuotaPaints.drawOpenIcon(
  canvas: Canvas,
  cx: Float,
  cy: Float,
  color: Int = INK_DIM,
) {
  strokePaint.color = color
  strokePaint.strokeWidth = 1.6f
  val box = Path()
  box.moveTo(cx + 1.5f, cy - 5.5f)
  box.lineTo(cx - 4f, cy - 5.5f)
  box.quadTo(cx - 5.5f, cy - 5.5f, cx - 5.5f, cy - 4f)
  box.lineTo(cx - 5.5f, cy + 4f)
  box.quadTo(cx - 5.5f, cy + 5.5f, cx - 4f, cy + 5.5f)
  box.lineTo(cx + 3.5f, cy + 5.5f)
  box.quadTo(cx + 5f, cy + 5.5f, cx + 5f, cy + 4f)
  box.lineTo(cx + 5f, cy - 1.5f)
  canvas.drawPath(box, strokePaint)
  canvas.drawLine(cx - 0.5f, cy + 0.5f, cx + 5f, cy - 5f, strokePaint)
  val head = Path()
  head.moveTo(cx + 1.5f, cy - 5.2f)
  head.lineTo(cx + 5.2f, cy - 5.2f)
  head.lineTo(cx + 5.2f, cy - 1.5f)
  canvas.drawPath(head, strokePaint)
}
