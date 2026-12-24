package org.barsik784.simplebarometer

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Reading(val time: Long, val pressure: Double)

class ReadingDb(context: Context) : SQLiteOpenHelper(context, "barometer.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE readings(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, pressure REAL NOT NULL)")
        db.execSQL("CREATE INDEX readings_time_idx ON readings(time)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // Compress the old per-event history into five-second averages.
            db.execSQL("CREATE TABLE readings_new(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, pressure REAL NOT NULL)")
            db.execSQL("INSERT INTO readings_new(time, pressure) " +
                "SELECT (time / 5000) * 5000, ROUND(AVG(pressure), 5) " +
                "FROM readings GROUP BY (time / 5000) ORDER BY time ASC")
            db.execSQL("DROP TABLE readings")
            db.execSQL("ALTER TABLE readings_new RENAME TO readings")
            db.execSQL("CREATE INDEX readings_time_idx ON readings(time)")
        }
    }

    fun add(time: Long, pressure: Double) {
        val v = ContentValues().apply { put("time", time); put("pressure", pressure) }
        writableDatabase.insert("readings", null, v)
    }

    fun all(): List<Reading> {
        val out = ArrayList<Reading>()
        readableDatabase.rawQuery("SELECT time, pressure FROM readings ORDER BY time ASC", null).use { c ->
            while (c.moveToNext()) out.add(Reading(c.getLong(0), c.getDouble(1)))
        }
        return out
    }

    fun range(from: Long, to: Long, bucketMs: Long): List<Reading> {
        val out = ArrayList<Reading>()
        readableDatabase.rawQuery(
            "SELECT CAST(AVG(time) AS INTEGER), AVG(pressure) FROM readings " +
                "WHERE time BETWEEN $from AND $to GROUP BY time / $bucketMs ORDER BY 1", null).use { c ->
            while (c.moveToNext()) out.add(Reading(c.getLong(0), c.getDouble(1)))
        }
        return out
    }

    fun edge(newest: Boolean): Reading? {
        val order = if (newest) "DESC" else "ASC"
        return readableDatabase.rawQuery(
            "SELECT time, pressure FROM readings ORDER BY time $order LIMIT 1", null).use { c ->
            if (c.moveToFirst()) Reading(c.getLong(0), c.getDouble(1)) else null
        }
    }

    fun count(): Long = readableDatabase.rawQuery("SELECT COUNT(*) FROM readings", null).use {
        if (it.moveToFirst()) it.getLong(0) else 0L
    }

    fun exportCsv(): String {
        val s = StringBuilder("timestamp_ms,datetime,pressure_hpa\n")
        all().forEach { r ->
            s.append(r.time).append(',')
                .append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date(r.time)))
                .append(',').append(String.format(java.util.Locale.US, "%.5f", r.pressure)).append('\n')
        }
        return s.toString()
    }
}
