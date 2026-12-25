package com.businessdatamanager.domain.master.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migrates from every committed schema in `domain/master/schemas/` to the current version (claude/main/branches.md,
 * claude/dev/testing.md). Add one test per new version with data checks.
 */
@RunWith(AndroidJUnit4::class)
class MasterDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), MasterDatabase::class.java)

    @Test
    fun schemaVersion1IsValid() {
        helper.createDatabase(NAME, 1).close()
        helper.runMigrationsAndValidate(NAME, MasterDatabase.VERSION, true, *MasterDatabase.MIGRATIONS).close()
    }

    private companion object {
        const val NAME = "domain-migration-test.db"
    }
}
