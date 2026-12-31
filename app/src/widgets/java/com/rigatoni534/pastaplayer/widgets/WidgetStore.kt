package com.rigatoni534.pastaplayer.widgets

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Remembers what was last playing, so a widget isn't blank after a restart. */
internal object WidgetStore {
    private const val File = "widgets"
    private const val Last = "last"

    fun save(context: Context, saved: Saved) {
        val o = JSONObject()
            .put("track", write(saved.track))
            .put("upNext", JSONArray(saved.upNext.map(::write)))
            .put("queue", JSONArray(saved.queue))
            .put("position", saved.positionMs)
            .put("shuffle", saved.shuffle)
            .put("repeat", saved.repeat)
        prefs(context).edit().putString(Last, o.toString()).apply()
    }

    fun load(context: Context): Saved? = runCatching {
        val o = JSONObject(prefs(context).getString(Last, null) ?: return null)
        val next = o.getJSONArray("upNext")
        val queue = o.getJSONArray("queue")
        Saved(
            read(o.getJSONObject("track")),
            List(next.length()) { read(next.getJSONObject(it)) },
            List(queue.length()) { queue.getLong(it) },
            o.getLong("position"),
            o.getBoolean("shuffle"),
            o.getInt("repeat"),
        )
    }.getOrNull()

    fun prefs(context: Context) = context.getSharedPreferences(File, Context.MODE_PRIVATE)

    private fun write(t: Track) = JSONObject()
        .put("id", t.id).put("title", t.title).put("artist", t.artist).put("artistTag", t.artistTag)
        .put("album", t.album).put("duration", t.durationMs).put("art", t.art ?: "")

    private fun read(o: JSONObject) = Track(
        o.getString("id"), o.getString("title"), o.getString("artist"), o.getString("artistTag"),
        o.getString("album"), o.getLong("duration"), o.getString("art").ifEmpty { null },
    )
}
