package com.rigatoni534.pastaplayer.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.settings.ThemePreset

/** The first-time setup's screens, in order. */
internal enum class SetupStep(val label: String) {
    Welcome("Welcome"), Restore("Bring your things"), Music("Your music"), Look("Make it yours"),
    Layout("Your layout"), Lyrics("Lyrics"), Devices("Your devices"), Done("All set"),
}

/** Which screens show, and where the buttons lead. */
internal object SetupFlow {
    /**
     * The steps on this device. A TV has none: it has its own pairing screen. Someone who's used
     * PastaPlayer before ([restoring]) pairs instead of picking everything again: their settings
     * come over, except the layout, which is each device's own.
     */
    fun steps(isTv: Boolean, restoring: Boolean): List<SetupStep> = when {
        isTv -> emptyList()
        restoring -> listOf(SetupStep.Welcome, SetupStep.Restore, SetupStep.Music, SetupStep.Layout, SetupStep.Done)
        else -> SetupStep.entries - SetupStep.Restore
    }

    fun shows(isTv: Boolean, setupDone: Boolean, asked: Boolean): Boolean = !isTv && (!setupDone || asked)

    fun next(steps: List<SetupStep>, at: SetupStep): SetupStep = steps.getOrNull(steps.indexOf(at) + 1) ?: SetupStep.Done

    /** Where Back goes, or null from the first screen. */
    fun back(steps: List<SetupStep>, at: SetupStep): SetupStep? = steps.getOrNull(steps.indexOf(at) - 1)

    /** Skipping the welcome skips the lot; anywhere else, just that screen. Nothing is written. */
    fun skip(steps: List<SetupStep>, at: SetupStep): SetupStep = if (at == SetupStep.Welcome) SetupStep.Done else next(steps, at)
}

/** The looks the setup offers. */
internal enum class SetupLook(val label: String) { Solid("Solid"), Frosted("Frosted"), Liquid("Liquid glass") }

internal val AppSettings.setupLook: SetupLook
    get() = when {
        liquidGlass -> SetupLook.Liquid
        frostedGlass -> SetupLook.Frosted
        else -> SetupLook.Solid
    }

internal fun AppSettings.withSetupLook(look: SetupLook): AppSettings =
    copy(liquidGlass = look == SetupLook.Liquid, frostedGlass = look == SetupLook.Frosted)

internal fun AppSettings.withSetupTheme(mode: ThemeMode): AppSettings = copy(themeMode = mode)

/** Colours from [preset], or (null) from the song and the wallpaper, as PastaPlayer comes. */
internal fun AppSettings.withSetupColors(preset: ThemePreset?): AppSettings =
    if (preset == null) copy(dynamicColor = true, songColors = true, amoled = false)
    else copy(
        dynamicColor = false,
        songColors = false,
        seedColor = preset.seed,
        colorStyle = preset.style,
        amoled = preset.amoled,
        themeMode = if (preset.amoled) ThemeMode.Dark else themeMode,
    )

/** Whether [preset] (or, for null, the song and wallpaper) is what's picked. */
internal fun AppSettings.hasSetupColors(preset: ThemePreset?): Boolean =
    if (preset == null) dynamicColor && songColors
    else !dynamicColor && !songColors && seedColor == preset.seed && colorStyle == preset.style && amoled == preset.amoled

/** The setup is over. */
internal fun AppSettings.withSetupDone(): AppSettings = copy(setupDone = true)

/** Lets Settings show the setup again. */
object SetupRequests {
    internal var asked by mutableStateOf(false)
        private set

    fun again() {
        asked = true
    }

    internal fun over() {
        asked = false
    }
}
