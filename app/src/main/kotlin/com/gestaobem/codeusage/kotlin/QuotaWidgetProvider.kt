package com.gestaobem.codeusage.kotlin

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import com.gestaobem.codeusage.BRIDGE_LOOPBACK_URL
import com.gestaobem.codeusage.BridgeError
import com.gestaobem.codeusage.BridgeStartGate
import com.gestaobem.codeusage.HttpBridgeTransport
import com.gestaobem.codeusage.Provider
import com.gestaobem.codeusage.SnapshotClient
import com.gestaobem.codeusage.floatingValue
import com.gestaobem.codeusage.nextHarness
import com.gestaobem.codeusage.parseFavorites
import com.gestaobem.codeusage.parseHarness
import com.gestaobem.codeusage.parseSnapshot
import java.util.concurrent.atomic.AtomicBoolean

class QuotaWidgetProvider : AppWidgetProvider() {
  companion object {
    const val ACTION_CYCLE = "com.gestaobem.codeusage.kotlin.action.WIDGET_CYCLE"
    const val ACTION_REFRESH = "com.gestaobem.codeusage.kotlin.action.WIDGET_REFRESH"

    private const val PREFS = "code_usage"
    private const val KEY_HARNESS = "harness"
    private const val KEY_FAVORITES = "favorites"
    private const val KEY_SNAPSHOT = "snapshot_json"
    private const val KEY_ERROR = "snapshot_error"
    private const val REQUEST_CYCLE = 10
    private const val REQUEST_REFRESH = 11
    private const val REQUEST_OPEN = 12
    private const val BRIDGE_RETRY_MS = 2_000L

    private val refreshing = AtomicBoolean(false)
    private val startGate = BridgeStartGate()

    fun publishSnapshot(
      context: Context,
      body: String,
    ) {
      context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_SNAPSHOT, body)
        .remove(KEY_ERROR)
        .apply()
      updateAll(context)
    }

    fun updateAll(context: Context) {
      val manager = AppWidgetManager.getInstance(context)
      val ids = manager.getAppWidgetIds(ComponentName(context, QuotaWidgetProvider::class.java))
      if (ids.isEmpty()) return
      val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      val harness = parseHarness(prefs.getString(KEY_HARNESS, null))
      val snapshot =
        prefs.getString(KEY_SNAPSHOT, null)?.let {
          runCatching { parseSnapshot(it) }.getOrNull()
        }
      val error = prefs.getString(KEY_ERROR, null)
      val value = floatingValue(snapshot, harness, error)
      val warn = error != null && snapshot == null
      val views = buildViews(context, harness, value, warn)
      for (id in ids) manager.updateAppWidget(id, views)
    }

    private fun publishError(
      context: Context,
      message: String,
    ) {
      context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_ERROR, message)
        .apply()
      updateAll(context)
    }

    private fun buildViews(
      context: Context,
      harness: Provider,
      value: String,
      warn: Boolean,
    ): RemoteViews {
      val views = RemoteViews(context.packageName, R.layout.quota_widget)
      val density = context.resources.displayMetrics.density
      val icons = WidgetIcons(context)
      views.setImageViewBitmap(R.id.widget_icon, icons.provider(harness, 20f, density))
      views.setTextViewText(R.id.widget_title, harness.displayName)
      views.setTextViewText(R.id.widget_value, value)
      views.setTextColor(R.id.widget_value, if (warn) WARN else ACCENT)
      views.setImageViewBitmap(R.id.widget_cycle, icons.cycle(20f, density))
      views.setImageViewBitmap(R.id.widget_refresh, icons.refresh(20f, density))
      views.setImageViewBitmap(R.id.widget_open, icons.open(20f, density))
      views.setOnClickPendingIntent(R.id.widget_root, broadcast(context, ACTION_CYCLE, REQUEST_CYCLE))
      views.setOnClickPendingIntent(R.id.widget_cycle, broadcast(context, ACTION_CYCLE, REQUEST_CYCLE))
      views.setOnClickPendingIntent(R.id.widget_refresh, broadcast(context, ACTION_REFRESH, REQUEST_REFRESH))
      val openIntent =
        Intent(context, MainActivity::class.java).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
      views.setOnClickPendingIntent(
        R.id.widget_open,
        PendingIntent.getActivity(context, REQUEST_OPEN, openIntent, pendingFlags()),
      )
      return views
    }

    private fun broadcast(
      context: Context,
      action: String,
      requestCode: Int,
    ): PendingIntent =
      PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, QuotaWidgetProvider::class.java).setAction(action),
        pendingFlags(),
      )

    private fun pendingFlags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun messageOf(err: Throwable): String =
      (err as? BridgeError)?.message ?: err.message ?: err.javaClass.simpleName
  }

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    updateAll(context)
  }

  override fun onReceive(
    context: Context,
    intent: Intent,
  ) {
    super.onReceive(context, intent)
    when (intent.action) {
      ACTION_CYCLE -> {
        cycleHarness(context)
        updateAll(context)
      }
      ACTION_REFRESH, AppWidgetManager.ACTION_APPWIDGET_UPDATE -> launchRefresh(context, goAsync())
    }
  }

  private fun cycleHarness(context: Context) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val current = parseHarness(prefs.getString(KEY_HARNESS, null))
    val favorites = parseFavorites(prefs.getString(KEY_FAVORITES, null))
    prefs.edit().putString(KEY_HARNESS, nextHarness(current, favorites).key).apply()
  }

  private fun launchRefresh(
    context: Context,
    pending: BroadcastReceiver.PendingResult,
  ) {
    Thread {
      try {
        if (refreshing.compareAndSet(false, true)) {
          try {
            refreshNow(context)
          } finally {
            refreshing.set(false)
          }
        }
      } finally {
        pending.finish()
      }
    }.start()
  }

  private fun refreshNow(context: Context) {
    val client =
      SnapshotClient(BRIDGE_LOOPBACK_URL, HttpBridgeTransport(connectTimeoutMs = 1_500, readTimeoutMs = 3_000))
    val first = runCatching { client.fetchSnapshotBody() }
    val body = first.getOrNull()
    if (body != null) {
      publishSnapshot(context, body)
      return
    }
    val launcher = BridgeLauncher(context)
    if (!launcher.canLaunch()) {
      publishError(context, messageOf(first.exceptionOrNull() ?: IllegalStateException("bridge indisponível")))
      return
    }
    if (startGate.allow(SystemClock.elapsedRealtime())) launcher.launch()
    Thread.sleep(BRIDGE_RETRY_MS)
    val second = runCatching { client.fetchSnapshotBody() }
    val retried = second.getOrNull()
    if (retried != null) {
      publishSnapshot(context, retried)
    } else {
      publishError(context, messageOf(second.exceptionOrNull() ?: IllegalStateException("bridge indisponível")))
    }
  }
}
