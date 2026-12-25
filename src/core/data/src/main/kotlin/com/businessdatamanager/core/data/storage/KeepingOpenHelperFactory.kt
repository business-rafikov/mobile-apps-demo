package com.businessdatamanager.core.data.storage

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

/**
 * Plain SQLite that keeps a damaged file. The platform deletes it by default and creates an empty one, so the user
 * would lose all records without a word, and a photo is soon an orphan without them. SQLCipher never deletes.
 */
internal class KeepingOpenHelperFactory(private val onDamaged: () -> Unit) : SupportSQLiteOpenHelper.Factory {
    private val framework = FrameworkSQLiteOpenHelperFactory()

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        framework.create(
            SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                .name(configuration.name)
                .callback(KeepingCallback(configuration.callback, onDamaged))
                .noBackupDirectory(configuration.useNoBackupDirectory)
                .build()
        )
}

private class KeepingCallback(private val room: SupportSQLiteOpenHelper.Callback, private val onDamaged: () -> Unit) :
    SupportSQLiteOpenHelper.Callback(room.version) {
    override fun onConfigure(db: SupportSQLiteDatabase) = room.onConfigure(db)

    override fun onCreate(db: SupportSQLiteDatabase) = room.onCreate(db)

    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
        room.onUpgrade(db, oldVersion, newVersion)

    override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
        room.onDowngrade(db, oldVersion, newVersion)

    override fun onOpen(db: SupportSQLiteDatabase) = room.onOpen(db)

    override fun onCorruption(db: SupportSQLiteDatabase) = onDamaged()
}
