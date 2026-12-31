package com.rigatoni534.pastaplayer.settings

import android.content.Context

/** Whether this is an update of an app that was already here, rather than a new install. */
internal fun installedBefore(context: Context): Boolean = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    info.lastUpdateTime > info.firstInstallTime
}.getOrDefault(false)
