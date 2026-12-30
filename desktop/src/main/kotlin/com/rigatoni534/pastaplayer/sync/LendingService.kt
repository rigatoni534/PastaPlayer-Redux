package com.rigatoni534.pastaplayer.sync

import android.content.Context

/** The phone needs a service to stay reachable while it lends its music; the PC just is. */
object LendingService {
    fun start(context: Context) = Unit
    fun notificationShown(context: Context) = false
    fun openNotificationSettings(context: Context) = Unit
}
