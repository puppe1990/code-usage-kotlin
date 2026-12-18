package com.gestaobem.codeusage.kotlin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.gestaobem.codeusage.Provider

internal class ProviderIcons(
  context: Context,
) {
  private val bitmaps: Map<Provider, Bitmap?> =
    mapOf(
      Provider.COMMAND_CODE to load(context, R.drawable.ic_provider_command_code),
      Provider.GROK to load(context, R.drawable.ic_provider_grok),
      Provider.OPEN_CODE to load(context, R.drawable.ic_provider_opencode),
      Provider.CODEX to load(context, R.drawable.ic_provider_codex),
    )
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

  fun draw(
    canvas: Canvas,
    provider: Provider,
    cx: Float,
    cy: Float,
    size: Float,
  ) {
    val bitmap = bitmaps[provider] ?: return
    val half = size / 2f
    canvas.drawBitmap(bitmap, null, RectF(cx - half, cy - half, cx + half, cy + half), paint)
  }

  private fun load(
    context: Context,
    id: Int,
  ): Bitmap? = runCatching { BitmapFactory.decodeResource(context.resources, id) }.getOrNull()
}
