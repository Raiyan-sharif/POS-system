package com.supperpos.core.data.catalog

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

object ProductSpreadsheetCodec {

    fun parseCsv(content: String): List<List<String>> {
        val text = content.removePrefix("\uFEFF")
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                inQuotes -> {
                    val advance = consumeQuotedChar(text, i, ch, field)
                    if (advance < 0) inQuotes = false else i += advance
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> commitCsvCell(currentRow, field)
                ch == '\r' || ch == '\n' -> {
                    if (ch == '\r' && text.getOrNull(i + 1) == '\n') i++
                    commitCsvRow(currentRow, field, rows)
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            commitCsvRow(currentRow, field, rows)
        }
        return rows
    }

    private fun consumeQuotedChar(text: String, index: Int, ch: Char, field: StringBuilder): Int = if (ch == '"') {
        if (text.getOrNull(index + 1) == '"') {
            field.append('"')
            1
        } else {
            -1
        }
    } else {
        field.append(ch)
        0
    }

    private fun commitCsvCell(currentRow: MutableList<String>, field: StringBuilder) {
        currentRow += field.toString()
        field.setLength(0)
    }

    private fun commitCsvRow(currentRow: MutableList<String>, field: StringBuilder, rows: MutableList<List<String>>) {
        commitCsvCell(currentRow, field)
        if (currentRow.any { it.isNotBlank() }) {
            rows += currentRow.toList()
        }
        currentRow.clear()
    }

    fun writeCsv(rows: List<List<String>>): String = buildString {
        rows.forEachIndexed { rowIdx, row ->
            row.forEachIndexed { colIdx, cell ->
                if (colIdx > 0) append(',')
                val needsQuotes = cell.contains(',') || cell.contains('"') || cell.contains('\n') || cell.contains('\r')
                if (needsQuotes) {
                    append('"')
                    append(cell.replace("\"", "\"\""))
                    append('"')
                } else {
                    append(cell)
                }
            }
            if (rowIdx < rows.lastIndex) append('\n')
        }
    }

    fun writeXlsx(rows: List<List<String>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out, StandardCharsets.UTF_8).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
            writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zip, "xl/workbook.xml", WORKBOOK_XML)
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", buildSheetXml(rows))
        }
        return out.toByteArray()
    }

    fun parseXlsx(bytes: ByteArray): List<List<String>> {
        val entries = unzipEntries(bytes)
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let(::parseSharedStrings).orEmpty()
        val sheetBytes = entries["xl/worksheets/sheet1.xml"]
            ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") }?.value
            ?: throw IllegalArgumentException("Invalid XLSX file: missing worksheet")

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(sheetBytes))
        val rowNodes = doc.getElementsByTagName("row")
        val rows = mutableListOf<List<String>>()
        for (r in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(r) as? Element ?: continue
            val parsedRow = parseWorksheetRow(rowEl, sharedStrings)
            if (parsedRow.any { it.isNotBlank() }) {
                rows += parsedRow
            }
        }
        return rows
    }

    private fun parseWorksheetRow(rowEl: Element, sharedStrings: List<String>): List<String> {
        val cellsByCol = sortedMapOf<Int, String>()
        val cellNodes = rowEl.getElementsByTagName("c")
        for (c in 0 until cellNodes.length) {
            val cellEl = cellNodes.item(c) as? Element ?: continue
            val ref = cellEl.getAttribute("r")
            val colIdx = columnIndexFromRef(ref, fallbackIndex = c)
            val type = cellEl.getAttribute("t")
            val value = extractCellValue(cellEl, type, sharedStrings)
            cellsByCol[colIdx] = value
        }
        if (cellsByCol.isEmpty()) return emptyList()
        val maxCol = cellsByCol.lastKey()
        return List(maxCol + 1) { idx -> cellsByCol[idx].orEmpty() }
    }

    private fun extractCellValue(cellEl: Element, type: String, sharedStrings: List<String>): String = when (type) {
        "inlineStr" -> cellEl.getElementsByTagName("t").let { nodes ->
            if (nodes.length > 0) nodes.item(0).textContent.orEmpty() else ""
        }
        "s" -> {
            val idx = firstTagText(cellEl, "v").toIntOrNull() ?: -1
            sharedStrings.getOrElse(idx) { "" }
        }
        else -> firstTagText(cellEl, "v")
    }

    private fun firstTagText(parent: Element, tagName: String): String {
        val nodes = parent.getElementsByTagName(tagName)
        return if (nodes.length > 0) nodes.item(0).textContent.orEmpty() else ""
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val siNodes = doc.getElementsByTagName("si")
        return List(siNodes.length) { i ->
            val si = siNodes.item(i) as? Element
            si?.getElementsByTagName("t")?.let { tNodes ->
                buildString {
                    for (j in 0 until tNodes.length) append(tNodes.item(j).textContent.orEmpty())
                }
            }.orEmpty()
        }
    }

    private fun unzipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val map = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    map[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildSheetXml(rows: List<List<String>>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            append("""<row r="$rowNum">""")
            row.forEachIndexed { cIdx, value ->
                val ref = "${columnLetters(cIdx)}$rowNum"
                append("""<c r="$ref" t="inlineStr"><is><t xml:space="preserve">""")
                append(escapeXml(value))
                append("</t></is></c>")
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun columnLetters(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun columnIndexFromRef(ref: String, fallbackIndex: Int): Int {
        val letters = ref.takeWhile { it.isLetter() }
        if (letters.isEmpty()) return fallbackIndex
        var result = 0
        letters.uppercase().forEach { ch ->
            result = result * 26 + (ch - 'A' + 1)
        }
        return result - 1
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private const val CONTENT_TYPES_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="rels" """ +
            """ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
            """<Default Extension="xml" ContentType="application/xml"/>""" +
            """<Override PartName="/xl/workbook.xml" """ +
            """ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
            """<Override PartName="/xl/worksheets/sheet1.xml" """ +
            """ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
            """</Types>"""

    private const val ROOT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" """ +
            """Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" """ +
            """Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private const val WORKBOOK_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" """ +
            """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""" +
            """<sheets><sheet name="Products" sheetId="1" r:id="rId1"/></sheets></workbook>"""

    private const val WORKBOOK_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" """ +
            """Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" """ +
            """Target="worksheets/sheet1.xml"/>""" +
            """</Relationships>"""
}
