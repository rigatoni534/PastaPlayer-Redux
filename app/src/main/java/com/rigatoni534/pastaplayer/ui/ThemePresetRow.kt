@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.settings.ThemePresets

/** Scrollable row of one-tap themes, each previewed with its real colors. */
@Composable
fun ThemePresetRow(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(ThemePresets) { preset ->
            val selected = !settings.dynamicColor && settings.seedColor == preset.seed &&
                settings.colorStyle == preset.style && settings.amoled == preset.amoled
            val scheme = remember(preset) {
                dynamicColorScheme(
                    seedColor = Color(preset.seed),
                    isDark = preset.amoled,
                    style = PaletteStyle.valueOf(preset.style.name), // ColorStyle names mirror PaletteStyle
                    specVersion = ColorSpec.SpecVersion.SPEC_2025,
                )
            }
            Column(
                Modifier
                    .width(76.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onChange {
                            it.copy(
                                dynamicColor = false,
                                seedColor = preset.seed,
                                colorStyle = preset.style,
                                amoled = preset.amoled,
                                themeMode = if (preset.amoled) ThemeMode.Dark else it.themeMode,
                            )
                        }
                    }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(if (selected) MaterialShapes.Cookie9Sided.toShape() else CircleShape)
                        .background(if (preset.amoled) Color.Black else scheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(scheme.primary, scheme.secondary, scheme.tertiary).forEach { c ->
                            Box(Modifier.size(12.dp).clip(CircleShape).background(c))
                        }
                    }
                }
                Text(
                    preset.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
