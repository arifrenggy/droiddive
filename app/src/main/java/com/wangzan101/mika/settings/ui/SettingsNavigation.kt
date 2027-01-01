package com.wangzan101.mika.settings.ui

/** Settings sub-pages in the Skydive-only console. */
enum class SettingsPage { Home, ComputerAccess, PhoneOps, AppAccess, AppPace, SelfCheck, Root, OriginAccess, Permissions, Language }

internal fun SettingsPage.parent(): SettingsPage = when (this) {
    SettingsPage.Home -> SettingsPage.Home
    SettingsPage.AppAccess, SettingsPage.AppPace, SettingsPage.SelfCheck, SettingsPage.Root -> SettingsPage.PhoneOps
    else -> SettingsPage.Home
}

internal fun SettingsPage.backTo(entry: SettingsPage?, jump: SettingsJump? = null): SettingsPage? = when {
    this == entry -> null
    jump != null && jump.to == this -> jump.from
    else -> parent()
}

internal data class SettingsJump(val from: SettingsPage, val to: SettingsPage)

internal fun SettingsPage.depth(): Int = when (this) {
    SettingsPage.Home -> 0
    else -> 1 + parent().depth()
}
