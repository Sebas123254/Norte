package com.sierracode.norte.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java.canonicalName,
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrationFromVersion2To8PreservesLegacyData() {
        val databaseName = "migration-v2-to-v8-test"
        val legacyDatabase = helper.createDatabase(databaseName, 2)
        legacyDatabase.execSQL(
            """
            INSERT INTO `expenses` (
                `id`, `type`, `amountCents`, `currency`, `category`, `subcategory`,
                `dateEpochDay`, `merchantName`, `notes`
            ) VALUES
                ('travel', 'GASTO', 25000, 'MXN', 'VIAJES', 'Vuelo', 20000, 'Aerolínea', NULL),
                ('food', 'INGRESO', 6500, 'MXN', 'COMIDA', 'Restaurante', 20001, 'Café', 'Comida')
            """.trimIndent()
        )
        legacyDatabase.execSQL(
            "INSERT INTO `debts` (`id`, `creditorName`, `description`, `amountCents`, `interestRatePercent`, `minimumPaymentCents`, `dueDateEpochDay`, `strategy`, `status`, `createdAt`) " +
                "VALUES ('legacy-debt', 'Friend', '', 10000, 0, 0, NULL, 'SNOWBALL', 'ACTIVA', 0)"
        )
        legacyDatabase.close()

        val migratedDatabase = helper.runMigrationsAndValidate(
            databaseName,
            8,
            true,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,
            AppDatabase.MIGRATION_7_8
        )
        try {
            migratedDatabase.query(
                "SELECT category, customCategoryName, merchant, paymentMethod, notes, photoUri, type, createdAt " +
                    "FROM expenses WHERE id = 'travel'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("OTROS", cursor.getString(0))
                assertEquals("Viajes", cursor.getString(1))
                assertEquals("Aerolínea", cursor.getString(2))
                assertEquals("EFECTIVO", cursor.getString(3))
                assertEquals("Subcategoría: Vuelo", cursor.getString(4))
                assertTrue(cursor.isNull(5))
                assertEquals("GASTO", cursor.getString(6))
                assertEquals(20_000L * 86_400_000L, cursor.getLong(7))
            }
            migratedDatabase.query("SELECT notes, merchant, type FROM expenses WHERE id = 'food'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Comida\nSubcategoría: Restaurante", cursor.getString(0))
                assertEquals("Café", cursor.getString(1))
                assertEquals("INGRESO", cursor.getString(2))
                assertFalse(cursor.moveToNext())
            }
            migratedDatabase.query("SELECT type FROM debts WHERE id = 'legacy-debt'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("OTRA", cursor.getString(0))
                assertFalse(cursor.moveToNext())
            }
        } finally {
            migratedDatabase.close()
            InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migrationFromVersion7To8CopiesLegacyFileUriToAttachments() {
        val databaseName = "migration-v7-to-v8-documents-test"
        val legacyDatabase = helper.createDatabase(databaseName, 7)
        legacyDatabase.execSQL(
            "INSERT INTO `documents` (`id`, `ownerName`, `category`, `name`, `documentType`, `reminderLeadDays`, `fileUri`) " +
                "VALUES ('legacy-document', 'Me', 'Identity', 'License', 'LICENCIA', 60, 'file:///documents/license.jpg')"
        )
        legacyDatabase.close()

        val migratedDatabase = helper.runMigrationsAndValidate(
            databaseName,
            8,
            true,
            AppDatabase.MIGRATION_7_8
        )
        try {
            migratedDatabase.query(
                "SELECT fileUri, attachmentUris FROM documents WHERE id = 'legacy-document'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("file:///documents/license.jpg", cursor.getString(0))
                assertEquals("file:///documents/license.jpg", cursor.getString(1))
                assertFalse(cursor.moveToNext())
            }
        } finally {
            migratedDatabase.close()
            InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migrationFromVersion8To9MovesIncomesKeepsExpensesAndCreatesEmptySalaries() {
        val databaseName = "migration-v8-to-v9-test"
        val legacyDatabase = helper.createDatabase(databaseName, 8)
        legacyDatabase.execSQL(
            """
            INSERT INTO `expenses` (
                `id`, `amountCents`, `currency`, `category`, `customCategoryName`,
                `dateEpochDay`, `merchant`, `paymentMethod`, `notes`, `photoUri`, `type`, `createdAt`
            ) VALUES
                ('exp-1', 15000, 'MXN', 'COMIDA', NULL, 20010, 'Tacos', 'EFECTIVO', 'Cena', NULL, 'GASTO', 1000),
                ('inc-1', 500000, 'MXN', 'COMIDA', NULL, 20011, 'Empresa SA', 'TRANSFERENCIA', 'Pago', NULL, 'INGRESO', 2000),
                ('inc-2', 120000, 'MXN', 'OTROS', 'Bono anual', 20012, 'Cliente', 'TRANSFERENCIA', NULL, NULL, 'INGRESO', 3000)
            """.trimIndent()
        )
        legacyDatabase.close()

        val migratedDatabase = helper.runMigrationsAndValidate(
            databaseName,
            9,
            true,
            AppDatabase.MIGRATION_8_9
        )
        try {
            migratedDatabase.query(
                "SELECT amountCents, currency, category, customCategoryName, dateEpochDay, source, notes, salaryId, createdAt " +
                    "FROM incomes WHERE id = 'inc-1'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(500000L, cursor.getLong(0))
                assertEquals("MXN", cursor.getString(1))
                assertEquals("OTROS", cursor.getString(2))
                assertEquals("Comida", cursor.getString(3))
                assertEquals(20011L, cursor.getLong(4))
                assertEquals("Empresa SA", cursor.getString(5))
                assertEquals("Pago", cursor.getString(6))
                assertTrue(cursor.isNull(7))
                assertEquals(2000L, cursor.getLong(8))
                assertFalse(cursor.moveToNext())
            }

            migratedDatabase.query(
                "SELECT category, customCategoryName, source FROM incomes WHERE id = 'inc-2'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("OTROS", cursor.getString(0))
                assertEquals("Bono anual", cursor.getString(1))
                assertEquals("Cliente", cursor.getString(2))
                assertFalse(cursor.moveToNext())
            }

            migratedDatabase.query("SELECT id, type FROM expenses").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("exp-1", cursor.getString(0))
                assertEquals("GASTO", cursor.getString(1))
                assertFalse(cursor.moveToNext())
            }

            migratedDatabase.query("SELECT COUNT(*) FROM salaries").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        } finally {
            migratedDatabase.close()
            InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(databaseName)
        }
    }
}
