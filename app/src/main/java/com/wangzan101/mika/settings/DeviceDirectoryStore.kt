package com.wangzan101.mika.settings

import android.content.Context
import android.content.SharedPreferences

/** Download-folder policy for the phone helper. Sandbox folder grants are gone. */
class DeviceDirectoryStore(private val prefs: SharedPreferences) {
    data class DownloadPolicy(val enabled: Boolean, val revision: Long)
    fun download(): DownloadPolicy = DownloadPolicy(
        prefs.getBoolean("download", false), prefs.getLong("revision", 0),
    )
    fun setDownload(enabled: Boolean) {
        val current = download()
        if (current.enabled != enabled) {
            prefs.edit().putBoolean("download", enabled).putLong("revision", current.revision + 1).apply()
        }
    }
    companion object {
        @Volatile private var instance: DeviceDirectoryStore? = null
        fun get(context: Context): DeviceDirectoryStore = instance ?: synchronized(this) {
            instance ?: DeviceDirectoryStore(
                context.applicationContext.getSharedPreferences("device-directories", Context.MODE_PRIVATE),
            ).also { instance = it }
        }
    }
}
