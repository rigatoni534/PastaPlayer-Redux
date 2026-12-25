package com.rigatoni534.pastaplayer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.MusicSource
import com.rigatoni534.pastaplayer.settings.Group
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.settings.SectionHeader
import com.rigatoni534.pastaplayer.settings.SettingSubtitle
import com.rigatoni534.pastaplayer.settings.SettingTitle
import com.rigatoni534.pastaplayer.ui.glass.TextButton

/** What the app is running on, for the few places that differ. */
object Device {
    const val isPc = true
    const val name = "PC"
    val system: String get() = System.getProperty("os.name").let { if (it.startsWith("Mac")) "macOS" else it }
}

/** The folders music is looked for in, and a way to add more. */
internal fun LazyListScope.musicPlaces() {
    item { SectionHeader("Where your music is") }
    val folders = MusicSource.folders
    items(folders.size) { i ->
        val context = LocalContext.current
        val folder = folders[i]
        Group(if (i == 0) GroupPosition.First else GroupPosition.Middle) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SettingTitle(R.drawable.ms_library_music, folder.name.ifEmpty { folder.path })
                    SettingSubtitle(folder.path)
                }
                if (folder != PcFiles.music) TextButton(onClick = {
                    MusicSource.removeFolder(folder)
                    MusicLibrary.refresh(context)
                }) { Text("Remove") }
            }
        }
    }
    item {
        val context = LocalContext.current
        Group(GroupPosition.Last, onClick = {
            PcFiles.chooseFolder(null)?.let {
                MusicSource.addFolder(it)
                MusicLibrary.refresh(context)
            }
        }) {
            SettingTitle(R.drawable.ms_playlist_add, "Add a folder")
            SettingSubtitle("Music in it, and in any folder inside it, joins your library")
        }
    }
}
