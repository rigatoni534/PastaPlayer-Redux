package android.database.sqlite

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/** The same SQLite as on the phone, so the database has the same layout. */
abstract class SQLiteOpenHelper(context: Context, name: String, @Suppress("UNUSED_PARAMETER") factory: Any?, private val version: Int) {
    private val file = File(context.filesDir, name)

    val writableDatabase: SQLiteDatabase by lazy {
        file.parentFile.mkdirs()
        val db = SQLiteDatabase(DriverManager.getConnection("jdbc:sqlite:${file.path}"))
        val has = db.rawQuery("PRAGMA user_version", null).use { it.moveToFirst(); it.getInt(0) }
        if (has == 0) onCreate(db) else if (has < version) onUpgrade(db, has, version)
        if (has < version) db.execSQL("PRAGMA user_version = $version")
        db
    }

    abstract fun onCreate(db: SQLiteDatabase)
    abstract fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int)
}

class SQLiteDatabase(private val connection: Connection) {
    @Synchronized fun execSQL(sql: String) { connection.createStatement().use { it.execute(sql) } }

    private fun run(sql: String, args: List<Any?>): Int = connection.prepareStatement(sql).use { s ->
        args.forEachIndexed { i, a -> s.setObject(i + 1, a) }
        s.executeUpdate()
    }

    /** The new row's id. */
    @Synchronized fun insert(table: String, @Suppress("UNUSED_PARAMETER") hack: String?, v: ContentValues): Long {
        run("INSERT INTO $table (${v.values.keys.joinToString()}) VALUES (${v.values.keys.joinToString { "?" }})", v.values.values.toList())
        return rawQuery("SELECT last_insert_rowid()", null).use { it.moveToFirst(); it.getLong(0) }
    }

    @Synchronized fun update(table: String, v: ContentValues, where: String?, args: Array<String>?): Int =
        run("UPDATE $table SET ${v.values.keys.joinToString { "$it = ?" }}" + (where?.let { " WHERE $it" } ?: ""), v.values.values.toList() + numbers(args))

    @Synchronized fun delete(table: String, where: String?, args: Array<String>?): Int =
        run("DELETE FROM $table" + (where?.let { " WHERE $it" } ?: ""), numbers(args))

    @Synchronized fun rawQuery(sql: String, args: Array<String>?): Cursor = connection.prepareStatement(sql).use { s ->
        numbers(args).forEachIndexed { i, a -> s.setObject(i + 1, a) }
        s.executeQuery().use { r ->
            val n = r.metaData.columnCount
            Cursor.of(buildList { while (r.next()) add(List(n) { r.getObject(it + 1) }) })
        }
    }

    /** Written as numbers where they are, so comparing with a number column works everywhere. */
    private fun numbers(args: Array<String>?): List<Any> = args.orEmpty().map { it.toLongOrNull() ?: it }
}
