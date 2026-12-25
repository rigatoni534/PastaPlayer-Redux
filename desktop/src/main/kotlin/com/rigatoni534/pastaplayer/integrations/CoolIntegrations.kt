package com.rigatoni534.pastaplayer.integrations

import android.content.Context
import android.net.Uri

/** Better Together is with Pastaboard, a phone keyboard: on a PC there's never one to find. */
object CoolIntegrations {
    const val ActionHost = "com.rigatoni534.coolintegration.HOST"
    const val StatusAllowed = "allowed"
    const val StatusPending = "pending"
    const val StatusBlocked = "blocked"
    const val StatusUnreachable = "unreachable"

    data class CoolHost(val packageName: String, val uri: Uri)

    data class HostStatus(
        val host: CoolHost,
        val status: String,
        val name: String = "Pastaboard",
        val version: String? = null,
        val features: List<String> = emptyList(),
        val songColors: Boolean = false,
        val shareSong: Boolean = false,
        val error: String? = null,
    ) {
        val needsAllowing: Boolean get() = status == StatusPending || status == StatusBlocked
        val allowed: Boolean get() = status == StatusAllowed
    }

    val hosts = emptyList<HostStatus>()
    const val checked = true
    val needsAllowing: HostStatus? = null

    @Suppress("UNUSED_PARAMETER", "RedundantSuspendModifier") suspend fun hello(context: Context) = Unit
    @Suppress("UNUSED_PARAMETER") fun helloLater(context: Context) = Unit
    @Suppress("UNUSED_PARAMETER") fun clearLater(context: Context) = Unit
    fun displayName(s: HostStatus) = s.name
    @Suppress("UNUSED_PARAMETER") fun manage(context: Context, host: CoolHost) = Unit
}
