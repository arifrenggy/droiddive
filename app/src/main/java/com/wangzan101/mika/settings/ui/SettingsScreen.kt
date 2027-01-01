package com.wangzan101.mika.settings.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.wangzan101.mika.MikaApp
import com.wangzan101.mika.R
import com.wangzan101.mika.cap.phone.PhoneServices
import com.wangzan101.mika.device.ui.DeviceAccessSection
import com.wangzan101.mika.i18n.AppLanguage
import com.wangzan101.mika.mcp.ui.McpScreen
import com.wangzan101.mika.selfcheck.ui.SelfCheckScreen
import com.wangzan101.mika.settings.FeatureFlags
import com.wangzan101.mika.settings.NetProxyStore
import com.wangzan101.mika.settings.Problem
import com.wangzan101.mika.settings.SystemStatus
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.GroupLabel
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.PageScaffold
import com.wangzan101.mika.ui.components.RowChevron
import com.wangzan101.mika.ui.components.RowValue
import com.wangzan101.mika.ui.theme.MikaIcons

/**
 * Skydive-only settings: Connect AI, phone control, permissions, origin access,
 * language/appearance, network proxy (updates/relay), and About. No model,
 * provider, chat, sandbox, plugin, channel, or mini-app pages.
 */
@Composable
fun SettingsScreen(
    status: SystemStatus,
    androidRelease: String,
    onFix: (Fix) -> Unit,
    onBack: () -> Unit,
    updateVersion: String? = null,
    onOpenAbout: () -> Unit = {},
    openPage: SettingsPage? = null,
) {
    val context = LocalContext.current
    val app = context.applicationContext as MikaApp
    val phone = remember { PhoneServices.of(context) }
    val flags = remember { FeatureFlags.get(context) }
    var pageName by rememberSaveable(openPage) { mutableStateOf((openPage ?: SettingsPage.Home).name) }
    val page = SettingsPage.entries.firstOrNull { it.name == pageName } ?: SettingsPage.Home
    fun go(p: SettingsPage) { pageName = p.name }
    fun back() {
        val target = page.backTo(openPage)
        if (target == null || page == SettingsPage.Home) onBack() else go(target)
    }
    BackHandler(enabled = page != SettingsPage.Home || openPage != null) { back() }

    when (page) {
        SettingsPage.ComputerAccess -> McpScreen(app.mcp, onBack = ::back)
        SettingsPage.PhoneOps -> {
            val rootState by phone.shellManager.root.state.collectAsState()
            val appAccess by app.appAccess.state.collectAsState()
            var splash by remember { mutableStateOf(flags.splashSkip()) }
            var pace by remember { mutableStateOf(flags.operatingPace()) }
            LaunchedEffect(Unit) { phone.shellManager.root.refresh(); phone.shellManager.usbScript.refresh() }
            PhoneOpsScreen(
                status = status,
                androidRelease = androidRelease,
                onProblem = { problem: Problem ->
                    when (problem) {
                        is Problem.PhoneHelper -> onFix(Fix.OpenPhoneSetup)
                        is Problem.Accessibility -> onFix(Fix.OpenAccessibility)
                        Problem.NotificationsOff -> onFix(Fix.AllowNotifications)
                        else -> Unit
                    }
                },
                onBack = ::back,
                onRefreshShizuku = { phone.shellManager.shizuku.refresh() },
                onRepair = { onFix(Fix.RepairPhoneHelper) },
                rootPresent = rootState.suPresent,
                usbCommand = remember { phone.shellManager.usbScript.command() },
                onCopyUsbCommand = {
                    val cmd = phone.shellManager.usbScript.command()
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("usb", cmd))
                    Toast.makeText(context, R.string.mcp_copied, Toast.LENGTH_SHORT).show()
                },
                onGrantShizuku = { phone.shellManager.shizuku.openGrantPermissionOrApp(context) },
                onOpenShizukuGuide = { phone.shellManager.shizuku.openShizukuApp(context) },
                onOpenRoot = { go(SettingsPage.Root) },
                splashSkip = splash,
                onSplashSkip = { on -> splash = on; flags.setSplashSkip(on) },
                folders = null,
                onOpenSelfCheck = { go(SettingsPage.SelfCheck) },
                blockedApps = appAccess.blocked.size,
                onOpenAppAccess = { go(SettingsPage.AppAccess) },
                autonomous = null,
                operatingPace = pace,
                onOpenPace = { go(SettingsPage.AppPace) },
                pocketAvailable = false,
                screenOff = { DeviceAccessSection(app.deviceAccess.settings) },
            )
            // Keep pace state fresh when returning from AppPace.
            LaunchedEffect(page) { pace = flags.operatingPace() }
        }
        SettingsPage.AppAccess -> AppAccessScreen(onBack = ::back)
        SettingsPage.AppPace -> AppPaceScreen(
            global = flags.operatingPace(),
            onGlobal = flags::setOperatingPace,
            flags = flags,
            onBack = ::back,
        )
        SettingsPage.SelfCheck -> SelfCheckScreen(status, onBack = ::back)
        SettingsPage.Root -> RootScreen(helperRow = true, onBack = ::back)
        SettingsPage.OriginAccess -> OriginAccessScreen(onBack = ::back)
        SettingsPage.Permissions -> PermissionsScreen(status, onBack = ::back, onFix = onFix)
        SettingsPage.Language -> LanguageScreen(
            language = AppLanguage.current(context),
            onLanguage = { AppLanguage.set(context, it) },
            onBack = ::back,
        )
        SettingsPage.Home -> {
            var proxyOpen by remember { mutableStateOf(false) }
            val proxyStore = remember { NetProxyStore.get(context) }
            var proxy by remember { mutableStateOf(proxyStore.get()) }
            PageScaffold(stringResource(R.string.settings_title), onBack) {
                GroupLabel(stringResource(R.string.console_connect_title))
                GroupCard {
                    ListRow(MikaIcons.Link, stringResource(R.string.console_connect_title), first = true, onClick = { go(SettingsPage.ComputerAccess) }) { RowChevron() }
                    ListRow(MikaIcons.Shield, stringResource(R.string.origin_access_title), onClick = { go(SettingsPage.OriginAccess) }) { RowChevron() }
                }
                GroupLabel(stringResource(R.string.settings_phone_ops))
                GroupCard {
                    ListRow(MikaIcons.Phone, stringResource(R.string.settings_phone_ops), first = true, onClick = { go(SettingsPage.PhoneOps) }) { RowChevron() }
                    ListRow(MikaIcons.Eye, stringResource(R.string.settings_permissions), onClick = { go(SettingsPage.Permissions) }) { RowChevron() }
                }
                GroupLabel(stringResource(R.string.settings_title))
                GroupCard {
                    ListRow(MikaIcons.Globe, stringResource(R.string.settings_language_appearance), first = true, onClick = { go(SettingsPage.Language) }) { RowChevron() }
                    ListRow(MikaIcons.Link, NetProxyCopy.TITLE, NetProxyCopy.value(proxy), onClick = { proxyOpen = true }) { RowChevron() }
                    ListRow(
                        MikaIcons.Info, stringResource(R.string.console_about_title),
                        updateVersion?.let { stringResource(R.string.console_update_ready, it) },
                        onClick = onOpenAbout,
                    ) { RowChevron() }
                }
            }
            if (proxyOpen) {
                NetProxyDialog(
                    initial = proxy,
                    onDismiss = { proxyOpen = false },
                    onSave = { value ->
                        proxyStore.set(value.trim())
                        proxy = proxyStore.get()
                        proxyOpen = false
                    },
                )
            }
        }
    }
}
