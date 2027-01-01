package com.wangzan101.mika.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.wangzan101.mika.BuildConfig
import com.wangzan101.mika.MikaApp
import com.wangzan101.mika.R
import com.wangzan101.mika.about.AboutCopy
import com.wangzan101.mika.about.Diagnostics
import com.wangzan101.mika.about.DiagnosticsCollector
import com.wangzan101.mika.about.MikaLinks
import com.wangzan101.mika.about.QrImage
import com.wangzan101.mika.about.ui.AboutScreen
import com.wangzan101.mika.about.ui.LicensesScreen
import com.wangzan101.mika.about.ui.UpdateMirrorsScreen
import com.wangzan101.mika.cap.phone.PhoneServices
import com.wangzan101.mika.cap.phone.a11y.isSelfInput
import com.wangzan101.mika.cap.phone.setup.DeveloperSettings
import com.wangzan101.mika.cap.phone.setup.PairingNotifier
import com.wangzan101.mika.diag.MikaLog
import com.wangzan101.mika.i18n.AppLanguage
import com.wangzan101.mika.settings.ProviderStore
import com.wangzan101.mika.settings.SystemStatusMonitor
import com.wangzan101.mika.settings.ui.Fix
import com.wangzan101.mika.settings.ui.PhoneSetupScreen
import com.wangzan101.mika.settings.ui.SettingsPage
import com.wangzan101.mika.settings.ui.SettingsScreen
import com.wangzan101.mika.setup.ui.WelcomeScreen
import com.wangzan101.mika.task.TaskService
import com.wangzan101.mika.ui.components.KeyboardDismissArea
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.animationsOff
import com.wangzan101.mika.ui.theme.appearanceDark
import com.wangzan101.mika.ui.theme.systemBarsFor
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * DroidDive is Skydive-only: a console for phone control and Connect AI.
 * No chat, no internal agent or model.
 */
class MainActivity : ComponentActivity() {
    private lateinit var monitor: SystemStatusMonitor
        private set
    private var updateWatch: Job? = null

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotificationSettings()
        monitor.refresh()
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        monitor = SystemStatusMonitor(this, PhoneServices.of(this).shellControl)
        val store = ProviderStore.get(this)
        setContent {
            val dark = appearanceDark()
            LaunchedEffect(dark) { systemBarsFor(dark) }
            MikaTheme(dark = dark, reduceMotion = animationsOff(this)) {
                KeyboardDismissArea(Modifier.fillMaxSize()) {
                    MikaRoot(store, monitor, ::perform)
                }
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = ev.isSelfInput() || super.dispatchTouchEvent(ev)

    override fun onStart() {
        super.onStart()
        monitor.start()
        val app = application as MikaApp
        val check = app.updates.autoCheckInBackground()
        updateWatch = lifecycleScope.launch {
            check.join()
            app.automaticUpdates.watch(app.updates.state)
        }
        app.mcp.ensureRunning()
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        monitor.refresh()
    }

    override fun onStop() {
        updateWatch?.cancel()
        monitor.stop()
        foreground = false
        super.onStop()
    }

    private val phone get() = PhoneServices.of(this)

    private fun perform(fix: Fix) {
        when (fix) {
            Fix.OpenAccessibility -> open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Fix.OpenAppInfo -> open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            Fix.AllowNotifications -> {
                val needsGrant = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (needsGrant) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings()
            }
            Fix.OpenAttentionChannel -> openChannelSettings(TaskService.CHANNEL_ATTENTION)
            Fix.OpenResultChannel -> openChannelSettings(TaskService.CHANNEL_RESULT)
            Fix.OpenPairingChannel -> openChannelSettings(PairingNotifier.ensureChannel(this).id)
            Fix.AddModel -> Unit
            Fix.OpenPhoneSetup, Fix.OpenPhoneHelper, Fix.RepairPhoneHelper -> Unit
            Fix.RetryPhoneHelper -> phone.pairing.scope.launch {
                phone.sharedShell.reconnect()
                phone.shellControl.retry()
            }
            Fix.OpenAboutPhone -> openFirst(DeveloperSettings.aboutPhone())
            Fix.OpenDeveloperOptions -> openFirst(DeveloperSettings.developerOptionsPage())
            Fix.OpenUsbDebugging -> openFirst(DeveloperSettings.usbDebuggingPage())
            Fix.OpenWirelessDebugging -> openFirst(DeveloperSettings.wirelessDebuggingPage())
            Fix.OpenWifi -> openFirst(DeveloperSettings.wifiPage())
        }
    }

    private fun appNotificationSettings() =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

    private fun openNotificationSettings() = open(appNotificationSettings())

    private fun openChannelSettings(channelId: String) {
        val channelPage = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName).putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        firstThatStarts(listOf(channelPage, appNotificationSettings())) { intent ->
            if (intent.resolveActivity(packageManager) == null) false
            else try { startActivity(intent); true } catch (e: ActivityNotFoundException) { false }
        }
    }

    private fun openFirst(intents: List<Intent>) {
        val hit = intents.firstOrNull { it.resolveActivity(packageManager) != null } ?: intents.last()
        open(hit)
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            MikaLog.w(TAG, "no activity for ${intent.action}", e)
        }
    }

    companion object {
        const val EXTRA_OPEN_CONVERSATION = "open_conversation"
        const val EXTRA_DRAFT_TEXT = "draft_text"
        const val EXTRA_OPEN_CALLS = "open_calls"
        const val EXTRA_CALL_HISTORY_ID = "call_history_id"
        const val EXTRA_OPEN_CALL_STANDBY = "open_call_standby"
        const val EXTRA_OPEN_TEACH = "open_teach"
        const val EXTRA_TEACH_GOAL = "teach_goal"
        const val EXTRA_OPEN_VOICE_CALL = "open_voice_call"
        private const val TAG = "MikaMain"

        @Volatile var foreground: Boolean = false
    }
}

/** Web links open in the system browser. */
internal fun openInBrowser(context: Context, url: String) = openInSystemBrowser(context, url)

internal fun openInSystemBrowser(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, AboutCopy.NO_BROWSER, Toast.LENGTH_SHORT).show()
    }
}

private const val GITHUB_APP_PACKAGE = "com.github.android"

internal fun openGitHub(context: Context, url: String) {
    if (context.packageManager.getLaunchIntentForPackage(GITHUB_APP_PACKAGE) != null) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(GITHUB_APP_PACKAGE)
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    openInBrowser(context, url)
}

internal fun <T> firstThatStarts(candidates: List<T>, start: (T) -> Boolean): Boolean = candidates.any(start)

@Composable
private fun MikaRoot(
    store: ProviderStore,
    monitor: SystemStatusMonitor,
    activityFix: (Fix) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as MikaApp
    val nav = rememberNavStack(Route.Console)
    var setupRepair by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    val status by monitor.status.collectAsState()
    val updateState by app.updates.state.collectAsState()
    val autoUpdate by app.automaticUpdates.enabled.collectAsState()
    val mirrorEnabled by app.updateMirrors.enabled.collectAsState()
    val mirrors by app.updateMirrors.mirrors.collectAsState()
    val directOn by app.directSettings.enabled.collectAsState()
    val onFix: (Fix) -> Unit = { fix ->
        when (fix) {
            Fix.OpenPhoneSetup, Fix.RepairPhoneHelper -> {
                setupRepair = fix == Fix.RepairPhoneHelper
                nav.push(Route.PhoneSetup)
            }
            Fix.OpenPhoneHelper -> {
                settingsOpen = SettingsPage.PhoneOps
                nav.push(Route.Settings)
            }
            else -> activityFix(fix)
        }
    }
    BackHandler(enabled = nav.canGoBack) { nav.back() }
    val back: () -> Unit = { nav.back() }
    val screenStates = rememberPageStates(keep = { it == Route.Console.name })
    NavSlide(nav.stack, depth = { it.size }, states = screenStates, pageKey = { it.last().name }) { stack ->
        val route = stack.last()
        RouteStyle(route.style) {
            when (route) {
                Route.Console -> ConsoleScreen(
                    status = status,
                    directOn = directOn,
                    onDirect = app.mcp::setDirectEnabled,
                    connectSummary = if (directOn) "MCP · direct_*/phone_*" else "MCP",
                    updateVersion = updateState.update?.version,
                    onConnectAi = {
                        settingsOpen = SettingsPage.ComputerAccess
                        nav.push(Route.Settings)
                    },
                    onPhoneSetup = { setupRepair = false; nav.push(Route.PhoneSetup) },
                    onSettings = { settingsOpen = null; nav.push(Route.Settings) },
                    onAbout = { nav.push(Route.About) },
                )
                Route.Welcome -> WelcomeScreen { nav.reset() }
                Route.PhoneSetup -> PhoneSetupScreen(status, setupRepair, onFix) { back() }
                Route.Settings -> SettingsScreen(
                    store, status, Build.VERSION.RELEASE, onFix, onBack = back,
                    onOpenModels = {},
                    updateVersion = updateState.update?.version,
                    onOpenAbout = { nav.push(Route.About) },
                    openPage = settingsOpen,
                )
                Route.About -> AboutScreen(
                    versionName = BuildConfig.VERSION_NAME, build = BuildConfig.GIT_HASH, beta = BuildConfig.BETA,
                    update = updateState,
                    issueUrl = remember {
                        val d = com.wangzan101.mika.device.DeviceProfiles.identity
                        MikaLinks.issueUrl(
                            MikaLinks.Device(d.manufacturer, d.model, d.androidRelease, d.sdk, BuildConfig.VERSION_NAME, BuildConfig.GIT_HASH),
                        )
                    },
                    onCheck = app.updates::checkInBackground,
                    autoUpdate = autoUpdate,
                    onAutoUpdate = app.automaticUpdates::setEnabled,
                    mirrorEnabled = mirrorEnabled,
                    mirrorCount = mirrors.size,
                    onOpenMirrors = { nav.push(Route.UpdateMirrors) },
                    onOpenUrl = { openInBrowser(context, it) },
                    onOpenRepo = { openGitHub(context, MikaLinks.REPO) },
                    onSaveQr = { QrImage.saveToPictures(context) },
                    onOpenLicense = { nav.push(Route.License) },
                    onBack = back,
                    diagnostics = { Diagnostics.render(DiagnosticsCollector.collect(context, status)) },
                )
                Route.UpdateMirrors -> UpdateMirrorsScreen(app.updateMirrors, onBack = back)
                Route.License -> LicensesScreen(onBack = back)
            }
        }
    }
}
