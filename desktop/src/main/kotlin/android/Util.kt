package android.util

object Log {
    private fun say(level: String, tag: String, text: String, e: Throwable?): Int {
        System.err.println("$level/$tag: $text" + (e?.let { " ($it)" } ?: ""))
        return 0
    }

    fun d(@Suppress("UNUSED_PARAMETER") tag: String, @Suppress("UNUSED_PARAMETER") text: String) = 0
    fun i(tag: String, text: String, e: Throwable? = null) = say("I", tag, text, e)
    fun w(tag: String, text: String, e: Throwable? = null) = say("W", tag, text, e)
    fun e(tag: String, text: String, e: Throwable? = null) = say("E", tag, text, e)
}

/** Keeps the [max] things used last. */
class LruCache<K : Any, V : Any>(private val max: Int) {
    private val map = object : LinkedHashMap<K, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>) = size > max
    }

    @Synchronized fun get(key: K): V? = map[key]
    @Synchronized fun put(key: K, value: V): V? = map.put(key, value)
    @Synchronized fun remove(key: K): V? = map.remove(key)
    @Synchronized fun evictAll() = map.clear()
}

object Base64 {
    const val NO_WRAP = 2
    fun encodeToString(bytes: ByteArray, @Suppress("UNUSED_PARAMETER") flags: Int): String = java.util.Base64.getEncoder().encodeToString(bytes)
    fun decode(text: String, @Suppress("UNUSED_PARAMETER") flags: Int): ByteArray = java.util.Base64.getMimeDecoder().decode(text)
}
