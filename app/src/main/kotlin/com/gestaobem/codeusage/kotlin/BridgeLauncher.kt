package com.gestaobem.codeusage.kotlin

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import com.gestaobem.codeusage.bridgeLaunch

const val TERMUX_RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"

private const val TERMUX_PACKAGE = "com.termux"
private const val RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"

class BridgeLauncher(
  private val activity: Activity,
) {
  fun termuxInstalled(): Boolean = runCatching { activity.packageManager.getPackageInfo(TERMUX_PACKAGE, 0) }.isSuccess

  fun canLaunch(): Boolean =
    termuxInstalled() &&
      activity.checkSelfPermission(TERMUX_RUN_COMMAND_PERMISSION) == PackageManager.PERMISSION_GRANTED

  fun launch(): Boolean {
    if (!canLaunch()) return false
    val launch = bridgeLaunch()
    val intent =
      Intent(ACTION_RUN_COMMAND).apply {
        setClassName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
        putExtra("com.termux.RUN_COMMAND_PATH", launch.path)
        putExtra("com.termux.RUN_COMMAND_ARGUMENTS", launch.arguments.toTypedArray())
        putExtra("com.termux.RUN_COMMAND_WORKDIR", launch.workdir)
        putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
      }
    return runCatching { activity.startService(intent) }.isSuccess
  }
}
