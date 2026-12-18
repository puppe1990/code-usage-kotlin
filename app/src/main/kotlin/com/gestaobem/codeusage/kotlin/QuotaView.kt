package com.gestaobem.codeusage.kotlin

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.gestaobem.codeusage.PanelModel
import com.gestaobem.codeusage.PanelModelBuilder
import com.gestaobem.codeusage.Provider
import com.gestaobem.codeusage.QuotaState

internal class QuotaView(
  context: Context,
) : View(context),
  QuotaPaints {
  var state: QuotaState = QuotaState()
    set(value) {
      field = value
      rebuildModel()
      invalidate()
    }

  var floatingActive: Boolean = false
    set(value) {
      if (field == value) return
      field = value
      invalidate()
    }

  var onRefresh: () -> Unit = {}
  var onToggleFloating: () -> Unit = {}
  var onCycleHarness: () -> Unit = {}
  var onSelectHarness: (Provider) -> Unit = {}
  var onToggleFavorite: (Provider) -> Unit = {}

  internal val density = resources.displayMetrics.density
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

  internal val refreshRect = RectF()
  internal val floatRect = RectF()
  internal val barRect = RectF()
  internal val starRects = mutableMapOf<Provider, RectF>()
  internal val cardRects = mutableMapOf<Provider, RectF>()
  internal var pressedRegion: String? = null

  private val outerPad = 14f
  private val maxContentWidth = 620f
  private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop / density
  private var model: PanelModel? = null
  private var scrollOffset = 0f
  private var maxScroll = 0f
  private var contentTop = 0f
  private var downX = 0f
  private var downY = 0f
  private var downScroll = 0f
  private var dragging = false

  init {
    isClickable = true
    setBackgroundColor(BG)
  }

  private fun rebuildModel() {
    val current = state
    val snapshot =
      current.snapshot ?: run {
        model = null
        return
      }
    model =
      PanelModelBuilder.build(
        snapshot,
        current.harness,
        System.currentTimeMillis(),
        notice =
          current.error?.let {
            "bridge: $it"
          },
        favorites = current.favorites,
      )
  }

  override fun onDraw(canvas: Canvas) {
    val widthDp = width / density
    val heightDp = height / density
    val left = maxOf(outerPad, (widthDp - maxContentWidth) / 2f)
    val right = minOf(widthDp - outerPad, left + maxContentWidth)
    canvas.save()
    canvas.scale(density, density)
    fillPaint.color = BG
    canvas.drawRect(0f, 0f, widthDp, heightDp, fillPaint)

    val current = state
    val currentModel = model
    var chromeBottom = drawChromeHeader(canvas, left, right, current, currentModel)
    chromeBottom = drawChromeBar(canvas, left, right, chromeBottom + 2f, current, currentModel)
    val notice = currentModel?.notice ?: current.error?.let { error -> "bridge: $error" }
    if (notice != null) {
      chromeBottom = drawChromeNotice(canvas, left, right, chromeBottom + 6f, notice)
    }
    val cardsTop = chromeBottom + 8f

    scrollOffset = scrollOffset.coerceIn(0f, maxScroll)
    canvas.save()
    canvas.clipRect(0f, cardsTop, widthDp, heightDp)
    canvas.translate(0f, cardsTop - scrollOffset)
    cardRects.clear()
    starRects.clear()
    var cursor = 0f
    if (currentModel != null) {
      for (card in currentModel.cards) {
        cursor = drawProviderCard(canvas, left, right, cursor, card) + CARD_GAP
      }
      cursor = drawFooter(canvas, left, right, cursor + 2f, currentModel)
    } else {
      cursor = drawEmptyState(canvas, left, right, current, cursor + 4f)
    }
    canvas.restore()

    contentTop = cardsTop
    maxScroll = maxOf(0f, cursor - (heightDp - cardsTop))
    scrollOffset = scrollOffset.coerceIn(0f, maxScroll)
    if (maxScroll > 0f) drawScrollbar(canvas, widthDp, heightDp, cardsTop, cursor)
    canvas.restore()
  }

  private fun drawScrollbar(
    canvas: Canvas,
    widthDp: Float,
    heightDp: Float,
    top: Float,
    contentHeight: Float,
  ) {
    val trackTop = top + 4f
    val trackHeight = heightDp - top - 8f
    if (trackHeight <= 0f) return
    val visible = heightDp - top
    val thumbHeight = maxOf(28f, trackHeight * (visible / maxOf(contentHeight, visible)))
    val progress = if (maxScroll > 0f) scrollOffset / maxScroll else 0f
    val thumbTop = trackTop + (trackHeight - thumbHeight) * progress
    fillPaint.color = LINE_STRONG
    val x = widthDp - 4f
    canvas.drawRoundRect(RectF(x, thumbTop, x + 2.5f, thumbTop + thumbHeight), 1.5f, 1.5f, fillPaint)
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    val x = event.x / density
    val y = event.y / density
    return when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> handleDown(x, y)
      MotionEvent.ACTION_MOVE -> handleMove(x, y)
      MotionEvent.ACTION_UP -> handleUp(x, y)
      MotionEvent.ACTION_CANCEL -> {
        pressedRegion = null
        dragging = false
        invalidate()
        true
      }
      else -> true
    }
  }

  private fun handleDown(
    x: Float,
    y: Float,
  ): Boolean {
    downX = x
    downY = y
    downScroll = scrollOffset
    dragging = false
    pressedRegion = hitRegion(x, y)
    invalidate()
    return true
  }

  private fun handleMove(
    x: Float,
    y: Float,
  ): Boolean {
    val dx = x - downX
    val dy = y - downY
    if (!dragging && (Math.abs(dy) > touchSlop || Math.abs(dx) > touchSlop)) {
      dragging = true
      pressedRegion = null
      invalidate()
    }
    if (dragging) {
      scrollOffset = (downScroll - dy).coerceIn(0f, maxScroll)
      invalidate()
    }
    return true
  }

  private fun handleUp(
    x: Float,
    y: Float,
  ): Boolean {
    if (!dragging) {
      val region = hitRegion(x, y)
      if (region != null && region == pressedRegion) trigger(region)
    }
    pressedRegion = null
    dragging = false
    invalidate()
    return true
  }

  private fun hitRegion(
    x: Float,
    y: Float,
  ): String? {
    if (refreshRect.contains(x, y)) return "refresh"
    if (floatRect.contains(x, y)) return "float"
    if (barRect.contains(x, y)) return "bar"
    if (y < contentTop) return null
    val contentY = y - contentTop + scrollOffset
    for ((provider, rect) in starRects) {
      if (rect.contains(x, contentY)) return "star:${provider.key}"
    }
    for ((provider, rect) in cardRects) {
      if (rect.contains(x, contentY)) return "card:${provider.key}"
    }
    return null
  }

  private fun trigger(region: String) {
    when {
      region == "refresh" -> onRefresh()
      region == "float" -> onToggleFloating()
      region == "bar" -> onCycleHarness()
      region.startsWith("star:") -> {
        val key = region.substringAfter(':')
        Provider.fromKey(key)?.let(onToggleFavorite)
      }
      region.startsWith("card:") -> {
        val key = region.substringAfter(':')
        Provider.fromKey(key)?.let(onSelectHarness)
      }
    }
  }
}
