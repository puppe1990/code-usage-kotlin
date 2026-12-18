package com.gestaobem.codeusage.kotlin

import android.graphics.Paint

internal const val BG = 0xFF0E1118.toInt()
internal const val SURFACE = 0xFF151B26.toInt()
internal const val SURFACE_RAISED = 0xFF1A2130.toInt()
internal const val SURFACE_PRESS = 0xFF212A3B.toInt()
internal const val INK = 0xFFE8ECF3.toInt()
internal const val INK_DIM = 0xFF93A0B4.toInt()
internal const val INK_SOFT = 0xFFC3CEDF.toInt()
internal const val QUIET = 0xFF6B7688.toInt()
internal const val LINE = 0xFF242C3A.toInt()
internal const val LINE_STRONG = 0xFF374256.toInt()
internal const val ACCENT = 0xFFBFDBFE.toInt()
internal const val BADGE_BG = 0xFF1B2E4A.toInt()
internal const val BADGE_FG = 0xFF93C5FD.toInt()
internal const val GOOD = 0xFF4ADE80.toInt()
internal const val WARN = 0xFFFACC15.toInt()
internal const val DANGER = 0xFFF87171.toInt()
internal const val TRACK = 0xFF262E3C.toInt()
internal const val STAR_OFF = 0xFF5F6B80.toInt()
internal const val NOTICE_BG = 0xFF33260F.toInt()
internal const val NOTICE_FG = 0xFFFACC15.toInt()

internal interface QuotaPaints {
  val fillPaint: Paint
  val strokePaint: Paint
  val textPaint: Paint
  val barShaderPaint: Paint
  val providerIcons: ProviderIcons
}
