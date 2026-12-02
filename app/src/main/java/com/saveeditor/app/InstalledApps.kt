package com.saveeditor.app

import android.content.Context
import android.content.pm.ApplicationInfo

data class AppEntry(val label: String, val pkg: String, val isGame: Boolean)

// Aplikasi yang dipasang pengguna (bukan bawaan sistem), game di urutan atas.
fun installedApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    return pm.getInstalledApplications(0)
        .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != context.packageName }
        .map { info ->
            @Suppress("DEPRECATION")
            val game = info.category == ApplicationInfo.CATEGORY_GAME ||
                (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            AppEntry(pm.getApplicationLabel(info).toString(), info.packageName, game)
        }
        .sortedWith(compareByDescending<AppEntry> { it.isGame }.thenBy { it.label.lowercase() })
}
