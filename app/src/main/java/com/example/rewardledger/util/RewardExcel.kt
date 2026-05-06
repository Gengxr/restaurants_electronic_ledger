package com.example.rewardledger.util

import com.example.rewardledger.data.AwardTypes
import com.example.rewardledger.data.RecordStatuses
import com.example.rewardledger.data.RewardRecord
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

object RewardExcel {
    val headers = listOf(
        "ID",
        "微信昵称",
        "奖项类型",
        "奖品内容",
        "中奖日期",
        "有效期截止日期",
        "状态",
        "核销时间",
        "备注",
        "创建时间",
        "更新时间",
    )

    fun write(records: List<RewardRecord>, outputStream: OutputStream) {
        ZipOutputStream(outputStream).use { zip ->
            zip.writeEntry("[Content_Types].xml", contentTypesXml)
            zip.writeEntry("_rels/.rels", rootRelsXml)
            zip.writeEntry("xl/workbook.xml", workbookXml)
            zip.writeEntry("xl/_rels/workbook.xml.rels", workbookRelsXml)
            zip.writeEntry("xl/styles.xml", stylesXml)
            zip.writeEntry("xl/worksheets/sheet1.xml", sheetXml(records))
        }
    }

    fun read(inputStream: InputStream): List<RewardRecord> {
        val entries = unzip(inputStream)
        val sheet = entries["xl/worksheets/sheet1.xml"]
            ?: throw IllegalArgumentException("Excel格式不正确，请选择由本App导出的备份文件。")
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let(::parseSharedStrings).orEmpty()
        val rows = parseSheet(sheet, sharedStrings)
        if (rows.isEmpty() || rows.first().take(headers.size) != headers) {
            throw IllegalArgumentException("Excel格式不正确，请选择由本App导出的备份文件。")
        }
        return rows.drop(1)
            .filter { row -> row.any { it.isNotBlank() } }
            .mapIndexed { index, row -> row.toRecord(index + 2) }
    }

    private fun List<String>.toRecord(rowNumber: Int): RewardRecord {
        fun value(index: Int): String = getOrNull(index)?.trim().orEmpty()
        fun requireText(index: Int, name: String): String =
            value(index).ifEmpty { throw IllegalArgumentException("第${rowNumber}行${name}为空。") }

        val id = requireText(0, "ID").toLongOrNull()
            ?: throw IllegalArgumentException("第${rowNumber}行ID不正确。")
        val nickname = requireText(1, "微信昵称")
        val awardType = requireText(2, "奖项类型")
        val prizeContent = requireText(3, "奖品内容")
        val winDate = DateUtils.parseDate(requireText(4, "中奖日期"))
            ?: throw IllegalArgumentException("第${rowNumber}行中奖日期不正确。")
        val expireDate = DateUtils.parseEndDate(requireText(5, "有效期截止日期"))
            ?: throw IllegalArgumentException("第${rowNumber}行有效期截止日期不正确。")
        val status = requireText(6, "状态")
        val usedAt = DateUtils.parseDateTime(value(7))
        val note = value(8).ifEmpty { null }
        val createdAt = DateUtils.parseDateTime(requireText(9, "创建时间"))
            ?: throw IllegalArgumentException("第${rowNumber}行创建时间不正确。")
        val updatedAt = DateUtils.parseDateTime(requireText(10, "更新时间"))
            ?: throw IllegalArgumentException("第${rowNumber}行更新时间不正确。")

        if (awardType !in AwardTypes.all) throw IllegalArgumentException("第${rowNumber}行奖项类型不正确。")
        if (status !in RecordStatuses.all) throw IllegalArgumentException("第${rowNumber}行状态不正确。")
        if (expireDate < winDate) throw IllegalArgumentException("第${rowNumber}行有效期不能早于中奖日期。")

        return RewardRecord(
            id = id,
            nickname = nickname,
            awardType = awardType,
            prizeContent = prizeContent,
            winDate = winDate,
            expireDate = expireDate,
            status = status,
            usedAt = usedAt,
            note = note,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun sheetXml(records: List<RewardRecord>): String {
        val rows = buildList {
            add(headers)
            records.forEach { record ->
                add(
                    listOf(
                        record.id.toString(),
                        record.nickname,
                        record.awardType,
                        record.prizeContent,
                        DateUtils.formatDate(record.winDate),
                        DateUtils.formatDate(record.expireDate),
                        record.status,
                        record.usedAt?.let(DateUtils::formatDateTime).orEmpty(),
                        record.note.orEmpty(),
                        DateUtils.formatDateTime(record.createdAt),
                        DateUtils.formatDateTime(record.updatedAt),
                    )
                )
            }
        }
        val body = rows.mapIndexed { rowIndex, row ->
            val rowNumber = rowIndex + 1
            val cells = row.mapIndexed { colIndex, value ->
                val ref = "${columnName(colIndex)}$rowNumber"
                """<c r="$ref" t="inlineStr"><is><t>${escapeXml(value)}</t></is></c>"""
            }.joinToString("")
            """<row r="$rowNumber">$cells</row>"""
        }.joinToString("")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$body</sheetData>
</worksheet>"""
    }

    private fun parseSheet(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val document = document(bytes)
        val rowNodes = document.getElementsByTagNameNS("*", "row")
        val rows = mutableMapOf<Int, MutableMap<Int, String>>()
        var maxColumn = headers.lastIndex
        for (i in 0 until rowNodes.length) {
            val rowElement = rowNodes.item(i) as Element
            val rowIndex = rowElement.getAttribute("r").toIntOrNull() ?: (i + 1)
            val cells = rowElement.getElementsByTagNameNS("*", "c")
            val values = mutableMapOf<Int, String>()
            for (j in 0 until cells.length) {
                val cell = cells.item(j) as Element
                val column = columnIndex(cell.getAttribute("r"))
                maxColumn = maxOf(maxColumn, column)
                values[column] = cellValue(cell, sharedStrings)
            }
            rows[rowIndex] = values
        }
        return rows.toSortedMap().values.map { row ->
            (0..maxColumn).map { column -> row[column].orEmpty() }
        }
    }

    private fun cellValue(cell: Element, sharedStrings: List<String>): String {
        val type = cell.getAttribute("t")
        return when (type) {
            "inlineStr" -> cell.getElementsByTagNameNS("*", "is").item(0)?.textContent.orEmpty()
            "s" -> {
                val index = cell.getElementsByTagNameNS("*", "v").item(0)?.textContent?.toIntOrNull()
                index?.let { sharedStrings.getOrNull(it) }.orEmpty()
            }
            else -> cell.getElementsByTagNameNS("*", "v").item(0)?.textContent.orEmpty()
        }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val document = document(bytes)
        val nodes = document.getElementsByTagNameNS("*", "si")
        return (0 until nodes.length).map { nodes.item(it).textContent.orEmpty() }
    }

    private fun unzip(inputStream: InputStream): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    val buffer = ByteArrayOutputStream()
                    zip.copyTo(buffer)
                    entries[entry.name] = buffer.toByteArray()
                }
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun document(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))

    private fun ZipOutputStream.writeEntry(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun columnName(index: Int): String {
        var value = index
        val chars = StringBuilder()
        do {
            chars.insert(0, 'A' + (value % 26))
            value = value / 26 - 1
        } while (value >= 0)
        return chars.toString()
    }

    private fun columnIndex(ref: String): Int {
        val letters = ref.takeWhile { it.isLetter() }
        return letters.fold(0) { acc, char -> acc * 26 + (char.uppercaseChar() - 'A' + 1) } - 1
    }

    private fun escapeXml(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private const val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private const val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="红包核销台账" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

    private const val workbookRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>
  <fills count="1"><fill><patternFill patternType="none"/></fill></fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/></cellXfs>
</styleSheet>"""
}
