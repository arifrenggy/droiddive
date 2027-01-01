package com.wangzan101.mika

import android.app.Application
import com.wangzan101.mika.cap.phone.PhoneServices
import com.wangzan101.mika.device.AndroidDeviceAccess
import com.wangzan101.mika.diag.CrashGuard
import com.wangzan101.mika.diag.MikaLog
import com.wangzan101.mika.diag.StartupReport
import com.wangzan101.mika.diag.StartupTimer
import com.wangzan101.mika.i18n.AppLanguage
import com.wangzan101.mika.i18n.ClockFormat
import com.wangzan101.mika.i18n.ResourceTexts
import com.wangzan101.mika.i18n.UiText
import com.wangzan101.mika.mcp.McpRuntime
import com.wangzan101.mika.settings.AppAccessStore
import com.wangzan101.mika.settings.ApprovalControl
import com.wangzan101.mika.settings.ApprovalStore
import com.wangzan101.mika.settings.DirectControlSettings
import com.wangzan101.mika.settings.FeatureFlags
import com.wangzan101.mika.settings.KeystoreKeyCipher
import com.wangzan101.mika.settings.McpSettings
import com.wangzan101.mika.settings.McpUsbSettings
import com.wangzan101.mika.settings.NetProxyStore
import com.wangzan101.mika.settings.RelayOAuthStore
import com.wangzan101.mika.settings.RelaySettings
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * DroidDive is Skydive-only: an external agent drives this phone through MCP
 * Direct Control. There is no internal agent, model, provider, or chat.
 * Old chat/model data left by an install-over upgrade is ignored (Direct Chat
 * data is deleted once); nothing here reads it, so upgrades do not crash.
 */
class MikaApp : Application(), PhoneServices.Owner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val appScope: CoroutineScope get() = scope

    override val phone: PhoneServices by lazy { PhoneServices(this) }

    /** Local wake/unlock authorization shared by computer access. */
    val deviceAccess by lazy { AndroidDeviceAccess(this) { phone.hub.shell.value } }

    /** Direct Control switch: one process-wide instance shared by UI and MCP runtime. */
    val directSettings: DirectControlSettings by lazy {
        DirectControlSettings(File(filesDir, "settings"))
    }

    /** Computer access (MCP): LAN, USB, relay gateway, and Tailscale. */
    val mcp: McpRuntime by lazy {
        val settingsDir = File(filesDir, "settings")
        McpRuntime(
            this,
            McpSettings(settingsDir, KeystoreKeyCipher("mika-mcp-token")),
            McpUsbSettings(
                settingsDir,
                bootId = {
                    android.provider.Settings.Global.getString(
                        contentResolver, android.provider.Settings.Global.BOOT_COUNT,
                    ) ?: "null"
                },
                infoFile = {
                    getExternalFilesDir(null)?.let {
                        File(it, com.wangzan101.mika.core.mcp.McpUsb.INFO_FILE)
                    }
                },
            ),
            deviceAccess,
            RelaySettings(settingsDir, KeystoreKeyCipher("mika-remote-relay")),
            RelayOAuthStore(settingsDir, KeystoreKeyCipher("mika-remote-oauth")),
        )
    }

    val approvals: ApprovalStore by lazy { ApprovalStore(File(filesDir, "approvals.json")) }
    val approvalControl: ApprovalControl by lazy { ApprovalControl(approvals) }

    /** Blocked apps / share-allowed apps, shared by settings and Direct sessions. */
    val appAccess: AppAccessStore by lazy {
        AppAccessStore(File(filesDir, "app-access.json"))
    }

    val updateMirrors: com.wangzan101.mika.about.UpdateMirrorStore by lazy {
        com.wangzan101.mika.about.UpdateMirrorStore(
            File(filesDir, com.wangzan101.mika.about.UpdateMirrorStore.FILE),
        )
    }

    val updates: com.wangzan101.mika.about.UpdateChecker by lazy {
        com.wangzan101.mika.about.UpdateChecker(
            File(filesDir, "update-v1.json"), BuildConfig.VERSION_NAME,
            mirrorSettings = updateMirrors::snapshot,
            deviceAbis = com.wangzan101.mika.device.DeviceProfiles.identity.abis,
        )
    }

    internal val apkUpdater by lazy {
        com.wangzan101.mika.about.ApkUpdater(this, mirrorSettings = updateMirrors::snapshot)
    }
    internal val automaticUpdates by lazy {
        com.wangzan101.mika.about.AutomaticUpdates(this, apkUpdater)
    }

    override fun onCreate() {
        super.onCreate()
        val t = StartupTimer()
        t.step("log init") { MikaLog.init(filesDir) }
        // Skydive-only: Direct Chat was removed; delete its old data once.
        runCatching { File(filesDir, "direct-chat").deleteRecursively() }
        t.step("crash guard") { CrashGuard.install(this) }
        scope.launch(Dispatchers.IO) {
            while (true) {
                delay(LOG_FLUSH_MS)
                MikaLog.flush()
            }
        }
        t.step("app language") { AppLanguage.applyDefaultLocale(this) }
        UiText.source = ResourceTexts { AppLanguage.resources(this) }
        ClockFormat.uses24Hour = { android.text.format.DateFormat.is24HourFormat(this) }
        t.step("feature flags") { FeatureFlags.get(this) }
        t.step("net proxy") {
            NetProxyStore.get(this)
            com.wangzan101.mika.core.net.NetProxy.shared.installSocksAuth()
        }
        scope.launch(Dispatchers.IO) { com.wangzan101.mika.device.DeviceProfiles.current }
        scope.launch(Dispatchers.IO) { runCatching { updateMirrors.ensureLoaded() } }
        scope.launch(Dispatchers.IO) { runCatching { apkUpdater.dropInstalled() } }
        t.step("shell manager") { phone.shellManager.start() }
        t.step("phone recovery") { phone.recovery.start() }
        // Tell the helper whether to bring this app back if it is killed:
        // only while Direct Control is on and accessibility consent stands.
        t.step("restore wish") {
            com.wangzan101.mika.cap.phone.setup.RestoreWishSync(
                phone.hub,
                directSettings.enabled,
                flowOf(false),
                phone.recoverySettings.consent,
                phone.recovery.accessibility,
            ).start()
        }
        scope.launch(Dispatchers.IO) {
            runCatching { mcp.writeUsbScript() }
                .onFailure { MikaLog.w("MikaMcp", "cannot write USB script", it) }
        }
        val sinceProcessStart =
            android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
        StartupReport.last = t.finish(sinceProcessStart)
            .also { android.util.Log.i("MikaStartup", it.summary()) }
    }

    private companion object {
        const val LOG_FLUSH_MS = 5 * 60_000L
    }
}
