package com.december172.daytiles

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.december172.daytiles.data.DayRepository
import com.december172.daytiles.data.local.BackupDestinationNotEmptyException
import com.december172.daytiles.data.local.BackupImportMode
import com.december172.daytiles.data.local.BackupImportResult
import com.december172.daytiles.data.local.CourseEntity
import com.december172.daytiles.data.local.DayTilesDatabase
import com.december172.daytiles.data.local.ExpenseEntity
import com.december172.daytiles.data.local.JournalEntryEntity
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseBackupTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val date = LocalDate.of(2026, 12, 1)
    private val month = YearMonth.from(date)
    private lateinit var live: DayTilesDatabase
    private lateinit var repo: DayRepository

    @Before fun open() {
        live = Room.inMemoryDatabaseBuilder(context, DayTilesDatabase::class.java).build()
        repo = DayRepository(live)
    }

    @After fun close() { live.close() }

    @Test fun exportedBackupRestoresAllTablesIntoAnEmptyDatabase() = runBlocking {
        withBackup(seed = { source, _ ->
            source.saveJournal(JournalEntryEntity(date = date, content = "Recovered journal", createdAt = 1, updatedAt = 1))
            val task = source.addTask(date, "Recovered task", "Details", "school", null)
            source.saveSubtasks(task, listOf("Child"))
            source.deleteTask(task)
            source.addSticker(date, "⭐")
            source.saveGoal("WEEK", date, 4)
            source.addCourse(CourseEntity(name = "Course", weekday = 2, startMinute = 540, endMinute = 600, location = "Room"))
            source.saveExpense(null, date, "Lunch", 695, "CNY", "food", "12:34:56")
            source.saveBudget(date, true, "CNY", 15000)
        }) { uri, sourceDb ->
            val tables = listOf("journal_entries", "tasks", "subtasks", "sticker_assets", "sticker_placements",
                "task_goals", "courses", "expenses", "budgets")
            val expected = tables.associateWith { snapshot(sourceDb, it) }
            assertTrue(expected.values.all { it.isNotEmpty() })
            assertEquals(BackupImportResult(9), repo.importBackup(context, uri, BackupImportMode.FULL))
            assertEquals(expected, tables.associateWith { snapshot(live, it) })
            assertEquals("12:34:56", repo.observeExpenses(month).first().single().note)
            assertEquals("Child", repo.subtasksForTask(repo.observeDeletedTasks().first().single().id).single().title)
        }
    }

    @Test fun expenseImportPreservesExistingRecordsAndSkipsOnlyMatchedCopies() = runBlocking {
        val existing = repo.saveExpense(null, date, "Lunch", 1250, "CNY", "food", "Noon")
        val other = repo.saveExpense(null, date, "My purchase", 720, "HKD", "shopping", "")
        repo.saveJournal(JournalEntryEntity(date = date, content = "Keep this", createdAt = 1, updatedAt = 1))
        repo.saveBudget(date, true, "CNY", 8000)
        withBackup(seed = { source, _ ->
            repeat(2) { source.saveExpense(null, date, "Lunch", 1250, "CNY", "food", "Noon") }
            source.saveExpense(null, date, "Bus", 1250, "CNY", "transport", "Other payment")
            source.saveBudget(date, true, "CNY", 25000)
        }) { uri, _ ->
            assertEquals(BackupImportResult(2, 1), repo.importBackup(context, uri, BackupImportMode.EXPENSES))
            assertEquals(BackupImportResult(0, 3), repo.importBackup(context, uri, BackupImportMode.EXPENSES))
            val expenses = repo.observeExpenses(month).first()
            assertEquals(listOf("Bus", "Lunch", "Lunch", "My purchase"), expenses.map { it.title }.sorted())
            assertEquals("Lunch", expenses.single { it.id == existing }.title)
            assertEquals("My purchase", expenses.single { it.id == other }.title)
            assertEquals("Keep this", repo.journalFor(date))
            assertEquals(8000L, repo.observeBudgets(month).first().monthly.single().amountMinor)
        }
    }

    @Test fun fullRestoreRefusesToChangeAPopulatedDatabase() = runBlocking {
        repo.saveBudget(date, true, "CNY", 5000)
        withBackup(seed = { source, _ -> source.saveExpense(null, date, "Lunch", 999, "CNY", "food", "") }) { uri, _ ->
            try {
                repo.importBackup(context, uri, BackupImportMode.FULL)
                fail("Full restore into a populated database was allowed")
            } catch (_: BackupDestinationNotEmptyException) { }
            assertTrue(repo.observeExpenses(month).first().isEmpty())
            assertEquals(5000L, repo.observeBudgets(month).first().monthly.single().amountMinor)
        }
    }

    @Test fun invalidExpenseRollsBackTheWholeImportInBothModes() = runBlocking {
        withBackup(seed = { source, sourceDb ->
            source.saveJournal(JournalEntryEntity(date = date, content = "Do not commit", createdAt = 1, updatedAt = 1))
            source.saveExpense(null, date, "Valid", 2000, "CNY", "food", "")
            sourceDb.financeDao().insertExpense(
                ExpenseEntity(date = date, title = "Invalid", amountMinor = -100, currency = "CNY", createdAt = 1, updatedAt = 1),
            )
        }) { uri, _ ->
            for (mode in BackupImportMode.entries) {
                try {
                    repo.importBackup(context, uri, mode)
                    fail("Invalid expense was imported")
                } catch (_: IllegalArgumentException) { }
                assertTrue(repo.observeExpenses(month).first().isEmpty())
                assertTrue(repo.observeJournals(month).first().isEmpty())
            }
        }
    }

    @Test fun nonDatabaseFileIsRejectedWithoutWriting() = runBlocking {
        val file = File.createTempFile("not-daytiles-", ".db", context.cacheDir)
        try {
            file.writeText("not a SQLite database")
            val result = runCatching { repo.importBackup(context, Uri.fromFile(file), BackupImportMode.EXPENSES) }
            assertTrue(result.isFailure)
            assertTrue(repo.observeExpenses(month).first().isEmpty())
        } finally {
            file.delete()
        }
    }

    private fun snapshot(database: DayTilesDatabase, table: String): List<List<String?>> =
        database.openHelper.readableDatabase.query("SELECT * FROM `$table` ORDER BY rowid").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(List(cursor.columnCount) { cursor.getString(it) })
            }
        }

    private suspend fun withBackup(
        seed: suspend (DayRepository, DayTilesDatabase) -> Unit,
        test: suspend (Uri, DayTilesDatabase) -> Unit,
    ) {
        val name = "backup-source-test-${UUID.randomUUID()}.db"
        val sourceDb = Room.databaseBuilder(context, DayTilesDatabase::class.java, name).build()
        val file = File.createTempFile("backup-test-", ".db", context.cacheDir)
        try {
            val source = DayRepository(sourceDb)
            seed(source, sourceDb)
            val uri = Uri.fromFile(file)
            source.exportBackup(context, uri)
            test(uri, sourceDb)
        } finally {
            sourceDb.close()
            context.deleteDatabase(name)
            file.delete()
        }
    }
}
