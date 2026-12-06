package com.december172.daytiles.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        JournalEntryEntity::class,
        TaskEntity::class,
        StickerAssetEntity::class,
        StickerPlacementEntity::class,
        SubtaskEntity::class,
        TaskGoalEntity::class,
        CourseEntity::class,
        ExpenseEntity::class,
        BudgetEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
@TypeConverters(DateConverters::class)
abstract class DayTilesDatabase : RoomDatabase() {
    abstract fun journalDao(): JournalDao
    abstract fun taskDao(): TaskDao
    abstract fun subtaskDao(): SubtaskDao
    abstract fun planningDao(): PlanningDao
    abstract fun stickerPlacementDao(): StickerPlacementDao
    abstract fun financeDao(): FinanceDao

    companion object {
        const val FILE_NAME = "daytiles.db"

        @Volatile
        private var instance: DayTilesDatabase? = null

        fun getInstance(context: Context): DayTilesDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DayTilesDatabase::class.java,
                    FILE_NAME,
                ).addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                ).build().also { instance = it }
            }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `deletedAt` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_deletedAt` ON `tasks` (`deletedAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, `title` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `category` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_date_currency` ON `expenses` (`date`, `currency`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `budgets` (`periodStart` TEXT NOT NULL, `periodType` TEXT NOT NULL, `currency` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`periodStart`, `periodType`, `currency`))")
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sticker_placements` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` TEXT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sticker_placements_date` " +
                        "ON `sticker_placements` (`date`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sticker_placements_date_sortOrder` " +
                        "ON `sticker_placements` (`date`, `sortOrder`)",
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sticker_assets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_sticker_assets_kind_source` " +
                        "ON `sticker_assets` (`kind`, `source`)",
                )
                db.execSQL(
                    """
                    INSERT INTO `sticker_assets` (`kind`, `source`, `displayName`, `createdAt`)
                    SELECT 'EMOJI', `symbol`, `symbol`, MIN(`createdAt`)
                    FROM `sticker_placements`
                    GROUP BY `symbol`
                    """.trimIndent(),
                )
                db.execSQL("ALTER TABLE `sticker_placements` RENAME TO `sticker_placements_v2`")
                db.execSQL("DROP INDEX IF EXISTS `index_sticker_placements_date`")
                db.execSQL("DROP INDEX IF EXISTS `index_sticker_placements_date_sortOrder`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sticker_placements` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` TEXT NOT NULL,
                        `assetId` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`assetId`) REFERENCES `sticker_assets`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `sticker_placements` (`id`, `date`, `assetId`, `sortOrder`, `createdAt`)
                    SELECT p.`id`, p.`date`, a.`id`, p.`sortOrder`, p.`createdAt`
                    FROM `sticker_placements_v2` p
                    JOIN `sticker_assets` a ON a.`kind` = 'EMOJI' AND a.`source` = p.`symbol`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `sticker_placements_v2`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sticker_placements_date` " +
                        "ON `sticker_placements` (`date`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sticker_placements_date_sortOrder` " +
                        "ON `sticker_placements` (`date`, `sortOrder`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sticker_placements_assetId` " +
                        "ON `sticker_placements` (`assetId`)",
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `reminderAt` INTEGER")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `details` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subtasks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `parentTaskId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_subtasks_parentTaskId_sortOrder` " +
                        "ON `subtasks` (`parentTaskId`, `sortOrder`)",
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `importance` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `urgency` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `prioritySet` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `task_goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `periodStart` TEXT NOT NULL, `periodType` TEXT NOT NULL, `targetCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_task_goals_periodStart_periodType` ON `task_goals` (`periodStart`, `periodType`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `courses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `weekday` INTEGER NOT NULL, `startMinute` INTEGER NOT NULL, `endMinute` INTEGER NOT NULL, `location` TEXT NOT NULL, `reminderMinutes` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_courses_weekday_startMinute` ON `courses` (`weekday`, `startMinute`)")
            }
        }
    }
}
