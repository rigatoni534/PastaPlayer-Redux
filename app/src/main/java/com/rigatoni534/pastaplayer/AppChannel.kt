package com.rigatoni534.pastaplayer

/** Which build this is. */
object AppChannel {
    /** The TV app has downloads of its own. */
    val tv: Boolean = BuildConfig.CHANNEL == "tv"

    /** The version people see and updates compare: "1.0.0". */
    const val displayVersion: String = BuildConfig.VERSION_NAME
}
