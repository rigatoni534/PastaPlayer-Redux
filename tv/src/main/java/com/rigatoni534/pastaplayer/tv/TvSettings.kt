@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.extras.snowSeason
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.frosted

/** The TV's settings: how it looks, one switch to a row. */
@Composable
internal fun TvSettings(settings: AppSettings, change: SettingsChange, shapes: Backdrop?, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(600.dp).frosted(shapes, RoundedCornerShape(38.dp), c.surfaceContainer, plain = if (settings.tvFrost) 0.92f else 1f).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Settings", Modifier.padding(start = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineLargeEmphasized, fontWeight = FontWeight.SemiBold)
            Toggle(R.drawable.ms_album, "Buttons on the cover", "Play here, Devices and Home as circles on the album art", settings.tvCoverButtons, first = true) {
                change { it.copy(tvCoverButtons = !it.tvCoverButtons) }
            }
            Toggle(R.drawable.ms_water_drop, "Frosted glass", "See-through, blurred cards. Off is solid, and lighter on the TV", settings.tvFrost) {
                change { it.copy(tvFrost = !it.tvFrost) }
            }
            // Only offered in season, as on the phone. The next three are the same on all your devices.
            if (snowSeason()) Toggle(R.drawable.ms_ac_unit, "Snow", "Falls over the screen. Also on your other devices", settings.snowfall) {
                change { it.copy(snowfall = !it.snowfall) }
            }
            Toggle(R.drawable.ms_lyrics, "Lyrics glow", "Words light up as they're sung. Also on your other devices", settings.lyricsGlow) {
                change { it.copy(lyricsGlow = !it.lyricsGlow) }
            }
            Toggle(R.drawable.ms_visibility, "Blur other lines", "Only the line being sung is sharp. Also on your other devices", settings.lyricsBlur) {
                change { it.copy(lyricsBlur = !it.lyricsBlur) }
            }
        }
    }
}

@Composable
private fun Toggle(@DrawableRes icon: Int, title: String, text: String, on: Boolean, first: Boolean = false, flip: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    if (first) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val grow by animateFloatAsState(if (focused) 1.02f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "toggle")
    val fill by animateColorAsState(if (focused) c.secondaryContainer else Color.Transparent, label = "fill")
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().scale(grow).focusRequester(focus).background(fill, shape).picked(focused, shape).clip(shape)
            .clickable(source, null, onClick = flip).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = 16.dp).size(40.dp).background(c.primaryContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = c.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 1)
        }
        // The row's what's pressed; this shows which way it is.
        Switch(on, onCheckedChange = null, Modifier.padding(start = 16.dp).focusProperties { canFocus = false })
    }
}
