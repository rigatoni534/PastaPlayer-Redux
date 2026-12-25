package com.rigatoni534.pastaplayer.integrations

import androidx.compose.foundation.lazy.LazyListScope

/** Discord only takes songs from apps on the same computer, so just the PC version has a page for it. */
internal const val hasDiscordPage = false

@Suppress("UnusedReceiverParameter")
internal fun LazyListScope.discordPage() = Unit
