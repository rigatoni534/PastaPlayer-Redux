package com.rigatoni534.pastaplayer.settings

import android.content.Context

/**
 * Whether PastaPlayer has been used on this computer before. Every version has kept things in its
 * data folder from the first time it opened (where its window was, if nothing else). Asked before
 * this one writes anything there.
 */
internal fun installedBefore(context: Context): Boolean = context.filesDir.list()?.isNotEmpty() == true
