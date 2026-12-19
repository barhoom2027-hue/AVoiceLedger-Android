package com.example.export

import com.example.data.TransactionType
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a genuine OOXML .xlsx spreadsheet (with RTL Arabic sheet view,
 * emerald header styling, colored debit/credit values, and SUM formulas)
 * using only Kotlin/Java standard ZipOutputStream — zero heavy dependencies.
 */
object ExcelExporter {

    fun export(report: ExportReportData, outputFile: File): File {
        outputFile.parentFile?.mkdirs()
        val hasSummarySheet = report.includeCustomerColumn && report.customerTotals.isNotEmpty()

        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            zip.putUtf8("[Content_Types].xml", contentTypesXml(hasSummarySheet))
            zip.putUtf8("_rels/.rels", rootRelsXml())
            zip.putUtf8("xl/workbook.xml", workbookXml(hasSummarySheet))
            zip.putUtf8("xl/_rels/workbook.xml.rels", workbookRelsXml(hasSummarySheet))
            zip.putUtf8("xl/styles.xml", stylesXml())
            zip.putUtf8("xl/worksheets/sheet1.xml", transactionsSheetXml(report))
            if (hasSummarySheet) {
                zip.putUtf8("xl/worksheets/sheet2.xml", customersSummarySheetXml(report))
            }
        }
        return outputFile
    }

    private fun ZipOutputStream.putUtf8(entryName: String, content: String) {
        putNextEntry(ZipEntry(entryName))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun contentTypesXml(hasSummarySheet: Boolean): String {
        val sheet2Override = if (hasSummarySheet) {
            """<Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
        } else ""
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  $sheet2Override
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
    }

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(hasSummarySheet: Boolean): String {
        val sheet2 = if (hasSummarySheet) {
            """<sheet name="ملخص العملاء" sheetId="2" r:id="rId3"/>"""
        } else ""
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="العمليات" sheetId="1" r:id="rId1"/>
    $sheet2
  </sheets>
</workbook>"""
    }

    private fun workbookRelsXml(hasSummarySheet: Boolean): String {
        val sheet2Rel = if (hasSummarySheet) {
            """<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>"""
        } else ""
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  $sheet2Rel
</Relationships>"""
    }

    /**
     * Cell style indices (xf):
     * 0 = Default normal bordered
     * 1 = Title banner (emerald fill, bold white 14pt)
     * 2 = Subtitle/meta (soft mint fill, bold dark green)
     * 3 = Table Header (deep emerald fill, bold white)
     * 4 = Normal text cell (bordered)
     * 5 = Credit amount/label (soft green fill, dark green bold)
     * 6 = Debit amount/label (soft red fill, crimson bold)
     * 7 = Summary total row (warm gold fill, bold dark)
     */
    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="6">
    <font><sz val="11"/><color rgb="FF182220"/><name val="Arial"/></font>
    <font><b/><sz val="14"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
    <font><b/><sz val="11"/><color rgb="FF084236"/><name val="Arial"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
    <font><b/><sz val="11"/><color rgb="FF0D7A62"/><name val="Arial"/></font>
    <font><b/><sz val="11"/><color rgb="FFB83A32"/><name val="Arial"/></font>
  </fonts>
  <fills count="7">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F5C4D"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE3F4EE"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFBEAE8"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF9EED3"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFAF8F4"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCFD6D2"/></left>
      <right style="thin"><color rgb="FFCFD6D2"/></right>
      <top style="thin"><color rgb="FFCFD6D2"/></top>
      <bottom style="thin"><color rgb="FFCFD6D2"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="8">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="0" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="4" fontId="4" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1" applyNumberFormat="1"><alignment horizontal="center" vertical="center" readingOrder="2"/></xf>
    <xf numFmtId="4" fontId="5" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1" applyNumberFormat="1"><alignment horizontal="center" vertical="center" readingOrder="2"/></xf>
    <xf numFmtId="4" fontId="2" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1" applyNumberFormat="1"><alignment horizontal="center" vertical="center" readingOrder="2"/></xf>
  </cellXfs>
</styleSheet>"""

    private fun transactionsSheetXml(report: ExportReportData): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.appendLine("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.appendLine("""  <sheetViews><sheetView workbookViewId="0" rightToLeft="1"/></sheetViews>""")
        sb.appendLine("""  <cols>""")
        sb.appendLine("""    <col min="1" max="1" width="8" customWidth="1"/>""")
        sb.appendLine("""    <col min="2" max="2" width="15" customWidth="1"/>""")
        sb.appendLine("""    <col min="3" max="3" width="22" customWidth="1"/>""")
        sb.appendLine("""    <col min="4" max="4" width="28" customWidth="1"/>""")
        sb.appendLine("""    <col min="5" max="5" width="14" customWidth="1"/>""")
        sb.appendLine("""    <col min="6" max="6" width="14" customWidth="1"/>""")
        sb.appendLine("""    <col min="7" max="7" width="16" customWidth="1"/>""")
        sb.appendLine("""    <col min="8" max="8" width="14" customWidth="1"/>""")
        sb.appendLine("""    <col min="9" max="9" width="26" customWidth="1"/>""")
        sb.appendLine("""  </cols>""")
        sb.appendLine("""  <sheetData>""")

        // Title Row 1
        sb.appendLine("""    <row r="1" ht="28" customHeight="1">${strCell("A1", "${report.businessName} — ${report.title}", 1)}</row>""")
        // Meta Row 2
        sb.appendLine("""    <row r="2" ht="22" customHeight="1">${strCell("A2", "النطاق: ${report.scopeLabel} | العملة: ${report.currency} | تاريخ الإصدار: ${report.generatedAtLabel}", 2)}</row>""")
        // Header Row 4
        val headers = listOf("#", "التاريخ", "العميل", "العملية / الموضوع", "له / عليه", "طريقة الدفع", "المبلغ (${report.currency})", "المصدر", "ملاحظات")
        sb.append("""    <row r="4" ht="24" customHeight="1">""")
        headers.forEachIndexed { i, title ->
            sb.append(strCell("${colLetter(i)}4", title, 3))
        }
        sb.appendLine("""</row>""")

        // Data rows start at row 5
        val startRow = 5
        report.rows.forEachIndexed { idx, row ->
            val r = startRow + idx
            val typeStyle = if (row.type == TransactionType.CREDIT) 5 else 6
            sb.append("""    <row r="$r" ht="20" customHeight="1">""")
            sb.append(numCell("A$r", row.index.toDouble(), 4))
            sb.append(strCell("B$r", row.dateFormatted, 4))
            sb.append(strCell("C$r", row.customerName, 4))
            sb.append(strCell("D$r", row.subject, 4))
            sb.append(strCell("E$r", row.type.shortLabel, typeStyle))
            sb.append(strCell("F$r", row.paymentMethod.arabicLabel, 4))
            sb.append(numCell("G$r", row.amount, typeStyle))
            sb.append(strCell("H$r", if (row.isVoice) "إدخال صوتي" else "إدخال يدوي", 4))
            sb.append(strCell("I$r", row.notes, 4))
            sb.appendLine("""</row>""")
        }

        val sumRow = startRow + report.rows.size + 1
        val lastDataRow = (startRow + report.rows.size - 1).coerceAtLeast(startRow)
        sb.appendLine("""    <row r="$sumRow" ht="22" customHeight="1">""" +
            strCell("D$sumRow", "إجمالي له (دائن)", 5) +
            numCell("E$sumRow", report.totalCredit, 5) +
            strCell("F$sumRow", "مجموع العمليات", 7) +
            formulaCell("G$sumRow", if (report.rows.isNotEmpty()) "SUM(G$startRow:G$lastDataRow)" else "0", report.rows.sumOf { it.amount }, 7) +
            """</row>""")
        sb.appendLine("""    <row r="${sumRow + 1}" ht="22" customHeight="1">""" +
            strCell("D${sumRow + 1}", "إجمالي عليه (مدين)", 6) +
            numCell("E${sumRow + 1}", report.totalDebit, 6) +
            strCell("F${sumRow + 1}", "صافي الرصيد", 7) +
            strCell("G${sumRow + 1}", report.balanceLabel, 7) +
            """</row>""")

        sb.appendLine("""  </sheetData>""")
        sb.appendLine("""  <mergeCells count="2"><mergeCell ref="A1:I1"/><mergeCell ref="A2:I2"/></mergeCells>""")
        sb.appendLine("""</worksheet>""")
        return sb.toString()
    }

    private fun customersSummarySheetXml(report: ExportReportData): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.appendLine("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.appendLine("""  <sheetViews><sheetView workbookViewId="0" rightToLeft="1"/></sheetViews>""")
        sb.appendLine("""  <cols>""")
        sb.appendLine("""    <col min="1" max="1" width="24" customWidth="1"/>""")
        sb.appendLine("""    <col min="2" max="2" width="16" customWidth="1"/>""")
        sb.appendLine("""    <col min="3" max="3" width="14" customWidth="1"/>""")
        sb.appendLine("""    <col min="4" max="4" width="16" customWidth="1"/>""")
        sb.appendLine("""    <col min="5" max="5" width="16" customWidth="1"/>""")
        sb.appendLine("""    <col min="6" max="6" width="18" customWidth="1"/>""")
        sb.appendLine("""  </cols>""")
        sb.appendLine("""  <sheetData>""")
        sb.appendLine("""    <row r="1" ht="26" customHeight="1">${strCell("A1", "ملخص أرصدة العملاء (${report.currency})", 1)}</row>""")
        val headers = listOf("اسم العميل", "الهاتف", "عدد العمليات", "إجمالي له", "إجمالي عليه", "صافي الرصيد")
        sb.append("""    <row r="3" ht="22" customHeight="1">""")
        headers.forEachIndexed { i, title -> sb.append(strCell("${colLetter(i)}3", title, 3)) }
        sb.appendLine("""</row>""")
        report.customerTotals.forEachIndexed { idx, cust ->
            val r = 4 + idx
            val balStyle = when {
                cust.netBalance > 0.005 -> 5
                cust.netBalance < -0.005 -> 6
                else -> 7
            }
            sb.append("""    <row r="$r" ht="20" customHeight="1">""")
            sb.append(strCell("A$r", cust.customerName, 4))
            sb.append(strCell("B$r", cust.phone, 4))
            sb.append(numCell("C$r", cust.count.toDouble(), 4))
            sb.append(numCell("D$r", cust.totalCredit, 5))
            sb.append(numCell("E$r", cust.totalDebit, 6))
            sb.append(numCell("F$r", cust.netBalance, balStyle))
            sb.appendLine("""</row>""")
        }
        sb.appendLine("""  </sheetData>""")
        sb.appendLine("""  <mergeCells count="1"><mergeCell ref="A1:F1"/></mergeCells>""")
        sb.appendLine("""</worksheet>""")
        return sb.toString()
    }

    private fun colLetter(index: Int): String = ('A' + index).toString()

    private fun strCell(ref: String, text: String, styleIndex: Int): String {
        val escaped = xmlEscape(text)
        return """<c r="$ref" s="$styleIndex" t="inlineStr"><is><t xml:space="preserve">$escaped</t></is></c>"""
    }

    private fun numCell(ref: String, value: Double, styleIndex: Int): String =
        """<c r="$ref" s="$styleIndex"><v>$value</v></c>"""

    private fun formulaCell(ref: String, formula: String, cachedValue: Double, styleIndex: Int): String =
        """<c r="$ref" s="$styleIndex"><f>$formula</f><v>$cachedValue</v></c>"""
}
