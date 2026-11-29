package com.example.tallyingregister

import com.example.tallyingregister.data.export.ReportExportData
import com.example.tallyingregister.data.export.ReportExporter
import com.example.tallyingregister.data.local.ReportSectionTotal
import com.example.tallyingregister.data.local.TallyRow
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class ReportExporterTest {
    @Test
    fun csvIncludesCountsAndEscapesNames() {
        val output = ByteArrayOutputStream()
        ReportExporter.writeCsv(testData(), output)
        val csv = output.toString(Charsets.UTF_8.name())

        assertTrue(csv.contains("\"SECTION\""))
        assertTrue(csv.contains("\"Male, \"\"FNP\"\"\""))
        assertTrue(csv.contains("\"25\""))
        assertTrue(csv.contains("\"25\""))
    }

    @Test
    fun xlsxContainsWorkbookAndWorksheetParts() {
        val output = ByteArrayOutputStream()
        ReportExporter.writeXlsx(testData(), output)
        val entries = ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            buildSet {
                while (true) add(zip.nextEntry?.name ?: break)
            }
        }

        assertTrue(entries.contains("[Content_Types].xml"))
        assertTrue(entries.contains("xl/workbook.xml"))
        assertTrue(entries.contains("xl/worksheets/sheet1.xml"))
    }

    @Test
    fun exportersLeaveDocumentStreamsOpenForTheCallerToClose() {
        val csv = CloseTrackingOutputStream()
        ReportExporter.writeCsv(testData(), csv)
        assertFalse(csv.isClosed)

        val xlsx = CloseTrackingOutputStream()
        ReportExporter.writeXlsx(testData(), xlsx)
        assertFalse(xlsx.isClosed)
    }

    private class CloseTrackingOutputStream : ByteArrayOutputStream() {
        var isClosed = false
            private set

        override fun close() {
            isClosed = true
            super.close()
        }
    }

    private fun testData() = ReportExportData(
        projectName = "Test, Report",
        frequency = "MONTHLY",
        periodKey = "2027-01",
        status = "OPEN",
        sections = listOf(ReportSectionTotal("SECTION", 0, 1, 25)),
        elements = listOf(
            TallyRow(
                id = 1,
                periodId = 1,
                elementId = 1,
                count = 25,
                sectionNameSnapshot = "SECTION",
                elementNameSnapshot = "Male, \"FNP\"",
                sectionPositionSnapshot = 0,
                elementPositionSnapshot = 0,
                sectionId = 1,
                sectionName = "SECTION",
                sectionPosition = 0,
                elementName = "Male, \"FNP\"",
                elementPosition = 0
            )
        ),
        overallTotal = 25
    )
}
