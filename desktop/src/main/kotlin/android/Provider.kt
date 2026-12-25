package android.provider

import android.net.Uri

object MediaStore {
    const val UNKNOWN_STRING = "<unknown>"

    object Audio {
        object Media {
            val EXTERNAL_CONTENT_URI: Uri = Uri.parse("content://media/external/audio/media")
            const val DATA = "_data"
        }
    }
}

object Settings { const val ACTION_APPLICATION_DETAILS_SETTINGS = "settings" }
