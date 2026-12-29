package com.rigatoni534.pastaplayer.integrations

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.discord.socialsdk.DiscordSocialSdkInit
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Set as the app or its player starts, before anything asks for it. */
internal lateinit var discordContext: Context

/**
 * The phone's way to Discord: Discord's own Social SDK, which hands the song to the Discord app on this phone. There's no
 * signing in, and PastaPlayer never sees the account.
 *
 * The SDK is `app/libs/discord_partner_sdk.aar`, from discord.com/developers. Its terms don't let it be in the repository;
 * a build without it takes `src/nodiscord` instead of this.
 */
internal object DiscordDoor {
    const val Retry = 60_000L
    const val Closed = "Install the Discord app on this phone and sign in to it"
    const val Hidden = "Can't see it? In Discord: Settings → Activity Privacy → Share my activity"
    const val CoversAbout = "Discord can't show the covers in your files, so PastaPlayer looks for the same ones online. That sends the artist and album or song name to Apple's music search."

    /** The phone's covers stay on the phone: only ones found online are shown. */
    @Suppress("UNUSED_PARAMETER")
    fun localCover(song: DiscordSong): ByteArray? = null

    /** What the SDK's library is made for. (It isn't packed for the others.) */
    val isThere: Boolean = android.os.Process.is64Bit() && "arm64-v8a" in android.os.Build.SUPPORTED_ABIS

    fun open(id: String): DiscordLine? {
        if (!installed()) return null
        return Line(id.toLong(), sdk)
    }

    private fun installed() = discordContext.packageManager.resolveService(Intent("com.discord.socialsdk.rpc.IDiscordRpcService").setPackage("com.discord"), 0) != null

    /**
     * The SDK reaches Discord through an activity, and loses it when that closes. Music goes on without one, so it gets this:
     * never shown, and only the app underneath.
     */
    private class Stage(app: Context) : Activity() {
        init { attachBaseContext(app.createConfigurationContext(app.resources.configuration)) }
        override fun getApplicationContext(): Context = discordContext
    }

    private val sdk: Sdk by lazy {
        val ready = CountDownLatch(1)
        var trouble: Throwable? = null
        // Activities can only be made on the main thread.
        Handler(Looper.getMainLooper()).post {
            try { DiscordSocialSdkInit.setEngineActivity(Stage(discordContext)) } catch (e: Throwable) { trouble = e }
            ready.countDown()
        }
        if (!ready.await(20, TimeUnit.SECONDS)) throw IOException("The app is busy")
        trouble?.let { throw IOException("Discord's SDK didn't start", it) }
        Native.load("discord_partner_sdk", Sdk::class.java)
    }

    /** The functions of the SDK that are used here (from its cdiscord.h). What it calls objects are places for one pointer. */
    @Suppress("FunctionName")
    private interface Sdk : Library {
        fun Discord_RunCallbacks()
        fun Discord_Free(what: Pointer?)

        fun Discord_Client_Init(client: Pointer)
        fun Discord_Client_Drop(client: Pointer)
        fun Discord_Client_SetApplicationId(client: Pointer, id: Long)
        fun Discord_Client_UpdateRichPresence(client: Pointer, activity: Pointer, done: Done, free: Pointer?, data: Pointer?)
        fun Discord_Client_ClearRichPresence(client: Pointer)

        fun Discord_ClientResult_Successful(result: Pointer): Byte
        fun Discord_ClientResult_ToString(result: Pointer, to: Text)

        fun Discord_Activity_Init(activity: Pointer)
        fun Discord_Activity_Drop(activity: Pointer)
        fun Discord_Activity_SetName(activity: Pointer, name: Text.ByValue)
        fun Discord_Activity_SetType(activity: Pointer, type: Int)
        fun Discord_Activity_SetStatusDisplayType(activity: Pointer, type: Pointer)
        fun Discord_Activity_SetDetails(activity: Pointer, text: Text)
        fun Discord_Activity_SetState(activity: Pointer, text: Text)
        fun Discord_Activity_SetAssets(activity: Pointer, assets: Pointer)
        fun Discord_Activity_SetTimestamps(activity: Pointer, times: Pointer)

        fun Discord_ActivityAssets_Init(assets: Pointer)
        fun Discord_ActivityAssets_Drop(assets: Pointer)
        fun Discord_ActivityAssets_SetLargeImage(assets: Pointer, text: Text)
        fun Discord_ActivityAssets_SetLargeText(assets: Pointer, text: Text)
        fun Discord_ActivityAssets_SetSmallImage(assets: Pointer, text: Text)
        fun Discord_ActivityAssets_SetSmallText(assets: Pointer, text: Text)

        fun Discord_ActivityTimestamps_Init(times: Pointer)
        fun Discord_ActivityTimestamps_Drop(times: Pointer)
        fun Discord_ActivityTimestamps_SetStart(times: Pointer, at: Long)
        fun Discord_ActivityTimestamps_SetEnd(times: Pointer, at: Long)
    }

    fun interface Done : Callback { fun invoke(result: Pointer, data: Pointer?) }

    /** Text the way the SDK takes it: UTF-8 and how long it is. */
    @Structure.FieldOrder("ptr", "size")
    open class Text : Structure() {
        @JvmField var ptr: Pointer? = null
        @JvmField var size: Long = 0
        class ByValue : Text(), Structure.ByValue

        fun set(s: String) = apply {
            val b = s.toByteArray()
            ptr = Memory(b.size + 1L).apply { write(0, b, 0, b.size) }
            size = b.size.toLong()
        }
    }

    private class Line(private val id: Long, private val sdk: Sdk) : DiscordLine {
        /** Null while nothing plays: then there's no need to keep Discord awake. */
        private var client: Pointer? = null

        private fun place() = Memory(8).apply { clear() }
        private fun text(s: String) = Text().set(s)

        override fun show(song: DiscordSong?, cover: String?, badge: Boolean) {
            if (song == null) return hangUp()
            if (!installed()) throw IOException("Discord is gone")
            val c = client ?: place().also { sdk.Discord_Client_Init(it); sdk.Discord_Client_SetApplicationId(it, id); client = it }
            // The same as the PC sends.
            val a = song.activity(cover, badge = badge)
            var answer: String? = null
            val done = Done { result, _ -> answer = if (sdk.Discord_ClientResult_Successful(result).toInt() != 0) "" else words(result) }
            val activity = place()
            val assets = place()
            val times = place()
            sdk.Discord_Activity_Init(activity)
            sdk.Discord_ActivityAssets_Init(assets)
            sdk.Discord_ActivityTimestamps_Init(times)
            try {
                sdk.Discord_Activity_SetName(activity, Text.ByValue().apply { set(a.getString("name")) })
                sdk.Discord_Activity_SetType(activity, a.getInt("type"))
                sdk.Discord_Activity_SetStatusDisplayType(activity, Memory(4).apply { setInt(0, a.getInt("status_display_type")) })
                sdk.Discord_Activity_SetDetails(activity, text(a.getString("details")))
                if (a.has("state")) sdk.Discord_Activity_SetState(activity, text(a.getString("state")))
                a.getJSONObject("assets").let {
                    sdk.Discord_ActivityAssets_SetLargeImage(assets, text(it.getString("large_image")))
                    sdk.Discord_ActivityAssets_SetLargeText(assets, text(it.getString("large_text")))
                    if (it.has("small_image")) {
                        sdk.Discord_ActivityAssets_SetSmallImage(assets, text(it.getString("small_image")))
                        sdk.Discord_ActivityAssets_SetSmallText(assets, text(it.getString("small_text")))
                    }
                }
                sdk.Discord_Activity_SetAssets(activity, assets)
                a.getJSONObject("timestamps").let {
                    sdk.Discord_ActivityTimestamps_SetStart(times, it.getLong("start"))
                    if (it.has("end")) sdk.Discord_ActivityTimestamps_SetEnd(times, it.getLong("end"))
                }
                sdk.Discord_Activity_SetTimestamps(activity, times)
                sdk.Discord_Client_UpdateRichPresence(c, activity, done, null, null)
            } finally {
                sdk.Discord_ActivityTimestamps_Drop(times)
                sdk.Discord_ActivityAssets_Drop(assets)
                sdk.Discord_Activity_Drop(activity)
            }
            // Its answers only come when they're asked for.
            pump(15_000) { answer != null }
            when (answer) {
                "" -> Unit
                null -> throw IOException("Discord didn't answer")
                else -> { Log.w("Discord", "Didn't take the song: $answer"); throw IOException(answer) }
            }
        }

        private inline fun pump(most: Long, until: () -> Boolean) {
            val end = System.nanoTime() + most * 1_000_000
            while (true) {
                sdk.Discord_RunCallbacks()
                if (until() || System.nanoTime() > end) return
                Thread.sleep(50)
            }
        }

        private fun words(result: Pointer): String {
            val t = Text()
            sdk.Discord_ClientResult_ToString(result, t)
            val at = t.ptr ?: return "?"
            return String(at.getByteArray(0, t.size.toInt())).also { sdk.Discord_Free(at) }
        }

        private fun hangUp() {
            val c = client ?: return
            client = null
            sdk.Discord_Client_ClearRichPresence(c)
            // A moment for that to get there.
            pump(500) { false }
            sdk.Discord_Client_Drop(c)
        }

        override fun close() = hangUp()
    }
}
