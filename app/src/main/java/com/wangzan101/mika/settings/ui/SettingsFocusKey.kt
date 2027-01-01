package com.wangzan101.mika.settings.ui

/** In-page focus identifiers shared by settings sub-pages. */
object SettingsFocusKey {
    const val OPERATING_PACE = "operating_pace"
    const val ACCESSIBILITY = "accessibility"
    const val SHIZUKU = "shizuku"
    const val WIRELESS = "wireless_debugging"
    const val SPLASH_SKIP = "splash_skip"
    const val LOCK_SCREEN_TASKS = "lock_screen_tasks"
    const val LOCK_SCREEN_CREDENTIAL = "lock_screen_credential"
    const val SCREEN_OFF_BATTERY = "screen_off_battery"
    const val PERM_NOTIFICATIONS = "perm_notifications"
    const val APPEARANCE = "appearance"
    const val ACCENT_COLOR = "accent_color"
    const val BACKGROUND_SKIN = "background_skin"
    const val CUSTOM_LOGO = "custom_logo"
    const val APP_LANGUAGE = "app_language"
    val ALL: Set<String> = setOf(
        OPERATING_PACE, ACCESSIBILITY, SHIZUKU, WIRELESS, SPLASH_SKIP,
        LOCK_SCREEN_TASKS, LOCK_SCREEN_CREDENTIAL, SCREEN_OFF_BATTERY,
        PERM_NOTIFICATIONS, APPEARANCE, ACCENT_COLOR, BACKGROUND_SKIN,
        CUSTOM_LOGO, APP_LANGUAGE,
    )
}
