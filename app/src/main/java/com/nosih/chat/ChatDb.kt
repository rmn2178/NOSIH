package com.nosih.chat

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * The one open helper for `chat.db`, shared by conversations, memories, app tips, search, and the
 * Personal Knowledge Graph, so a single connection pool serves the file and every table upgrades
 * together ([ChatDbSchema]).
 *
 * Tuned for high-throughput concurrent FTS4 + PKG reads with WAL (`PRAGMA journal_mode=WAL`),
 * 16 MB memory-mapped I/O, and a strict 4 MB page cache ceiling (`PRAGMA cache_size=-4000`) to
 * preserve Android RAM headroom for 4.7 GB on-device MoE LLM inference.
 */
class ChatDb private constructor(context: Context) : SQLiteOpenHelper(context, NAME, null, ChatDbSchema.VERSION) {
    val readable: SQLiteDatabase get() = readableDatabase
    val writable: SQLiteDatabase get() = writableDatabase

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        // Enable Write-Ahead Logging (PRAGMA journal_mode=WAL) through Android's pool-aware API.
        runCatching { db.enableWriteAheadLogging() }
        applyPerformancePragmas(db)
    }

    override fun onCreate(db: SQLiteDatabase) {
        ChatDbSchema.create.forEach(db::execSQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        ChatDbSchema.migrations(oldVersion, newVersion).forEach(db::execSQL)
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        if (!db.isReadOnly && !db.isWriteAheadLoggingEnabled) {
            runCatching { db.enableWriteAheadLogging() }
        }
        applyPerformancePragmas(db)
    }

    /**
     * Applies per-connection SQLite throughput and memory-ceiling PRAGMAs.
     * Row-returning PRAGMAs (`mmap_size`, `busy_timeout`) execute via `rawQuery` so Android's
     * SQLite bindings never throw, and every PRAGMA is independently wrapped in `runCatching`
     * so Robolectric and in-memory test databases never fail.
     */
    private fun applyPerformancePragmas(db: SQLiteDatabase) {
        if (!db.isReadOnly) {
            runCatching { db.execSQL("PRAGMA synchronous=NORMAL") }
        }
        runCatching { db.execSQL("PRAGMA temp_store=MEMORY") }
        runCatching { db.execSQL("PRAGMA cache_size=$CACHE_SIZE_KIB") }
        runCatching {
            db.rawQuery("PRAGMA mmap_size=$MMAP_SIZE_BYTES", null).use { it.moveToFirst() }
        }
        runCatching {
            db.rawQuery("PRAGMA busy_timeout=$BUSY_TIMEOUT_MS", null).use { it.moveToFirst() }
        }
    }

    companion object {
        const val NAME = "chat.db"

        /** Negative value caps SQLite page cache in KiB (-4000 = 4 MB cap for LLM RAM headroom). */
        internal const val CACHE_SIZE_KIB = -4000

        /** 16 MB memory-mapped I/O window for low-latency FTS4 + KG reads. */
        internal const val MMAP_SIZE_BYTES = 16_777_216L

        /** 3-second busy timeout prevents transient SQLITE_BUSY stalls under concurrent load. */
        internal const val BUSY_TIMEOUT_MS = 3000

        @Volatile private var instance: ChatDb? = null

        fun get(context: Context): ChatDb =
            instance ?: synchronized(this) { instance ?: ChatDb(context.applicationContext).also { instance = it } }
    }
}
