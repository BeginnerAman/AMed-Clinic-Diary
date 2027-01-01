package com.amed.clinic.data.local.db

import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * Finds the earliest wall-clock creation day across genuine (non-sample) clinic records.
 * Uses `created_at` / `entry_timestamp` / `timestamp` (never user-editable `visit_date` or
 * `expense_date`) so back-dated entries never falsely expire a brand-new clinic trial.
 */
object EarliestRecordScanner {
    // 2000-01-01T00:00:00Z - ignores zero/invalid epoch values.
    private const val MIN_VALID_EPOCH_MS = 946_684_800_000L

    private val QUERIES = listOf(
        "SELECT MIN(created_at) FROM patients WHERE is_sample = 0 AND created_at > $MIN_VALID_EPOCH_MS",
        "SELECT MIN(created_at) FROM visits WHERE is_sample = 0 AND created_at > $MIN_VALID_EPOCH_MS",
        "SELECT MIN(entry_timestamp) FROM udhaar_ledger WHERE is_sample = 0 AND entry_timestamp > $MIN_VALID_EPOCH_MS",
        "SELECT MIN(created_at) FROM clinic_expenses WHERE created_at > $MIN_VALID_EPOCH_MS",
        "SELECT MIN(created_at) FROM wholesalers WHERE created_at > $MIN_VALID_EPOCH_MS",
        "SELECT MIN(entry_timestamp) FROM wholesaler_ledger WHERE entry_timestamp > $MIN_VALID_EPOCH_MS",
        "SELECT MIN(created_at) FROM medicine_batches WHERE created_at > $MIN_VALID_EPOCH_MS",
        "SELECT MIN(timestamp) FROM audit_log WHERE timestamp > $MIN_VALID_EPOCH_MS"
    )

    fun readFromRoom(db: AMedDatabase, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return runCatching {
            val sqlDb = db.openHelper.readableDatabase
            readFromSupportDb(sqlDb, zoneId)
        }.getOrDefault(0L)
    }

    fun readFromFile(dbFile: File, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        if (!dbFile.exists()) return 0L
        return runCatching {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { rawDb ->
                var earliestMs = Long.MAX_VALUE
                for (sql in QUERIES) {
                    val v = runCatching {
                        rawDb.rawQuery(sql, null).use { c ->
                            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                        }
                    }.getOrDefault(0L)
                    if (v in MIN_VALID_EPOCH_MS until earliestMs) {
                        earliestMs = v
                    }
                }
                toEpochDayOrZero(earliestMs, zoneId)
            }
        }.getOrDefault(0L)
    }

    private fun readFromSupportDb(sqlDb: SupportSQLiteDatabase, zoneId: ZoneId): Long {
        var earliestMs = Long.MAX_VALUE
        for (sql in QUERIES) {
            val v = runCatching {
                sqlDb.query(sql).use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                }
            }.getOrDefault(0L)
            if (v in MIN_VALID_EPOCH_MS until earliestMs) {
                earliestMs = v
            }
        }
        return toEpochDayOrZero(earliestMs, zoneId)
    }

    private fun toEpochDayOrZero(earliestMs: Long, zoneId: ZoneId): Long {
        if (earliestMs == Long.MAX_VALUE || earliestMs < MIN_VALID_EPOCH_MS) return 0L
        return Instant.ofEpochMilli(earliestMs).atZone(zoneId).toLocalDate().toEpochDay()
    }
}
