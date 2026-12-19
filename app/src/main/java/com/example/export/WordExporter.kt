package com.example.export

import com.example.data.TransactionType
import com.example.voice.ArabicVoiceParser
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a genuine OOXML .docx Word document with full RTL Arabic direction
 * (<w:bidi/>, <w:bidiVisual/>, <w:rtl/>), emerald header banner, summary table,
 * and bordered transaction ledger table.
 */
object WordExporter {

    fun export(report: ExportReportData, outputFile: File): File {
        outputFile.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            zip.putUtf8("[Content_Types].xml", contentTypesXml())
            zip.putUtf8("_rels/.rels", rootRelsXml())
            zip.putUtf8("word/_rels/document.xml.rels", documentRelsXml())
            zip.putUtf8("word/styles.xml", stylesXml())
            zip.putUtf8("word/document.xml", documentXml(report))
        }
        return outputFile
    }

    private fun ZipOutputStream.putUtf8(entryName: String, content: String) {
        putNextEntry(ZipEntry(entryName))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private fun documentRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>
        <w:sz w:val="22"/>
        <w:szCs w:val="22"/>
        <w:lang w:bidi="ar-SA"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
</w:styles>"""

    private fun documentXml(report: ExportReportData): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.appendLine("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")

        // Title Banner Table
        sb.appendLine(
            tableStart(listOf(9200)) +
                tableRow(
                    listOf(
                        cell(
                            paragraph(report.businessName, bold = true, size = 34, color = "FFFFFF", align = "right") +
                                paragraph("${report.title} — ${report.scopeLabel}", bold = false, size = 22, color = "DCEEE8", align = "right") +
                                paragraph(
                                    "تاريخ الإصدار: ${report.generatedAtLabel}" +
                                        if (report.customerPhone.isNotBlank()) "   |   الهاتف: ${report.customerPhone}" else "",
                                    bold = true,
                                    size = 20,
                                    color = "F5E0AE",
                                    align = "right",
                                ),
                            shading = "0F5C4D",
                            paddingV = 160,
                            paddingH = 220,
                        )
                    )
                ) +
                "</w:tbl>",
        )

        sb.appendLine(paragraph("", size = 12))

        // Summary KPI Table (3 columns RTL)
        sb.appendLine(
            tableStart(listOf(3066, 3067, 3067)) +
                tableRow(
                    listOf(
                        cell(
                            paragraph("إجمالي له (دائن)", bold = false, size = 19, color = "566561", align = "center") +
                                paragraph("${ArabicVoiceParser.formatDisplayAmount(report.totalCredit)} ${report.currency}", bold = true, size = 24, color = "0D7A62", align = "center"),
                            shading = "E3F4EE",
                            paddingV = 110,
                            paddingH = 120,
                        ),
                        cell(
                            paragraph("إجمالي عليه (مدين)", bold = false, size = 19, color = "566561", align = "center") +
                                paragraph("${ArabicVoiceParser.formatDisplayAmount(report.totalDebit)} ${report.currency}", bold = true, size = 24, color = "B83A32", align = "center"),
                            shading = "FBEAE8",
                            paddingV = 110,
                            paddingH = 120,
                        ),
                        cell(
                            paragraph("صافي الرصيد", bold = false, size = 19, color = "566561", align = "center") +
                                paragraph(
                                    report.balanceLabel,
                                    bold = true,
                                    size = 24,
                                    color = if (report.netBalance >= 0) "0D7A62" else "B83A32",
                                    align = "center",
                                ),
                            shading = "F9EED3",
                            paddingV = 110,
                            paddingH = 120,
                        ),
                    )
                ) +
                "</w:tbl>",
        )

        sb.appendLine(paragraph("", size = 14))
        sb.appendLine(paragraph("تفاصيل العمليات (${report.rows.size})", bold = true, size = 26, color = "0F5C4D", align = "right"))

        // Transactions Table
        val colWidths = if (report.includeCustomerColumn) {
            listOf(600, 1300, 1600, 2100, 1000, 1050, 1550)
        } else {
            listOf(650, 1450, 3200, 1150, 1150, 1600)
        }
        sb.appendLine(tableStart(colWidths))

        val headerTitles = if (report.includeCustomerColumn) {
            listOf("#", "التاريخ", "العميل", "العملية / الموضوع", "الحالة", "الدفع", "المبلغ")
        } else {
            listOf("#", "التاريخ", "العملية / الموضوع والملاحظات", "الحالة", "الدفع", "المبلغ")
        }
        sb.appendLine(
            tableRow(
                headerTitles.map { title ->
                    cell(
                        paragraph(title, bold = true, size = 20, color = "FFFFFF", align = "center"),
                        shading = "0F5C4D",
                        paddingV = 100,
                        paddingH = 80,
                    )
                }
            )
        )

        if (report.rows.isEmpty()) {
            sb.appendLine(
                tableRow(
                    listOf(
                        cell(
                            paragraph("لا توجد عمليات مسجلة في هذا السجل.", size = 21, color = "566561", align = "center"),
                            shading = "FFFFFF",
                            gridSpan = colWidths.size,
                            paddingV = 180,
                            paddingH = 120,
                        )
                    )
                )
            )
        } else {
            report.rows.forEachIndexed { idx, row ->
                val bg = if (idx % 2 == 1) "FAF8F4" else "FFFFFF"
                val typeColor = if (row.type == TransactionType.CREDIT) "0D7A62" else "B83A32"
                val amtStr = "${ArabicVoiceParser.formatDisplayAmount(row.amount)} ${report.currency}"
                val cells = if (report.includeCustomerColumn) {
                    listOf(
                        cell(paragraph(row.index.toString(), size = 19, color = "182220", align = "center"), shading = bg),
                        cell(paragraph(row.dateFormatted, size = 19, color = "566561", align = "center"), shading = bg),
                        cell(paragraph(row.customerName, bold = true, size = 20, color = "182220", align = "right"), shading = bg),
                        cell(
                            paragraph(row.subject, size = 20, color = "182220", align = "right") +
                                if (row.notes.isNotBlank()) paragraph(row.notes, size = 17, color = "566561", align = "right") else "",
                            shading = bg,
                        ),
                        cell(paragraph(row.type.shortLabel, bold = true, size = 20, color = typeColor, align = "center"), shading = bg),
                        cell(paragraph(row.paymentMethod.arabicLabel, size = 19, color = "182220", align = "center"), shading = bg),
                        cell(paragraph(amtStr, bold = true, size = 20, color = typeColor, align = "center"), shading = bg),
                    )
                } else {
                    listOf(
                        cell(paragraph(row.index.toString(), size = 19, color = "182220", align = "center"), shading = bg),
                        cell(paragraph(row.dateFormatted, size = 19, color = "566561", align = "center"), shading = bg),
                        cell(
                            paragraph(row.subject, size = 20, color = "182220", align = "right") +
                                if (row.notes.isNotBlank()) paragraph(row.notes, size = 17, color = "566561", align = "right") else "",
                            shading = bg,
                        ),
                        cell(paragraph(row.type.shortLabel, bold = true, size = 20, color = typeColor, align = "center"), shading = bg),
                        cell(paragraph(row.paymentMethod.arabicLabel, size = 19, color = "182220", align = "center"), shading = bg),
                        cell(paragraph(amtStr, bold = true, size = 20, color = typeColor, align = "center"), shading = bg),
                    )
                }
                sb.appendLine(tableRow(cells))
            }
        }
        sb.appendLine("</w:tbl>")

        sb.appendLine(paragraph("", size = 12))
        sb.appendLine(
            paragraph(
                "إجمالي العمليات نقداً: ${ArabicVoiceParser.formatDisplayAmount(report.totalCash)} ${report.currency}   |   إجمالي العمليات آجل: ${ArabicVoiceParser.formatDisplayAmount(report.totalDeferred)} ${report.currency}",
                bold = true,
                size = 20,
                color = "0F5C4D",
                align = "center",
            )
        )
        sb.appendLine(paragraph("تم إنشاء هذا المستند محلياً بواسطة تطبيق دفتر الصوت.", size = 18, color = "74817D", align = "center"))

        // Section properties (RTL A4)
        sb.appendLine(
            """<w:sectPr>
  <w:pgSz w:w="11906" w:h="16838"/>
  <w:pgMar w:top="720" w:right="720" w:bottom="720" w:left="720"/>
  <w:bidi/>
</w:sectPr>""",
        )
        sb.appendLine("</w:body></w:document>")
        return sb.toString()
    }

    private fun tableStart(colWidthsDxa: List<Int>): String {
        val total = colWidthsDxa.sum()
        val grid = colWidthsDxa.joinToString("") { """<w:gridCol w:w="$it"/>""" }
        return """<w:tbl>
<w:tblPr>
  <w:tblW w:w="$total" w:type="dxa"/>
  <w:bidiVisual/>
  <w:tblBorders>
    <w:top w:val="single" w:sz="4" w:space="0" w:color="CFD6D2"/>
    <w:left w:val="single" w:sz="4" w:space="0" w:color="CFD6D2"/>
    <w:bottom w:val="single" w:sz="4" w:space="0" w:color="CFD6D2"/>
    <w:right w:val="single" w:sz="4" w:space="0" w:color="CFD6D2"/>
    <w:insideH w:val="single" w:sz="4" w:space="0" w:color="CFD6D2"/>
    <w:insideV w:val="single" w:sz="4" w:space="0" w:color="CFD6D2"/>
  </w:tblBorders>
</w:tblPr>
<w:tblGrid>$grid</w:tblGrid>"""
    }

    private fun tableRow(cells: List<String>): String =
        "<w:tr>${cells.joinToString("")}</w:tr>"

    private fun cell(
        innerXml: String,
        shading: String = "FFFFFF",
        gridSpan: Int = 1,
        paddingV: Int = 80,
        paddingH: Int = 90,
    ): String {
        val spanXml = if (gridSpan > 1) """<w:gridSpan w:val="$gridSpan"/>""" else ""
        return """<w:tc><w:tcPr>$spanXml<w:shd w:val="clear" w:color="auto" w:fill="$shading"/><w:tcMar><w:top w:w="$paddingV" w:type="dxa"/><w:bottom w:w="$paddingV" w:type="dxa"/><w:left w:w="$paddingH" w:type="dxa"/><w:right w:w="$paddingH" w:type="dxa"/></w:tcMar><w:vAlign w:val="center"/></w:tcPr>$innerXml</w:tc>"""
    }

    private fun paragraph(
        text: String,
        bold: Boolean = false,
        size: Int = 22,
        color: String = "182220",
        align: String = "right",
    ): String {
        val escaped = xmlEscape(text)
        val boldXml = if (bold) "<w:b/><w:bCs/>" else ""
        return """<w:p><w:pPr><w:bidi/><w:jc w:val="$align"/><w:spacing w:after="60"/></w:pPr><w:r><w:rPr><w:rtl/>$boldXml<w:color w:val="$color"/><w:sz w:val="$size"/><w:szCs w:val="$size"/></w:rPr><w:t xml:space="preserve">$escaped</w:t></w:r></w:p>"""
    }
}
