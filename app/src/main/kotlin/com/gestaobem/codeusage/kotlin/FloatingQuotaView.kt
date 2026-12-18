package com.gestaobem.codeusage.kotlin

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.gestaobem.codeusage.BAR_LOADING
import com.gestaobem.codeusage.Provider
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val PILL_HEIGHT = 42f
private const val PAD_H = 12f
private const val ICON_SIZE = 18f
private const val ICON_GAP = 8f
private const val VALUE_GAP = 8f
private const val CLOSE_GAP = 8f
private const val CLOSE_WIDTH = 18f
private const val LONG_PRESS_MS = 450L

internal class FloatingQuotaView(
  context: Context,
) : View(context),
  QuotaPaints {
  override val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  override val strokePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }
  override val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  override val barShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  override val providerIcons = ProviderIcons(context)

  var harness: Provider = Provider.COMMAND_CODE
    set(value) {
      if (field == value) return
      field = value
      requestLayout()
      invalidate()
    }

  var valueText: String = BAR_LOADING
    set(value) {
      if (field == value) return
      field = value
      requestLayout()
      invalidate()
    }

  var errorState: Boolean = false
    set(value) {
      if (field == value) return
      field = value
      invalidate()
    }

  var onCycle: () -> Unit = {}
  var onOpen: () -> Unit = {}
  var onClose: () -> Unit = {}
  var onDragStart: () -> Unit = {}
  var onDrag: (Float, Float) -> Unit = { _, _ -> }
  var onDragEnd: () -> Unit = {}

  private val density = resources.displayMetrics.density
  private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
  private val handler = Handler(Looper.getMainLooper())
  private var downRawX = 0f
  private var downRawY = 0f
  private var dragging = false
  private var moved = false
  private var longPressed = false
  private var closePressed = false
  private val longPress =
    Runnable {
      if (!moved && !dragging) {
        longPressed = true
        onOpen()
      }
    }

  override fun onMeasure(
    widthMeasureSpec: Int,
    heightMeasureSpec: Int,
  ) {
    val dpWidth = computeWidthDp()
    setMeasuredDimension((dpWidth * density).roundToInt(), (PILL_HEIGHT * density).roundToInt())
  }

  private fun computeWidthDp(): Float {
    val titleWidth = measureLabel(harness.displayName, 12f, bold = true)
    val valueWidth = measureLabel(valueText, 12.5f, bold = true)
    return PAD_H + ICON_SIZE + ICON_GAP + titleWidth + VALUE_GAP + valueWidth + CLOSE_GAP + CLOSE_WIDTH + PAD_H
  }

  override fun onDraw(canvas: Canvas) {
    canvas.save()
    canvas.scale(density, density)
    val widthDp = width / density
    val heightDp = height / density
    val cy = heightDp / 2f
    drawBox(canvas, 0.5f, 0.5f, widthDp - 0.5f, heightDp - 0.5f, heightDp / 2f, SURFACE, LINE_STRONG)

    var x = PAD_H
    drawProviderIcon(canvas, harness, x + ICON_SIZE / 2f, cy, ICON_SIZE)
    x += ICON_SIZE + ICON_GAP
    drawLabel(canvas, harness.displayName, x, cy + 4.2f, 12f, INK, bold = true)
    x += measureLabel(harness.displayName, 12f, bold = true) + VALUE_GAP
    val valueColor = if (errorState) WARN else ACCENT
    drawLabel(canvas, valueText, x, cy + 4.2f, 12.5f, valueColor, bold = true)

    val closeCx = widthDp - PAD_H - CLOSE_WIDTH / 2f
    strokePaint.color = INK_DIM
    strokePaint.strokeWidth = 1.6f
    canvas.drawLine(closeCx - 4f, cy - 4f, closeCx + 4f, cy + 4f, strokePaint)
    canvas.drawLine(closeCx - 4f, cy + 4f, closeCx + 4f, cy - 4f, strokePaint)
    canvas.restore()
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    val xDp = event.x / density
    return when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> handleDown(event, xDp)
      MotionEvent.ACTION_MOVE -> handleMove(event)
      MotionEvent.ACTION_UP -> handleUp(xDp)
      MotionEvent.ACTION_CANCEL -> handleCancel()
      else -> false
    }
  }

  private fun handleDown(
    event: MotionEvent,
    xDp: Float,
  ): Boolean {
    downRawX = event.rawX
    downRawY = event.rawY
    dragging = false
    moved = false
    longPressed = false
    closePressed = xDp >= width / density - (PAD_H + CLOSE_WIDTH + 4f)
    if (!closePressed) handler.postDelayed(longPress, LONG_PRESS_MS)
    return true
  }

  private fun handleMove(event: MotionEvent): Boolean {
    val dx = event.rawX - downRawX
    val dy = event.rawY - downRawY
    if (!dragging && !longPressed && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
      dragging = true
      moved = true
      handler.removeCallbacks(longPress)
      onDragStart()
    }
    if (dragging) onDrag(dx, dy)
    return true
  }

  private fun handleUp(xDp: Float): Boolean {
    handler.removeCallbacks(longPress)
    if (dragging) {
      onDragEnd()
    } else if (!longPressed) {
      when {
        closePressed && xDp >= width / density - (PAD_H + CLOSE_WIDTH + 8f) -> onClose()
        !closePressed -> onCycle()
      }
    }
    dragging = false
    return true
  }

  private fun handleCancel(): Boolean {
    handler.removeCallbacks(longPress)
    if (dragging) onDragEnd()
    dragging = false
    return true
  }
}
