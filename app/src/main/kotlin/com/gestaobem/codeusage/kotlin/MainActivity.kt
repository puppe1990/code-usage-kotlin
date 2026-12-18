package com.gestaobem.codeusage.kotlin

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import com.gestaobem.codeusage.BRIDGE_LOOPBACK_URL
import com.gestaobem.codeusage.BridgeError
import com.gestaobem.codeusage.BridgeStartGate
import com.gestaobem.codeusage.ERROR_RETRY_MS
import com.gestaobem.codeusage.HttpBridgeTransport
import com.gestaobem.codeusage.Provider
import com.gestaobem.codeusage.QuotaState
import com.gestaobem.codeusage.REFRESH_INTERVAL_MS
import com.gestaobem.codeusage.SnapshotClient
import com.gestaobem.codeusage.nextHarness
import com.gestaobem.codeusage.parseHarness
import java.util.concurrent.Executors

private const val REQUEST_RUN_COMMAND = 1
private const val PREFS = "code_usage"
private const val KEY_HARNESS = "harness"

class MainActivity : Activity() {
  private lateinit var view: QuotaView
  private val bridge = SnapshotClient(BRIDGE_LOOPBACK_URL, HttpBridgeTransport())
  private val bridgeLauncher = BridgeLauncher(this)
  private val startGate = BridgeStartGate()
  private val executor = Executors.newSingleThreadExecutor()
  private val mainHandler = Handler(Looper.getMainLooper())
  private var state = QuotaState()
  private var loopRunning = false
  private var inFlight = false

  private val refreshLoop =
    object : Runnable {
      override fun run() {
        refresh()
        if (loopRunning) mainHandler.postDelayed(this, REFRESH_INTERVAL_MS)
      }
    }
  private val retryRefresh = Runnable { refresh() }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.statusBarColor = BG
    window.navigationBarColor = BG
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    val saved = parseHarness(getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_HARNESS, null))
    state = QuotaState(harness = saved, nowMs = System.currentTimeMillis())
    view =
      QuotaView(this).apply {
        state = this@MainActivity.state
        onRefresh = ::refresh
        onCycleHarness = { selectHarness(nextHarness(state.harness)) }
        onSelectHarness = ::selectHarness
      }
    setContentView(view)
    requestBridgePermissionIfNeeded()
  }

  override fun onRequestPermissionsResult(
    requestCode: Int,
    permissions: Array<out String>,
    grantResults: IntArray,
  ) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    if (requestCode != REQUEST_RUN_COMMAND) return
    if (grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) return
    tryStartBridge()
  }

  override fun onResume() {
    super.onResume()
    loopRunning = true
    mainHandler.removeCallbacks(refreshLoop)
    mainHandler.post(refreshLoop)
  }

  override fun onPause() {
    loopRunning = false
    mainHandler.removeCallbacks(refreshLoop)
    mainHandler.removeCallbacks(retryRefresh)
    super.onPause()
  }

  override fun onDestroy() {
    mainHandler.removeCallbacksAndMessages(null)
    executor.shutdownNow()
    super.onDestroy()
  }

  private fun refresh() {
    if (inFlight) return
    inFlight = true
    mainHandler.removeCallbacks(retryRefresh)
    mutate { it.refreshStarted(System.currentTimeMillis()) }
    executor.execute {
      try {
        val snapshot = bridge.fetchSnapshot()
        mainHandler.post {
          inFlight = false
          mutate { it.loaded(snapshot, System.currentTimeMillis()) }
        }
      } catch (err: Exception) {
        mainHandler.post {
          inFlight = false
          mutate { it.failed(errorText(err), System.currentTimeMillis()) }
          tryStartBridge()
          if (loopRunning) mainHandler.postDelayed(retryRefresh, ERROR_RETRY_MS)
        }
      }
    }
  }

  private fun selectHarness(provider: Provider) {
    if (state.harness == provider) return
    state = state.withHarness(provider)
    view.state = state
    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_HARNESS, provider.key).apply()
  }

  private fun mutate(transform: (QuotaState) -> QuotaState) {
    state = transform(state)
    view.state = state
  }

  private fun tryStartBridge() {
    if (!bridgeLauncher.canLaunch()) return
    if (!startGate.allow(SystemClock.elapsedRealtime())) return
    bridgeLauncher.launch()
  }

  private fun requestBridgePermissionIfNeeded() {
    if (checkSelfPermission(TERMUX_RUN_COMMAND_PERMISSION) == PackageManager.PERMISSION_GRANTED) return
    if (!bridgeLauncher.termuxInstalled()) return
    requestPermissions(arrayOf(TERMUX_RUN_COMMAND_PERMISSION), REQUEST_RUN_COMMAND)
  }

  private fun errorText(err: Exception): String =
    (err as? BridgeError)?.message ?: err.message ?: err.javaClass.simpleName
}
