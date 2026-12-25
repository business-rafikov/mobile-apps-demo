package com.businessdatamanager.core.export

/** The number formats used in a workbook, each once. */
internal class XlsxStyles {
    private val formats = LinkedHashMap<String, Int>()

    /** The style of cells with the number format [format]. */
    fun of(format: String): Int = formats.getOrPut(format) { FIRST_CUSTOM + formats.size }

    fun xml(): String = buildString {
        append(XlsxParts.XML).append("<styleSheet xmlns=\"${XlsxParts.MAIN}\">")
        if (formats.isNotEmpty()) {
            append("<numFmts count=\"${formats.size}\">")
            formats.forEach { (format, style) ->
                append("<numFmt numFmtId=\"${formatId(style)}\" formatCode=\"${XlsxText.escape(format)}\"/>")
            }
            append("</numFmts>")
        }
        append("<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>")
        append("<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>")
        append("<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill>")
        append("<fill><patternFill patternType=\"gray125\"/></fill></fills>")
        append("<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>")
        append("<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>")
        append("<cellXfs count=\"${FIRST_CUSTOM + formats.size}\">")
        append(xf(format = 0)).append(xf(format = 0, font = 1)).append(xf(BUILT_IN_DATE)).append(xf(BUILT_IN_DATE_TIME))
        formats.values.forEach { append(xf(formatId(it))) }
        append("</cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>")
        append("</styleSheet>")
    }

    private fun formatId(style: Int) = FIRST_FORMAT_ID + style - FIRST_CUSTOM

    private fun xf(format: Int, font: Int = 0) =
        "<xf numFmtId=\"$format\" fontId=\"$font\" fillId=\"0\" borderId=\"0\" " +
            "xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\"/>"

    companion object {
        const val HEADER = 1
        const val DATE = 2
        const val DATE_TIME = 3
        private const val FIRST_CUSTOM = 4

        /** Formats below this number are built in. */
        private const val FIRST_FORMAT_ID = 164

        /** Built-in formats that the reader's app shows in its own locale. */
        private const val BUILT_IN_DATE = 14
        private const val BUILT_IN_DATE_TIME = 22
    }
}

/** The fixed parts of a workbook with two sheets. */
internal object XlsxParts {
    const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
    const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val RELATIONS = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val DOCUMENT = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"

    const val CONTENT_TYPES = XML +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/xl/workbook.xml\" ContentType=\"$TYPE.sheet.main+xml\"/>" +
        "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"$TYPE.worksheet+xml\"/>" +
        "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"$TYPE.worksheet+xml\"/>" +
        "<Override PartName=\"/xl/styles.xml\" ContentType=\"$TYPE.styles+xml\"/></Types>"

    const val ROOT_RELATIONS = XML + "<Relationships xmlns=\"$RELATIONS\">" +
        "<Relationship Id=\"rId1\" Type=\"$DOCUMENT/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"

    const val WORKBOOK_RELATIONS = XML + "<Relationships xmlns=\"$RELATIONS\">" +
        "<Relationship Id=\"rId1\" Type=\"$DOCUMENT/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"$DOCUMENT/worksheet\" Target=\"worksheets/sheet2.xml\"/>" +
        "<Relationship Id=\"rId3\" Type=\"$DOCUMENT/styles\" Target=\"styles.xml\"/></Relationships>"

    fun workbook(names: SheetNames) = XML + "<workbook xmlns=\"$MAIN\" xmlns:r=\"$DOCUMENT\"><sheets>" +
        "<sheet name=\"${XlsxText.escape(names.records)}\" sheetId=\"1\" r:id=\"rId1\"/>" +
        "<sheet name=\"${XlsxText.escape(names.summary)}\" sheetId=\"2\" r:id=\"rId2\"/></sheets></workbook>"
}
