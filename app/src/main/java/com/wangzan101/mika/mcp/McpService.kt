package com.wangzan101.mika.mcp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.wangzan101.mika.MikaApp
import com.wangzan101.mika.R
import com.wangzan101.mika.diag.MikaLog
import com.wangzan101.mika.enterForeground
import com.wangzan101.mika.i18n.tr
import com.wangzan101.mika.ui.MainActivity

/**
 * Foreground service while computer access (MCP) is on: keeps the process and
 * listening port alive in the background. Skydive-only: it serves Direct
 * Control to an external agent; there is no internal task runner.
 * Manifest stopWithTask=false so swiping the UI away does not stop listening.
 * Exported for `adb shell am start-foreground-service` USB mode, guarded by
 * INTERACT_ACROSS_USERS_FULL in the manifest.
 */
class McpService : Service() {
    private val runtime get() = (application as MikaApp).mcp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        val applied = runCatching {
            McpModes.apply(intent?.action, runtime.settings, runtime.usb, runtime.relaySettings, runtime.tailscaleSettings)
        }.onFailure { MikaLog.w("MikaMcp", "could not update computer access settings", it) }.isSuccess
        val foreground = enterForeground(
            NOTIFICATION_ID,
            onFailure = { MikaLog.w("MikaMcp", "computer access service could not enter the foreground", it) },
        ) { notification() }
        val ready = foreground && applied && runCatching { runtime.sync() }
            .onFailure { MikaLog.w("MikaMcp", "could not start computer access", it) }.getOrDefault(false)
        if (!ready) {
            runtime.stopServer()
            runtime.usb.unpublish()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runtime.stopServer()
        super.onDestroy()
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_COMPUTER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(tr(R.string.mcp_notif_title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        const val CHANNEL_COMPUTER = "computer_access"
        private const val NOTIFICATION_ID = 30_001

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_COMPUTER) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_COMPUTER,
                        tr(R.string.mcp_notif_title),
                        NotificationManager.IMPORTANCE_LOW,
                    ),
                )
            }
        }
    }
}
