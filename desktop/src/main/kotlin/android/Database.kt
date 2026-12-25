package android.database

/** Rows read from a database. */
class Cursor private constructor(private val rows: List<List<Any?>>) : AutoCloseable {
    private var at = -1
    fun moveToFirst(): Boolean { at = 0; return rows.isNotEmpty() }
    fun moveToNext(): Boolean = ++at < rows.size
    fun getString(i: Int): String = rows[at][i]?.toString().orEmpty()
    fun getLong(i: Int): Long = (rows[at][i] as? Number)?.toLong() ?: 0L
    fun getInt(i: Int): Int = getLong(i).toInt()
    override fun close() = Unit

    companion object {
        internal fun of(rows: List<List<Any?>>) = Cursor(rows)
    }
}
