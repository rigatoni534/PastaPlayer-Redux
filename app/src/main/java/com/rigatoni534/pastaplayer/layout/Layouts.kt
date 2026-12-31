package com.rigatoni534.pastaplayer.layout

import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange

/** A screen's layout: the user's own, made to suit this version, or [default]. */
fun AppSettings.layout(screen: ScreenId, specs: List<BlockSpec>, default: ScreenLayout): ScreenLayout =
    (layouts[screen]?.let(::readLayout) ?: default).fit(specs, default)

/** With [layout] for [screen]; null puts it back to the default. */
fun AppSettings.withLayout(screen: ScreenId, layout: ScreenLayout?): AppSettings =
    copy(layouts = if (layout == null) layouts - screen else layouts + (screen to layout.write()))

/** Stores a screen's layout; null puts it back to the default. */
fun SettingsChange.setLayout(screen: ScreenId, layout: ScreenLayout?) = this { it.withLayout(screen, layout) }
