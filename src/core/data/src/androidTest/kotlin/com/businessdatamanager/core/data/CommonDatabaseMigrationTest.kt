package com.businessdatamanager.core.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.businessdatamanager.core.data.db.CommonDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migrates from every committed schema in `core/data/schemas/` to the current version (claude/main/branches.md,
 * claude/dev/testing.md). Add one test per new version with data checks.
 */
@RunWith(AndroidJUnit4::class)
class CommonDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), CommonDatabase::class.java)

    @Test
    fun schemaVersion1IsValid() {
        helper.createDatabase(NAME, 1).close()
        helper.runMigrationsAndValidate(NAME, CommonDatabase.VERSION, true, *CommonDatabase.MIGRATIONS).close()
    }

    private companion object {
        const val NAME = "common-migration-test.db"
    }
}
