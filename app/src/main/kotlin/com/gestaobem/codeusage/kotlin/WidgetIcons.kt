package com.gestaobem.codeusage.kotlin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.gestaobem.codeusage.Provider
import kotlin.math.ceil

internal class WidgetIcons(
  context: Context,
) : QuotaPaints {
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

  fun provider(
    provider: Provider,
    sizeDp: Float,
    density: Float,
  ): Bitmap =
    render(sizeDp, density) { canvas, size ->
      drawProviderIcon(canvas, provider, size / 2f, size / 2f, size * 0.92f)
    }

  fun cycle(
    sizeDp: Float,
    density: Float,
  ): Bitmap =
    render(sizeDp, density) { canvas, size ->
      drawCycleIcon(canvas, size / 2f, size / 2f)
    }

  fun refresh(
    sizeDp: Float,
    density: Float,
  ): Bitmap =
    render(sizeDp, density) { canvas, size ->
      drawRefreshIcon(canvas, size / 2f, size / 2f, spinning = false, color = INK_DIM)
    }

  fun open(
    sizeDp: Float,
    density: Float,
  ): Bitmap =
    render(sizeDp, density) { canvas, size ->
      drawOpenIcon(canvas, size / 2f, size / 2f)
    }

  private fun render(
    sizeDp: Float,
    density: Float,
    draw: (Canvas, Float) -> Unit,
  ): Bitmap {
    val sizePx = ceil(sizeDp * density).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(density, density)
    draw(canvas, sizeDp)
    return bitmap
  }
}
