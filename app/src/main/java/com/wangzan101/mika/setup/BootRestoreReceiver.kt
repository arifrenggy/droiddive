package com.wangzan101.mika.setup

import android.content.Context
import android.content.Intent
import com.wangzan101.mika.MikaApp
import com.wangzan101.mika.cap.phone.setup.BootRestoreHandler
import com.wangzan101.mika.diag.CrashGuard

/**
 * Boot / package-replaced entry: restore the phone helper (superclass) and
 * restart computer access (MCP) listening if it was on. No scheduled tasks,
 * channels, or AI calls exist in the Skydive-only app.
 */
class BootRestoreReceiver : BootRestoreHandler() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (isRestart(intent.action) && !CrashGuard.crashLoop) {
            (context.applicationContext as MikaApp).mcp.ensureRunning()
        }
    }
}
