package com.businessdatamanager.core.model.field

/**
 * The symbology of a scanned code (`claude/main/field-types.md`, *Scanned codes*). The name is stored in the
 * JSON of `QR` and `BARCODE` fields and exported as is, so it never changes. `QR` is the only matrix format; all
 * others are linear barcodes. Never name it "QR code" (`claude/features/scanned-codes.md`).
 */
enum class ScanFormat(val isLinear: Boolean) {
    QR(isLinear = false),
    EAN_8(isLinear = true),
    EAN_13(isLinear = true),
    UPC_A(isLinear = true),
    UPC_E(isLinear = true),
    CODE_39(isLinear = true),
    CODE_93(isLinear = true),
    CODE_128(isLinear = true),
    ITF(isLinear = true),
    CODABAR(isLinear = true),
    GS1_DATABAR(isLinear = true),
    GS1_DATABAR_EXPANDED(isLinear = true);

    companion object {
        /** Every linear format: what a `BARCODE` field accepts unless the domain restricts it. */
        val LINEAR: Set<ScanFormat> = entries.filter { it.isLinear }.toSet()
    }
}
