package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.DrawScope

/** How something looks right now, told by what draws it, for drawing it somewhere else too. */
class Look {
    var draw by mutableStateOf<DrawScope.() -> Unit>({})
}
