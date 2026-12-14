package com.sierracode.norte.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sierracode.norte.data.local.dao.*
import com.sierracode.norte.data.local.entity.*

@Database(
    entities = [
        Document::class, Expense::class,
        Goal::class, Debt::class,
        GoalMovement::class,
        Income::class, Salary::class,
    ],
    version = 9,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun goalDao(): GoalDao
    abstract fun debtDao(): DebtDao
    abstract fun incomeDao(): IncomeDao
    abstract fun salaryDao(): SalaryDao

    companion object {
        const val SCHEMA_VERSION = 9

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_dateEpochDay` ON `expenses` (`dateEpochDay`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_category` ON `expenses` (`category`)")
                db.execSQL("DROP TABLE IF EXISTS `budget_categories`")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documents ADD COLUMN `lastNotifiedHito` INTEGER")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE `expenses_new` (
                        `id` TEXT NOT NULL,
                        `amountCents` INTEGER NOT NULL,
                        `currency` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `customCategoryName` TEXT,
                        `dateEpochDay` INTEGER NOT NULL,
                        `merchant` TEXT,
                        `paymentMethod` TEXT NOT NULL DEFAULT 'EFECTIVO',
                        `notes` TEXT,
                        `photoUri` TEXT,
                        `type` TEXT NOT NULL DEFAULT 'GASTO',
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `expenses_new` (
                        `id`, `amountCents`, `currency`, `category`, `customCategoryName`,
                        `dateEpochDay`, `merchant`, `paymentMethod`, `notes`, `photoUri`, `type`, `createdAt`
                    )
                    SELECT
                        `id`, `amountCents`, `currency`,
                        CASE WHEN `category` = 'VIAJES' THEN 'OTROS' ELSE `category` END,
                        CASE WHEN `category` = 'VIAJES' THEN 'Viajes' ELSE NULL END,
                        `dateEpochDay`, `merchantName`, 'EFECTIVO',
                        CASE
                            WHEN `subcategory` IS NULL OR TRIM(`subcategory`) = '' THEN `notes`
                            WHEN `notes` IS NULL OR TRIM(`notes`) = '' THEN 'Subcategoría: ' || `subcategory`
                            ELSE `notes` || char(10) || 'Subcategoría: ' || `subcategory`
                        END,
                        NULL, `type`,
                        CASE WHEN `dateEpochDay` > 0 THEN `dateEpochDay` * 86400000
                            ELSE ${System.currentTimeMillis()} END
                    FROM `expenses`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `expenses`")
                db.execSQL("ALTER TABLE `expenses_new` RENAME TO `expenses`")
                db.execSQL("CREATE INDEX `index_expenses_dateEpochDay` ON `expenses` (`dateEpochDay`)")
                db.execSQL("CREATE INDEX `index_expenses_category` ON `expenses` (`category`)")
                db.execSQL("CREATE INDEX `index_expenses_type` ON `expenses` (`type`)")
            }
        }

        // ⬇️ NUEVA: crea la tabla de movimientos de metas (GoalMovement)
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goal_movements` (
                        `id` TEXT NOT NULL,
                        `goalId` TEXT NOT NULL,
                        `amountCents` INTEGER NOT NULL,
                        `description` TEXT,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_dateEpochDay` ON `expenses` (`dateEpochDay`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_category` ON `expenses` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_type` ON `expenses` (`type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_movements_goalId` ON `goal_movements` (`goalId`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE debts ADD COLUMN `type` TEXT NOT NULL DEFAULT 'OTRA'")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documents ADD COLUMN `attachmentUris` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE documents SET attachmentUris = fileUri WHERE fileUri IS NOT NULL AND fileUri != ''")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `incomes` (
                        `id` TEXT NOT NULL,
                        `amountCents` INTEGER NOT NULL,
                        `currency` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `customCategoryName` TEXT,
                        `dateEpochDay` INTEGER NOT NULL,
                        `source` TEXT,
                        `notes` TEXT,
                        `salaryId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_incomes_dateEpochDay` ON `incomes` (`dateEpochDay`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_incomes_salaryId` ON `incomes` (`salaryId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `salaries` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `origin` TEXT,
                        `amountCents` INTEGER NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `payDay` INTEGER,
                        `active` INTEGER NOT NULL,
                        `startDateEpochDay` INTEGER,
                        `notes` TEXT,
                        `lastRemindedDueEpochDay` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO `incomes` (
                        `id`, `amountCents`, `currency`, `category`, `customCategoryName`,
                        `dateEpochDay`, `source`, `notes`, `salaryId`, `createdAt`
                    )
                    SELECT
                        `id`, `amountCents`, `currency`, 'OTROS',
                        COALESCE(
                            `customCategoryName`,
                            upper(substr(`category`, 1, 1)) || lower(substr(`category`, 2))
                        ),
                        `dateEpochDay`, `merchant`, `notes`, NULL, `createdAt`
                    FROM `expenses`
                    WHERE `type` = 'INGRESO'
                    """.trimIndent()
                )
                db.execSQL("DELETE FROM `expenses` WHERE `type` = 'INGRESO'")
            }
        }
    }
}