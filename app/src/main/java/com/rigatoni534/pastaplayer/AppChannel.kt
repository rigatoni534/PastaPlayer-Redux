package com.rigatoni534.pastaplayer

/** Which build this is: stable PastaPlayer, or PastaPlayer Experimental (its own app, numbered v1, v2, ...). */
object AppChannel {
    val experimental: Boolean = BuildConfig.CHANNEL == "experimental"

    /** The version people see and updates compare: "1.0.0", or "v12" for Experimental. */
    const val displayVersion: String = BuildConfig.VERSION_NAME

    /** Experimental releases are tagged like this, followed by the number ("experimental-v12"). */
    const val experimentalTagPrefix = "experimental-v"
}
