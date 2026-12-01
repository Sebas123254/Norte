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
    fun migrationFromVersion2To7PreservesLegacyData() {
        val databaseName = "migration-v2-to-v7-test"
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
            7,
            true,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7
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
}
