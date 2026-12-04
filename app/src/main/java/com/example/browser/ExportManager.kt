package com.example.browser

import android.content.Context
import android.net.Uri
import com.example.data.model.ColumnType
import com.example.data.model.SaveColumnConfig
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object ExportManager {

    sealed interface SaveResult {
        data class Success(val replacedDuplicate: Boolean) : SaveResult
        data class Error(val message: String) : SaveResult
    }

    fun saveRecord(
        context: Context,
        fileUriString: String,
        format: String,
        separator: String,
        columns: List<SaveColumnConfig>,
        removeDuplicates: Boolean,
        cookieKeyValue: String?,
        allCookies: String
    ): SaveResult {
        if (fileUriString.isBlank()) {
            return SaveResult.Error("Configure save settings first (long-press)")
        }
        val uri = runCatching { Uri.parse(fileUriString) }.getOrNull()
            ?: return SaveResult.Error("Saved file path is invalid")

        val rowValues = columns.map { col ->
            when (col.type) {
                ColumnType.COOKIE_KEY_VALUE -> cookieKeyValue.orEmpty()
                ColumnType.ALL_COOKIES -> allCookies
                ColumnType.CUSTOM -> col.value
            }
        }

        val keyColIndex = columns.indexOfFirst { it.type == ColumnType.COOKIE_KEY_VALUE }
        val keyForDedup = if (keyColIndex >= 0 && !cookieKeyValue.isNullOrBlank()) cookieKeyValue else null

        return if (format.equals("xlsx", ignoreCase = true)) {
            saveToXlsx(context, uri, columns, rowValues, removeDuplicates, keyColIndex, keyForDedup)
        } else {
            saveToTxt(context, uri, separator, rowValues, removeDuplicates, keyColIndex, keyForDedup)
        }
    }

    private fun saveToTxt(
        context: Context,
        uri: Uri,
        separator: String,
        rowValues: List<String>,
        removeDuplicates: Boolean,
        keyColIndex: Int,
        keyForDedup: String?
    ): SaveResult {
        return runCatching {
            val existingLines = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readLines().filter { it.isNotEmpty() }
                } ?: emptyList()
            }.getOrDefault(emptyList())

            val newLine = rowValues.joinToString(separator)
            var replaced = false
            val updatedLines = existingLines.toMutableList()

            if (removeDuplicates && keyForDedup != null && keyColIndex >= 0) {
                val matchIdx = updatedLines.indexOfFirst { line ->
                    val cols = line.split(separator)
                    cols.getOrNull(keyColIndex) == keyForDedup
                }
                if (matchIdx >= 0) {
                    updatedLines[matchIdx] = newLine
                    replaced = true
                } else {
                    updatedLines.add(newLine)
                }
            } else {
                updatedLines.add(newLine)
            }

            val outputStream = context.contentResolver.openOutputStream(uri, "wt")
                ?: return SaveResult.Error("File is not accessible")
            outputStream.use { out ->
                out.write((updatedLines.joinToString("\n") + "\n").toByteArray(Charsets.UTF_8))
            }
            SaveResult.Success(replaced)
        }.getOrElse { err ->
            SaveResult.Error(err.message ?: "Couldn't write to file")
        }
    }

    private fun saveToXlsx(
        context: Context,
        uri: Uri,
        columns: List<SaveColumnConfig>,
        rowValues: List<String>,
        removeDuplicates: Boolean,
        keyColIndex: Int,
        keyForDedup: String?
    ): SaveResult {
        return runCatching {
            val existingRows = readXlsxRows(context, uri).toMutableList()
            val headerRow = columns.map { it.label }

            if (existingRows.isEmpty()) {
                existingRows.add(headerRow)
            }

            var replaced = false
            if (removeDuplicates && keyForDedup != null && keyColIndex >= 0) {
                val matchIdx = existingRows.indexOfFirst { row ->
                    row.getOrNull(keyColIndex) == keyForDedup
                }
                if (matchIdx > 0) {
                    existingRows[matchIdx] = rowValues
                    replaced = true
                } else {
                    existingRows.add(rowValues)
                }
            } else {
                existingRows.add(rowValues)
            }

            val xlsxBytes = buildMinimalXlsx(existingRows)
            val outputStream = context.contentResolver.openOutputStream(uri, "wt")
                ?: return SaveResult.Error("File is not accessible")
            outputStream.use { out ->
                out.write(xlsxBytes)
            }
            SaveResult.Success(replaced)
        }.getOrElse { err ->
            SaveResult.Error(err.message ?: "Couldn't write to xlsx file")
        }
    }

    private fun readXlsxRows(context: Context, uri: Uri): List<List<String>> {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return emptyList()
        if (bytes.isEmpty()) return emptyList()

        var sharedStringsXml = ""
        var sheetXml = ""
        ZipInputStream(bytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when (entry.name) {
                    "xl/sharedStrings.xml" -> sharedStringsXml = zis.readBytes().toString(Charsets.UTF_8)
                    "xl/worksheets/sheet1.xml" -> sheetXml = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        if (sheetXml.isBlank()) return emptyList()

        val sharedStrings = mutableListOf<String>()
        if (sharedStringsXml.isNotBlank()) {
            val tRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
            tRegex.findAll(sharedStringsXml).forEach { match ->
                sharedStrings.add(unescapeXml(match.groupValues[1]))
            }
        }

        val rows = mutableListOf<List<String>>()
        val rowRegex = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        val cellRegex = Regex("<c([^>]*)>(.*?)</c>", RegexOption.DOT_MATCHES_ALL)
        val valRegex = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL)
        val inlineRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)

        rowRegex.findAll(sheetXml).forEach { rowMatch ->
            val rowContent = rowMatch.groupValues[1]
            val cells = mutableListOf<String>()
            cellRegex.findAll(rowContent).forEach { cellMatch ->
                val attrs = cellMatch.groupValues[1]
                val body = cellMatch.groupValues[2]
                val isShared = attrs.contains("t=\"s\"")
                val vMatch = valRegex.find(body)
                val inlineMatch = inlineRegex.find(body)
                val value = when {
                    inlineMatch != null -> unescapeXml(inlineMatch.groupValues[1])
                    vMatch != null -> {
                        val raw = vMatch.groupValues[1]
                        if (isShared) {
                            val idx = raw.toIntOrNull()
                            if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else raw
                        } else {
                            unescapeXml(raw)
                        }
                    }
                    else -> ""
                }
                cells.add(value)
            }
            if (cells.isNotEmpty()) rows.add(cells)
        }
        return rows
    }

    private fun buildMinimalXlsx(rows: List<List<String>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            putEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""
            )

            putEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            putEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="BlastExport" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )

            putEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
            )

            val sheetBody = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                rows.forEachIndexed { rIdx, row ->
                    val rowNum = rIdx + 1
                    append("""<row r="$rowNum">""")
                    row.forEachIndexed { cIdx, cellValue ->
                        val colLetter = columnLetter(cIdx)
                        val ref = "$colLetter$rowNum"
                        append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(cellValue)}</t></is></c>""")
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
            putEntry("xl/worksheets/sheet1.xml", sheetBody)
        }
        return baos.toByteArray()
    }

    private fun columnLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun unescapeXml(text: String): String = text
        .replace("&apos;", "'")
        .replace("&quot;", "\"")
        .replace("&gt;", ">")
        .replace("&lt;", "<")
        .replace("&amp;", "&")
}
