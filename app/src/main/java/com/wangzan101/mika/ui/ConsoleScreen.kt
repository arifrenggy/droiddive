package com.wangzan101.mika.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wangzan101.mika.BuildConfig
import com.wangzan101.mika.R
import com.wangzan101.mika.core.device.shell.BuiltinShellStatus
import com.wangzan101.mika.settings.AccessibilityState
import com.wangzan101.mika.settings.SystemStatus
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.GroupLabel
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.MikaLogo
import com.wangzan101.mika.ui.components.MikaSwitch
import com.wangzan101.mika.ui.components.PageBackground
import com.wangzan101.mika.ui.components.RowChevron
import com.wangzan101.mika.ui.components.StatusPill
import com.wangzan101.mika.ui.components.PillTone
import com.wangzan101.mika.ui.theme.MikaIcons
import com.wangzan101.mika.ui.theme.MikaSpace
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.MikaType

/**
 * DroidDive console: Skydive-only home. Connection status, Direct Control switch,
 * phone control, Connect AI and settings. No chat, no internal model.
 */
@Composable
fun ConsoleScreen(
    status: SystemStatus,
    directOn: Boolean,
    onDirect: (Boolean) -> Unit,
    backgroundAllowed: Boolean = false,
    onBackgroundAllowed: (Boolean) -> Unit = {},
    connectSummary: String,
    updateVersion: String?,
    onConnectAi: () -> Unit,
    onPhoneSetup: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
    onVoice: () -> Unit = {},
) {
    val c = MikaTheme.colors
    PageBackground {
        Column(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MikaSpace.Page),
        ) {
            Spacer(Modifier.height(32.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MikaLogo(76.dp)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.app_name), style = MikaType.Title, color = c.ink)
                Text(
                    stringResource(R.string.console_tagline) + " · " + BuildConfig.VERSION_NAME,
                    style = MikaType.Hint, color = c.ink2,
                )
            }
            Spacer(Modifier.height(16.dp))
            GroupLabel(stringResource(R.string.console_status_group))
            GroupCard {
                val helperOk = status.builtinShell == BuiltinShellStatus.Running
                ListRow(
                    MikaIcons.Phone, stringResource(R.string.console_helper_title),
                    stringResource(if (helperOk) R.string.console_helper_ready else R.string.console_helper_not_ready),
                    first = true, onClick = onPhoneSetup,
                ) {
                    StatusPill(
                        stringResource(if (helperOk) R.string.console_on else R.string.console_off),
                        if (helperOk) PillTone.Ok else PillTone.Warn,
                    )
                }
                val a11yOk = status.accessibility == AccessibilityState.On
                ListRow(
                    MikaIcons.Info, stringResource(R.string.console_a11y_title),
                    stringResource(if (a11yOk) R.string.console_a11y_ready else R.string.console_a11y_not_ready),
                    onClick = onPhoneSetup,
                ) {
                    StatusPill(
                        stringResource(if (a11yOk) R.string.console_on else R.string.console_off),
                        if (a11yOk) PillTone.Ok else PillTone.Warn,
                    )
                }
            }
            GroupLabel(stringResource(R.string.direct_control_title))
            GroupCard {
                ListRow(
                    MikaIcons.Terminal, stringResource(R.string.direct_control_title),
                    stringResource(R.string.direct_control_sub), first = true,
                    onClick = { onDirect(!directOn) },
                ) { MikaSwitch(directOn, onDirect, Modifier.testTag("direct-control")) }
                ListRow(
                    MikaIcons.Phone, "Izinkan task background",
                    if (backgroundAllowed)
                        "Agen boleh bekerja di layar background (butuh helper/wireless debugging)"
                    else
                        "Mati: agen bekerja di layar utama saja, cukup Accessibility, tanpa wireless debugging",
                    onClick = { onBackgroundAllowed(!backgroundAllowed) },
                ) { MikaSwitch(backgroundAllowed, onBackgroundAllowed, Modifier.testTag("background-allowed")) }
                ListRow(
                    MikaIcons.Link, stringResource(R.string.console_connect_title), connectSummary,
                    onClick = onConnectAi,
                ) { RowChevron() }
            }
            GroupLabel("Suara")
            GroupCard {
                ListRow(MikaIcons.Info, "Suara", "Perintah suara + sesi live OpenAI", first = true, onClick = onVoice) { RowChevron() }
            }
            GroupLabel(stringResource(R.string.settings_title))
            GroupCard {
                ListRow(MikaIcons.Gear, stringResource(R.string.settings_title), first = true, onClick = onSettings) { RowChevron() }
                ListRow(
                    MikaIcons.Info, stringResource(R.string.console_about_title),
                    updateVersion?.let { stringResource(R.string.console_update_ready, it) },
                    onClick = onAbout,
                ) { RowChevron() }
            }
            Spacer(Modifier.height(MikaSpace.S24))
        }
    }
}
