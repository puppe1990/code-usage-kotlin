package com.gestaobem.codeusage.kotlin

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import com.gestaobem.codeusage.BRIDGE_LOOPBACK_URL
import com.gestaobem.codeusage.BridgeError
import com.gestaobem.codeusage.BridgeStartGate
import com.gestaobem.codeusage.ERROR_RETRY_MS
import com.gestaobem.codeusage.HttpBridgeTransport
import com.gestaobem.codeusage.Provider
import com.gestaobem.codeusage.REFRESH_INTERVAL_MS
import com.gestaobem.codeusage.SnapshotClient
import com.gestaobem.codeusage.UsageSnapshot
import com.gestaobem.codeusage.floatingValue
import com.gestaobem.codeusage.nextHarness
import com.gestaobem.codeusage.parseFavorites
import com.gestaobem.codeusage.parseHarness
import com.gestaobem.codeusage.parseSnapshot
import java.util.concurrent.Executors

class FloatingQuotaService :
  Service(),
  SharedPreferences.OnSharedPreferenceChangeListener {
  companion object {
    const val ACTION_STOP = "com.gestaobem.codeusage.kotlin.action.STOP_FLOATING"

    private const val CHANNEL_ID = "floating_quota"
    private const val NOTIFICATION_ID = 4242
    private const val PREFS = "code_usage"
    private const val KEY_HARNESS = "harness"
    private const val KEY_FAVORITES = "favorites"
    private const val KEY_FLOAT_X = "float_x"
    private const val KEY_FLOAT_Y = "float_y"

    @Volatile
    var isRunning: Boolean = false
      private set
  }

  private val bridge = SnapshotClient(BRIDGE_LOOPBACK_URL, HttpBridgeTransport())
  private val bridgeLauncher by lazy { BridgeLauncher(this) }
  private val startGate = BridgeStartGate()
  private val executor = Executors.newSingleThreadExecutor()
  private val mainHandler = Handler(Looper.getMainLooper())
  private lateinit var windowManager: WindowManager
  private lateinit var view: FloatingQuotaView
  private lateinit var params: WindowManager.LayoutParams
  private lateinit var prefs: SharedPreferences
  private var harness = Provider.COMMAND_CODE
  private var snapshot: UsageSnapshot? = null
  private var error: String? = null
  private var loopRunning = false
  private var inFlight = false
  private var overlayReady = false
  private var dragStartX = 0
  private var dragStartY = 0

  private val refreshLoop =
    object : Runnable {
      override fun run() {
        refresh()
        if (loopRunning) mainHandler.postDelayed(this, REFRESH_INTERVAL_MS)
      }
    }
  private val retryRefresh = Runnable { refresh() }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    isRunning = true
    prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
    harness = parseHarness(prefs.getString(KEY_HARNESS, null))
    createChannel()
    startForeground(NOTIFICATION_ID, buildNotification())
    if (Settings.canDrawOverlays(this)) addOverlay() else stopSelf()
  }

  override fun onStartCommand(
    intent: Intent?,
    flags: Int,
    startId: Int,
  ): Int {
    if (intent?.action == ACTION_STOP) {
      stopFromWidget()
      return START_NOT_STICKY
    }
    if (!overlayReady) {
      stopSelf()
      return START_NOT_STICKY
    }
    loopRunning = true
    mainHandler.removeCallbacks(refreshLoop)
    mainHandler.post(refreshLoop)
    return START_STICKY
  }

  override fun onDestroy() {
    loopRunning = false
    mainHandler.removeCallbacksAndMessages(null)
    executor.shutdownNow()
    if (::prefs.isInitialized) prefs.unregisterOnSharedPreferenceChangeListener(this)
    if (overlayReady) runCatching { windowManager.removeView(view) }
    overlayReady = false
    isRunning = false
    super.onDestroy()
  }

  override fun onSharedPreferenceChanged(
    sharedPreferences: SharedPreferences?,
    key: String?,
  ) {
    if (key != KEY_HARNESS) return
    val next = parseHarness(sharedPreferences?.getString(KEY_HARNESS, null))
    if (next == harness) return
    harness = next
    updateView()
  }

  private fun addOverlay() {
    windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    view =
      FloatingQuotaView(this).apply {
        harness = this@FloatingQuotaService.harness
        valueText = floatingValue(null, this@FloatingQuotaService.harness, null)
        onCycle = {
          val favorites = parseFavorites(prefs.getString(KEY_FAVORITES, null))
          selectHarness(nextHarness(harness, favorites))
        }
        onOpen = { openApp() }
        onClose = { stopFromWidget() }
        onDragStart = {
          dragStartX = params.x
          dragStartY = params.y
        }
        onDrag = { dx, dy ->
          params.x = dragStartX + dx.toInt()
          params.y = dragStartY + dy.toInt()
          windowManager.updateViewLayout(view, params)
        }
        onDragEnd = {
          prefs
            .edit()
            .putInt(KEY_FLOAT_X, params.x)
            .putInt(KEY_FLOAT_Y, params.y)
            .apply()
        }
      }
    params =
      WindowManager
        .LayoutParams(
          WindowManager.LayoutParams.WRAP_CONTENT,
          WindowManager.LayoutParams.WRAP_CONTENT,
          overlayWindowType(),
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
          PixelFormat.TRANSLUCENT,
        ).apply {
          gravity = Gravity.TOP or Gravity.START
          val density = resources.displayMetrics.density
          x = prefs.getInt(KEY_FLOAT_X, (16 * density).toInt())
          y = prefs.getInt(KEY_FLOAT_Y, (150 * density).toInt())
        }
    runCatching { windowManager.addView(view, params) }
      .onSuccess {
        overlayReady = true
        prefs.registerOnSharedPreferenceChangeListener(this)
      }.onFailure { stopSelf() }
  }

  private fun selectHarness(provider: Provider) {
    harness = provider
    prefs.edit().putString(KEY_HARNESS, provider.key).apply()
    updateView()
  }

  private fun updateView() {
    if (!overlayReady) return
    view.harness = harness
    view.valueText = floatingValue(snapshot, harness, error)
    view.errorState = snapshot == null && error != null
  }

  private fun refresh() {
    if (inFlight) return
    inFlight = true
    mainHandler.removeCallbacks(retryRefresh)
    executor.execute {
      try {
        val body = bridge.fetchSnapshotBody()
        val next = parseSnapshot(body)
        QuotaWidgetProvider.publishSnapshot(applicationContext, body)
        mainHandler.post {
          inFlight = false
          snapshot = next
          error = null
          updateView()
        }
      } catch (err: Exception) {
        mainHandler.post {
          inFlight = false
          error = (err as? BridgeError)?.message ?: err.message ?: err.javaClass.simpleName
          updateView()
          tryStartBridge()
          if (loopRunning) mainHandler.postDelayed(retryRefresh, ERROR_RETRY_MS)
        }
      }
    }
  }

  private fun tryStartBridge() {
    if (!bridgeLauncher.canLaunch()) return
    if (!startGate.allow(SystemClock.elapsedRealtime())) return
    bridgeLauncher.launch()
  }

  private fun stopFromWidget() {
    prefs.edit().putBoolean(MainActivity.KEY_FLOATING, false).apply()
    stopSelf()
  }

  private fun openApp() {
    val intent =
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      }
    runCatching { startActivity(intent) }
  }

  private fun overlayWindowType(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION")
      WindowManager.LayoutParams.TYPE_PHONE
    }

  private fun createChannel() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val channel =
      NotificationChannel(CHANNEL_ID, "Cotas flutuantes", NotificationManager.IMPORTANCE_LOW).apply {
        description = "Mostra as cotas de IA sobre outros apps"
      }
    (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
  }

  private fun buildNotification(): Notification {
    val openIntent =
      Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    val openPending = PendingIntent.getActivity(this, 0, openIntent, flags)
    val stopIntent =
      Intent(this, FloatingQuotaService::class.java).apply { action = ACTION_STOP }
    val stopPending = PendingIntent.getService(this, 1, stopIntent, flags)
    val stopAction =
      Notification.Action
        .Builder(
          Icon.createWithResource(this, R.drawable.ic_notification),
          "Fechar",
          stopPending,
        ).build()
    val builder: Notification.Builder =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Notification.Builder(this, CHANNEL_ID)
      } else {
        Notification.Builder(this)
      }
    return builder
      .setSmallIcon(R.drawable.ic_notification)
      .setContentTitle("Code Usage flutuante")
      .setContentText("Toque no widget para trocar o harness · segure para abrir o app")
      .setContentIntent(openPending)
      .addAction(stopAction)
      .setOngoing(true)
      .build()
  }
}
