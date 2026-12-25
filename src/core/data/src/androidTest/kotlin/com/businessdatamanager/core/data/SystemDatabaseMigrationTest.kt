package com.businessdatamanager.core.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.businessdatamanager.core.data.db.SystemDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Migrates from every committed `system.db` schema in `core/data/schemas/` (claude/data/system-db.md). */
@RunWith(AndroidJUnit4::class)
class SystemDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SystemDatabase::class.java)

    @Test
    fun schemaVersion1IsValid() {
        helper.createDatabase(NAME, 1).close()
        helper.runMigrationsAndValidate(NAME, SystemDatabase.VERSION, true, *SystemDatabase.MIGRATIONS).close()
    }

    private companion object {
        const val NAME = "system-migration-test.db"
    }
}
