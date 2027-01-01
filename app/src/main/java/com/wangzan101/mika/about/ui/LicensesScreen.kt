package com.wangzan101.mika.about.ui

import com.wangzan101.mika.R
import androidx.compose.ui.res.stringResource
import com.wangzan101.mika.i18n.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wangzan101.mika.ui.components.FooterNote
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.GroupLabel
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.MikaCard
import com.wangzan101.mika.ui.components.SubPage
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.MikaType

/** 许可证页上第三方组件的数据;与仓库 licenses/THIRD_PARTY_NOTICES.md 的条目一一对应(LicensesTest 核对)。 */
object Licenses {
    data class Entry(val name: String, val license: String, val note: String)

    /** 说明按界面语言写;版本号、网址、版权行原样作参数填进去。名称与 THIRD_PARTY_NOTICES.md 的标题一致,不翻译。 */
    val GPL_SOURCE_OFFER: String get() = tr(R.string.licenses_gpl_source_offer)



    val ENTRIES: List<Entry> get() = listOf(
        Entry("Mika", "Apache-2.0", tr(R.string.licenses_note_mika)),
        Entry("Kotlin 标准库", "Apache-2.0", tr(R.string.licenses_note_kotlin, "kotlin-stdlib 2.1.20", "JetBrains annotations 23.0.0", "https://kotlinlang.org/")),
        Entry("kotlinx.coroutines", "Apache-2.0", tr(R.string.licenses_note_version, "1.9.0", "https://github.com/Kotlin/kotlinx.coroutines")),
        Entry("kotlinx.serialization", "Apache-2.0", tr(R.string.licenses_note_version, "1.7.3", "https://github.com/Kotlin/kotlinx.serialization")),
        Entry("OkHttp", "Apache-2.0", tr(R.string.licenses_note_okhttp, "4.12.0", "https://square.github.io/okhttp/")),
        Entry("Okio", "Apache-2.0", tr(R.string.licenses_note_okio, "3.6.0", "https://github.com/square/okio/")),
        Entry("AndroidX(含 Jetpack Compose)", "Apache-2.0", tr(R.string.licenses_note_androidx,
            "Compose 1.7.6, Material3 1.3.1, Activity 1.9.3, Lifecycle 2.8.3, Core 1.13.1", "https://developer.android.com/jetpack/androidx")),
        Entry("Guava ListenableFuture(由 AndroidX 库引入)", "Apache-2.0", "listenablefuture 1.0. https://github.com/google/guava"),
        Entry("scrcpy", "Apache-2.0", tr(R.string.licenses_note_scrcpy)),
        Entry("ZXing", "Apache-2.0", tr(R.string.licenses_note_zxing, "3.5.3", "https://github.com/zxing/zxing")),
        Entry("Haze", "Apache-2.0", tr(R.string.licenses_note_haze, "1.2.2", "https://github.com/chrisbanes/haze")),
        Entry("Shizuku API", "Apache-2.0", tr(R.string.licenses_note_shizuku, "13.1.5", "https://github.com/RikkaApps/Shizuku-API")),
        Entry("MCP 服务品牌 logo（mcp/mcp-logos.json）", "CC0 1.0", tr(R.string.licenses_note_mcp_logos)),
        Entry("MCP 服务品牌 logo 补充集（mcp/mcp-logos.json）", "MIT", tr(R.string.licenses_note_lobe, "1.106.0",
            "Copyright (c) 2023 LobeHub. https://github.com/lobehub/lobe-icons")),
        Entry("Tailscale(tsnet)及其 Go 依赖", "BSD-3-Clause", tr(R.string.licenses_note_tailscale,
            "v1.106.4. Copyright (c) 2020 Tailscale Inc & contributors. https://github.com/tailscale/tailscale")),
    )
}

/**
 * 许可证页(关于页底部「Apache-2.0 开源许可」进来):先是许可证原文(assets/licenses/Apache-2.0.txt),
 * 下面列出随 Mika 发布的第三方组件,一个组件一行(名称、许可证),说明在行下面;页脚指向完整文本。
 */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val licenseText = remember {
        runCatching { context.assets.open(LICENSE_ASSET).use { it.readBytes().decodeToString() } }.getOrDefault("")
    }
    val thirdParty = Licenses.ENTRIES.filter { it.name != "Mika" }
    SubPage(AboutCopy.LICENSE_TITLE, onBack) {
        if (licenseText.isNotEmpty()) {
            MikaCard(Modifier.padding(bottom = 12.dp).testTag("license-text")) {
                Text(
                    licenseText.trimEnd(), Modifier.padding(16.dp),
                    style = MikaType.Micro.copy(fontFamily = FontFamily.Monospace),
                    color = MikaTheme.colors.ink2,
                )
            }
        }
        GroupLabel(stringResource(R.string.licenses_third_party, thirdParty.size))
        GroupCard(note = stringResource(R.string.licenses_footer)) {
            thirdParty.forEachIndexed { i, e ->
                Column {
                    ListRow(null, e.name, e.license, first = i == 0)
                    Text(e.note, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), style = MikaType.Hint, color = MikaTheme.colors.ink2)
                }
            }
        }
    }
}

private const val LICENSE_ASSET = "licenses/Apache-2.0.txt"
