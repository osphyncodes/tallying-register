package com.example.tallyingregister.data.export

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.tallyingregister.data.local.ReportSectionTotal
import com.example.tallyingregister.data.local.TallyRow
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ReportExportData(
    val projectName: String,
    val frequency: String,
    val periodKey: String,
    val status: String,
    val sections: List<ReportSectionTotal>,
    val elements: List<TallyRow>,
    val overallTotal: Long,
    val generatedAt: Long = System.currentTimeMillis()
)

object ReportExporter {
    fun writeCsv(data: ReportExportData, output: OutputStream) {
        val generated = formattedDate(data.generatedAt)
        output.write(0xEF)
        output.write(0xBB)
        output.write(0xBF)
        val writer = OutputStreamWriter(output, StandardCharsets.UTF_8)
        writer.appendLine(listOf(
            "Record type", "Application", "Project", "Frequency", "Period", "Status",
            "Section", "Element", "Count", "Section total", "Overall tally sum", "Generated"
        ).joinToString(",") { csv(it) })
        data.sections.forEach { section ->
            val rows = data.elements.filter {
                it.sectionNameSnapshot == section.sectionName &&
                    it.sectionPositionSnapshot == section.sectionPosition
            }
            rows.forEach { element ->
                writer.appendLine(listOf(
                    "ELEMENT", "Tally Register", data.projectName, data.frequency,
                    data.periodKey, data.status, section.sectionName,
                    element.elementNameSnapshot, element.count.toString(),
                    section.total.toString(), data.overallTotal.toString(), generated
                ).joinToString(",") { csv(it) })
            }
        }
        writer.flush()
    }

    fun writeXlsx(data: ReportExportData, output: OutputStream) {
        val rows = mutableListOf<List<String>>()
        rows += listOf(
            "Record type", "Application", "Project", "Frequency", "Period", "Status",
            "Section", "Element", "Count", "Section total", "Overall tally sum", "Generated"
        )
        val generated = formattedDate(data.generatedAt)
        data.sections.forEach { section ->
            data.elements.filter {
                it.sectionNameSnapshot == section.sectionName &&
                    it.sectionPositionSnapshot == section.sectionPosition
            }.forEach { element ->
                rows += listOf(
                    "ELEMENT", "Tally Register", data.projectName, data.frequency,
                    data.periodKey, data.status, section.sectionName,
                    element.elementNameSnapshot, element.count.toString(),
                    section.total.toString(), data.overallTotal.toString(), generated
                )
            }
        }
        val worksheet = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { index, row ->
                val rowNumber = index + 1
                append("""<row r="$rowNumber">""")
                row.forEachIndexed { column, value ->
                    val cell = "${columnName(column + 1)}$rowNumber"
                    if (index > 0 && column in 8..10) {
                        append("""<c r="$cell"><v>${value.toLongOrNull() ?: 0}</v></c>""")
                    } else {
                        append("""<c r="$cell" t="inlineStr"><is><t xml:space="preserve">${xml(value)}</t></is></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        val zip = ZipOutputStream(output)
        zip.addText(
            "[Content_Types].xml",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>"""
        )
        zip.addText(
            "_rels/.rels",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
        )
        zip.addText(
            "xl/workbook.xml",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Report" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        )
        zip.addText(
            "xl/_rels/workbook.xml.rels",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""
        )
        zip.addText("xl/worksheets/sheet1.xml", worksheet)
        zip.finish()
        zip.flush()
    }

    fun writePdf(data: ReportExportData, output: OutputStream) {
        val document = PdfDocument()
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
        val pageWidth = 595
        val pageHeight = 842
        val left = 42f
        val lineHeight = 18f
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun finishCurrentPage() {
            page?.let {
                document.finishPage(it)
                page = null
            }
        }

        fun newPage() {
            finishCurrentPage()
            pageNumber++
            page = document.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            )
            y = 48f
            val canvas = page!!.canvas
            canvas.drawText(data.projectName, left, y, titlePaint)
            y += 24f
            canvas.drawText("Tally Register · ${data.frequency} · ${data.periodKey} · ${data.status}", left, y, bodyPaint)
            y += 18f
            canvas.drawText("Generated: ${formattedDate(data.generatedAt)}", left, y, bodyPaint)
            y += 24f
        }

        fun drawLine(text: String, paint: Paint = bodyPaint, indent: Float = 0f) {
            if (page == null || y > pageHeight - 55f) newPage()
            page!!.canvas.drawText(text.take(100), left + indent, y, paint)
            y += lineHeight
        }

        try {
            newPage()
            data.sections.forEach { section ->
                drawLine(section.sectionName, sectionPaint)
                data.elements.filter {
                    it.sectionNameSnapshot == section.sectionName &&
                        it.sectionPositionSnapshot == section.sectionPosition
                }.forEach { element ->
                    drawLine("${element.elementNameSnapshot}: ${element.count}", indent = 14f)
                }
                drawLine("Section total: ${section.total}", sectionPaint, 14f)
                y += 6f
            }
            y += 4f
            drawLine("Overall tally sum: ${data.overallTotal}", titlePaint)
            drawLine(
                "The overall sum combines report sections and does not represent a unique-person count.",
                bodyPaint
            )
            finishCurrentPage()
            document.writeTo(output)
        } finally {
            finishCurrentPage()
            document.close()
        }
    }

    private fun formattedDate(timestamp: Long): String =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(timestamp))

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""

    private fun xml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun columnName(value: Int): String {
        var number = value
        val result = StringBuilder()
        while (number > 0) {
            val remainder = (number - 1) % 26
            result.insert(0, ('A'.code + remainder).toChar())
            number = (number - 1) / 26
        }
        return result.toString()
    }

    private fun ZipOutputStream.addText(path: String, text: String) {
        putNextEntry(ZipEntry(path))
        write(text.toByteArray(StandardCharsets.UTF_8))
        closeEntry()
    }
}
