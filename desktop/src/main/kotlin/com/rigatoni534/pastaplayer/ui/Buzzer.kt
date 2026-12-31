package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.Composable

private val None: (Buzz, Float) -> Unit = { _, _ -> }

/** Nothing on a PC shakes. */
@Composable
internal fun rememberBuzzer(): (Buzz, Float) -> Unit = None
