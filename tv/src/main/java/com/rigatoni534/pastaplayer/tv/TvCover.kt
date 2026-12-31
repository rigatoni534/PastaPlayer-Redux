package com.rigatoni534.pastaplayer.tv

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.sync.NoCover
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.sync.coverWait
import kotlinx.coroutines.delay

/**
 * A cover that doesn't give up: if it doesn't come, it's asked for again for as long as it's on
 * screen, less and less often, and right away once its device answers again. Until then there's a
 * music note, so nothing flickers.
 */
@Composable
internal fun TvCover(uri: Uri?, modifier: Modifier, shape: Shape, iconSize: Dp) {
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ms_music_note), null, Modifier.size(iconSize), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        if (uri == null) return@Box
        var failures by remember(uri) { mutableIntStateOf(0) }
        var missing by remember(uri) { mutableStateOf(false) }
        var attempt by remember(uri) { mutableIntStateOf(0) }
        val here = uri.host?.let { Sync.around[it]?.here } == true
        val was = remember(uri) { booleanArrayOf(here) }
        LaunchedEffect(uri, failures, here) {
            val back = here && !was[0]
            was[0] = here
            if (failures == 0) return@LaunchedEffect
            delay(if (back) 500L else coverWait(failures, missing, here))
            attempt++
        }
        key(uri, attempt) {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = {
                    missing = it.result.throwable is NoCover
                    failures++
                },
                onSuccess = { failures = 0 },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
