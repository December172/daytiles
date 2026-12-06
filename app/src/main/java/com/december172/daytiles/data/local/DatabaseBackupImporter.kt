package com.december172.daytiles.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.december172.daytiles.domain.model.Money
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal enum class BackupImportMode { EXPENSES, FULL }

internal data class BackupImportResult(val added: Int, val skipped: Int = 0)

internal class BackupDestinationNotEmptyException : IllegalStateException("DayTiles database is not empty")

internal class DatabaseBackupImporter(private val database: DayTilesDatabase) {
    suspend fun importBackup(context: Context, uri: Uri, mode: BackupImportMode): BackupImportResult =
        withContext(Dispatchers.IO) {
            val staged = File.createTempFile("daytiles-import-", ".db", context.cacheDir)
            try {
                copyToCache(context, uri, staged)
                // Older SQLite versions need writable staging to open a checkpointed WAL database.
                SQLiteDatabase.openDatabase(
                    staged.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                ).use { source ->
                    val live = database.openHelper.writableDatabase
                    val tables = if (mode == BackupImportMode.FULL) restoreOrder else listOf("expenses")
                    validate(source, live, tables)
                    database.withTransaction {
                        when (mode) {
                            BackupImportMode.EXPENSES -> mergeExpenses(source, live)
                            BackupImportMode.FULL -> restoreEmptyDatabase(source, live)
                        }
                    }
                }
            } finally {
                SQLiteDatabase.deleteDatabase(staged)
            }
        }

    private suspend fun copyToCache(context: Context, uri: Uri, staged: File) {
        val input = context.contentResolver.openInputStream(uri) ?: error("Cannot read backup")
        input.use {
            staged.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var size = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    require(size <= MAX_BYTES) { "Backup is too large" }
                    output.write(buffer, 0, count)
                }
                require(size > 0) { "Backup is empty" }
            }
        }
    }

    private fun validate(source: SQLiteDatabase, live: SupportSQLiteDatabase, tables: List<String>) {
        require(source.version == live.version) { "Unsupported database version" }
        val physicalTables = source.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND sql LIKE 'CREATE TABLE %'", null,
        ).use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }
        require(physicalTables.containsAll(tables + "room_master_table")) { "Missing backup tables" }
        val identityQuery = "SELECT identity_hash FROM room_master_table WHERE id = 42"
        val expectedIdentity = live.query(identityQuery).use { cursor ->
            check(cursor.moveToFirst())
            cursor.getString(0)
        }
        require(source.rawQuery(identityQuery, null).use { it.moveToFirst() && it.getString(0) == expectedIdentity }) {
            "Not a compatible DayTiles backup"
        }
        require(source.rawQuery("PRAGMA quick_check(1)", null).use { it.moveToFirst() && it.getString(0) == "ok" }) {
            "Damaged backup"
        }
        for (table in tables) {
            val query = "SELECT * FROM `$table` LIMIT 0"
            val expected = live.query(query).use { it.columnNames.toSet() }
            require(source.rawQuery(query, null).use { it.columnNames.toSet() == expected }) { "Invalid backup columns" }
        }
    }

    private suspend fun mergeExpenses(source: SQLiteDatabase, live: SupportSQLiteDatabase): BackupImportResult {
        // Count matches rather than using a set, so two identical purchases in the backup stay two purchases.
        val unmatched = mutableMapOf<ExpenseEntity, Int>()
        live.query("SELECT * FROM expenses").use { cursor ->
            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val key = cursor.readExpense().withoutIdentity()
                unmatched[key] = unmatched.getOrDefault(key, 0) + 1
            }
        }
        var added = 0
        var skipped = 0
        source.rawQuery("SELECT * FROM expenses ORDER BY id", null).use { cursor ->
            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val expense = cursor.readExpense()
                val key = expense.withoutIdentity()
                val matches = unmatched.getOrDefault(key, 0)
                if (matches > 0) {
                    if (matches == 1) unmatched.remove(key) else unmatched[key] = matches - 1
                    skipped++
                } else {
                    database.financeDao().insertExpense(expense.copy(id = 0))
                    added++
                }
            }
        }
        return BackupImportResult(added, skipped)
    }

    private suspend fun restoreEmptyDatabase(source: SQLiteDatabase, live: SupportSQLiteDatabase): BackupImportResult {
        // Check inside the same transaction as the inserts, so no new data can be overwritten.
        if (restoreOrder.any { table -> live.query("SELECT 1 FROM `$table` LIMIT 1").use { it.moveToFirst() } }) {
            throw BackupDestinationNotEmptyException()
        }
        var added = 0
        for (table in restoreOrder) {
            // Derive the insert columns from the trusted destination, not the imported file.
            val columns = live.query("SELECT * FROM `$table` LIMIT 0").use { it.columnNames }
            val projection = columns.joinToString { "`$it`" }
            source.rawQuery("SELECT $projection FROM `$table`", null).use { cursor ->
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    if (table == "expenses") cursor.readExpense()
                    for (column in listOf("date", "periodStart")) {
                        val index = cursor.getColumnIndex(column)
                        if (index >= 0) LocalDate.parse(cursor.getString(index))
                    }
                    val values = ContentValues(columns.size)
                    columns.forEachIndexed { index, column ->
                        when (cursor.getType(index)) {
                            Cursor.FIELD_TYPE_NULL -> values.putNull(column)
                            Cursor.FIELD_TYPE_INTEGER -> values.put(column, cursor.getLong(index))
                            Cursor.FIELD_TYPE_FLOAT -> values.put(column, cursor.getDouble(index))
                            Cursor.FIELD_TYPE_STRING -> values.put(column, cursor.getString(index))
                            Cursor.FIELD_TYPE_BLOB -> values.put(column, cursor.getBlob(index))
                            else -> error("Unsupported column type")
                        }
                    }
                    check(live.insert(table, SQLiteDatabase.CONFLICT_ABORT, values) != -1L)
                    added++
                }
            }
        }
        return BackupImportResult(added)
    }

    private fun Cursor.readExpense(): ExpenseEntity {
        fun text(column: String) = getString(getColumnIndexOrThrow(column))
        fun number(column: String): Long {
            val index = getColumnIndexOrThrow(column)
            require(getType(index) == Cursor.FIELD_TYPE_INTEGER) { "Invalid expense number" }
            return getLong(index)
        }
        val expense = ExpenseEntity(
            id = number("id"),
            date = LocalDate.parse(text("date")),
            title = text("title"),
            amountMinor = number("amountMinor"),
            currency = text("currency"),
            category = text("category"),
            note = text("note"),
            createdAt = number("createdAt"),
            updatedAt = number("updatedAt"),
        )
        require(expense.title.isNotBlank() && expense.amountMinor in 1..Money.MAX_AMOUNT_MINOR &&
            expense.currency in Money.currencies) { "Invalid backup expense" }
        return expense
    }

    private fun ExpenseEntity.withoutIdentity() = copy(id = 0, createdAt = 0, updatedAt = 0)

    private companion object {
        const val MAX_BYTES = 128L * 1024 * 1024

        // Restore parents before their dependent rows.
        val restoreOrder = listOf(
            "journal_entries", "tasks", "subtasks", "sticker_assets", "sticker_placements",
            "task_goals", "courses", "expenses", "budgets",
        )
    }
}
