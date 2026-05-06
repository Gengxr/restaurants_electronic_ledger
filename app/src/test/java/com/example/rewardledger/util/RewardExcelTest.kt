package com.example.rewardledger.util

import com.example.rewardledger.data.AwardTypes
import com.example.rewardledger.data.RecordStatuses
import com.example.rewardledger.data.RewardRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RewardExcelTest {
    @Test
    fun writeAndReadRoundTrip() {
        val record = RewardRecord(
            id = 12,
            nickname = "张三",
            awardType = AwardTypes.DAILY,
            prizeContent = "30元以内菜品",
            winDate = DateUtils.startOfDay(DateUtils.parseDate("2026-04-29")!!),
            expireDate = DateUtils.endOfDay(DateUtils.parseDate("2026-05-01")!!),
            status = RecordStatuses.USED,
            usedAt = DateUtils.parseDateTime("2026-04-30 12:30:00"),
            note = "已私聊",
            createdAt = DateUtils.parseDateTime("2026-04-29 09:00:00")!!,
            updatedAt = DateUtils.parseDateTime("2026-04-30 12:30:00")!!,
        )

        val output = ByteArrayOutputStream()
        RewardExcel.write(listOf(record), output)

        assertEquals("PK", output.toByteArray().take(2).toByteArray().decodeToString())
        val imported = RewardExcel.read(ByteArrayInputStream(output.toByteArray()))

        assertEquals(listOf(record), imported)
    }

    @Test
    fun rejectInvalidHeader() {
        val bytes = fakeWorkbook("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>错误</t></is></c></row></sheetData></worksheet>""")

        val error = try {
            RewardExcel.read(ByteArrayInputStream(bytes))
            fail("Expected invalid header to throw")
            return
        } catch (error: IllegalArgumentException) {
            error
        }

        assertEquals("Excel格式不正确，请选择由本App导出的备份文件。", error.message)
    }

    private fun fakeWorkbook(sheetXml: String): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write(sheetXml.toByteArray())
            zip.closeEntry()
        }
        return output.toByteArray()
    }
}
