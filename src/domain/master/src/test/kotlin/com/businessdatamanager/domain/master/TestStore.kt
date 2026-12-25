package com.businessdatamanager.domain.master

import androidx.room.Room
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.ScanFormat
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.domain.master.db.MasterDatabase
import com.businessdatamanager.domain.master.db.MasterDatabaseSource
import java.math.BigDecimal
import java.time.Instant
import org.robolectric.RuntimeEnvironment

/** An in-memory `domain.db` and the record store on top of it. */
internal class TestStore {
    val database: MasterDatabase = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(),
        MasterDatabase::class.java
    ).allowMainThreadQueries().build()

    var closed = false

    private val source = object : MasterDatabaseSource {
        override suspend fun database(): MasterDatabase = database

        override suspend fun isIntact(thorough: Boolean) = true

        override suspend fun compact() = Unit

        override suspend fun close() {
            closed = true
        }
    }

    val store = MasterRecordStore(source, MasterDomainConfig())

    fun close() = database.close()

    companion object {
        val T0: Instant = Instant.parse("2026-01-01T00:00:00Z")

        /** Generated sample data only (CLAUDE.md §2). */
        fun item(
            createdAt: Instant = T0,
            updatedAt: Instant = createdAt,
            id: RecordId = RecordId.random(),
            title: String = "Sample item"
        ) = Record(id, mapOf(MasterFields.TITLE to FieldValue.Text.of(title)), createdAt, updatedAt)

        fun fullItem(id: RecordId = RecordId.random()) = Record(
            id,
            mapOf(
                MasterFields.TITLE to FieldValue.Text.of("Café sample"),
                MasterFields.DESCRIPTION to FieldValue.Text.of("Line one\nLine two"),
                MasterFields.RATE to FieldValue.Decimal(BigDecimal("19.50")),
                MasterFields.ENABLED to FieldValue.Bool(false),
                MasterFields.PHONE to FieldValue.Phone("+4930123456"),
                MasterFields.REFERENCE_QR to FieldValue.Scan(ScanFormat.QR, "sample:qr", byteArrayOf(0, 1, 2)),
                MasterFields.BARCODE to FieldValue.Scan(ScanFormat.EAN_13, "4006381333931")
            ),
            T0,
            T0.plusSeconds(5)
        )
    }
}
