package com.example.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.TransactionType
import com.example.voice.ArabicVoiceParser
import java.io.File
import java.io.FileOutputStream

object PdfExporter {
    private const val PAGE_WIDTH = 595 // A4
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

    private val COLOR_EMERALD = Color.rgb(15, 92, 77)
    private val COLOR_EMERALD_LIGHT = Color.rgb(227, 244, 238)
    private val COLOR_GOLD = Color.rgb(194, 143, 44)
    private val COLOR_INK = Color.rgb(24, 34, 32)
    private val COLOR_MUTED = Color.rgb(86, 101, 97)
    private val COLOR_ZEBRA = Color.rgb(247, 245, 240)
    private val COLOR_BORDER = Color.rgb(207, 214, 210)
    private val COLOR_CREDIT = Color.rgb(13, 122, 98)
    private val COLOR_DEBIT = Color.rgb(184, 58, 50)

    fun export(context: Context, report: ExportReportData, outputFile: File): File {
        val baseFont = runCatching {
            ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic)
        }.getOrNull() ?: Typeface.SANS_SERIF
        val boldFont = Typeface.create(baseFont, Typeface.BOLD)

        val pdf = PdfDocument()
        val cols = if (report.includeCustomerColumn) {
            listOf(
                ColDef("المبلغ", 74f, Layout.Alignment.ALIGN_CENTER),
                ColDef("الدفع", 50f, Layout.Alignment.ALIGN_CENTER),
                ColDef("الحالة", 48f, Layout.Alignment.ALIGN_CENTER),
                ColDef("العملية / الموضوع", 132f, Layout.Alignment.ALIGN_OPPOSITE),
                ColDef("العميل", 107f, Layout.Alignment.ALIGN_OPPOSITE),
                ColDef("التاريخ", 80f, Layout.Alignment.ALIGN_CENTER),
                ColDef("#", 40f, Layout.Alignment.ALIGN_CENTER),
            )
        } else {
            listOf(
                ColDef("المبلغ", 82f, Layout.Alignment.ALIGN_CENTER),
                ColDef("الدفع", 60f, Layout.Alignment.ALIGN_CENTER),
                ColDef("الحالة", 56f, Layout.Alignment.ALIGN_CENTER),
                ColDef("العملية / الموضوع والملاحظات", 213f, Layout.Alignment.ALIGN_OPPOSITE),
                ColDef("التاريخ", 84f, Layout.Alignment.ALIGN_CENTER),
                ColDef("#", 36f, Layout.Alignment.ALIGN_CENTER),
            )
        }

        // Pre-paginate rows
        val pages = mutableListOf<List<ExportRow>>()
        if (report.rows.isEmpty()) {
            pages.add(emptyList())
        } else {
            val firstPageCap = 17
            val nextPageCap = 24
            var idx = 0
            pages.add(report.rows.subList(idx, minOf(idx + firstPageCap, report.rows.size)))
            idx += firstPageCap
            while (idx < report.rows.size) {
                pages.add(report.rows.subList(idx, minOf(idx + nextPageCap, report.rows.size)))
                idx += nextPageCap
            }
        }

        pages.forEachIndexed { pageIndex, pageRows ->
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            var y = MARGIN

            if (pageIndex == 0) {
                y = drawHeader(canvas, report, boldFont, baseFont, y)
                y = drawSummaryCards(canvas, report, boldFont, baseFont, y + 12f)
                y += 16f
            } else {
                y = drawMiniHeader(canvas, report, boldFont, baseFont, y) + 12f
            }

            // Table Header
            y = drawTableHeader(canvas, cols, boldFont, y)

            // Rows
            if (pageRows.isEmpty()) {
                val emptyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_MUTED
                    textSize = 12f
                    typeface = baseFont
                }
                drawBorderedRect(canvas, MARGIN, y, CONTENT_WIDTH, 40f, Color.WHITE, COLOR_BORDER)
                drawTextBox(canvas, "لا توجد عمليات مسجلة في هذا التقرير", MARGIN, y + 12f, CONTENT_WIDTH, emptyPaint, Layout.Alignment.ALIGN_CENTER)
            } else {
                pageRows.forEachIndexed { rowIdx, row ->
                    val rowHeight = if (row.notes.isNotBlank() && !report.includeCustomerColumn) 38f else 28f
                    val bgColor = if (rowIdx % 2 == 1) COLOR_ZEBRA else Color.WHITE
                    y = drawTableRow(canvas, row, cols, report.currency, report.includeCustomerColumn, boldFont, baseFont, y, rowHeight, bgColor)
                }
            }

            // Totals Footer on last page
            if (pageIndex == pages.lastIndex && report.rows.isNotEmpty()) {
                y += 8f
                val footerRect = RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 32f)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_EMERALD_LIGHT }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_EMERALD
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
                canvas.drawRoundRect(footerRect, 6f, 6f, bgPaint)
                canvas.drawRoundRect(footerRect, 6f, 6f, borderPaint)

                val summaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_EMERALD
                    textSize = 10.5f
                    typeface = boldFont
                }
                val text = "عدد العمليات: ${report.rows.size}   |   نقداً: ${ArabicVoiceParser.formatDisplayAmount(report.totalCash)} ${report.currency}   |   آجل: ${ArabicVoiceParser.formatDisplayAmount(report.totalDeferred)} ${report.currency}   |   الصافي: ${report.balanceLabel}"
                drawTextBox(canvas, text, MARGIN + 8f, y + 9f, CONTENT_WIDTH - 16f, summaryPaint, Layout.Alignment.ALIGN_CENTER)
            }

            // Page Footer
            drawPageFooter(canvas, pageIndex + 1, pages.size, baseFont)
            pdf.finishPage(page)
        }

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { fos ->
            pdf.writeTo(fos)
        }
        pdf.close()
        return outputFile
    }

    private data class ColDef(val title: String, val width: Float, val align: Layout.Alignment)

    private fun drawHeader(
        canvas: Canvas,
        report: ExportReportData,
        boldFont: Typeface,
        baseFont: Typeface,
        startY: Float,
    ): Float {
        val headerH = 88f
        val rect = RectF(MARGIN, startY, MARGIN + CONTENT_WIDTH, startY + headerH)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_EMERALD }
        canvas.drawRoundRect(rect, 10f, 10f, bgPaint)

        // Brass gold accent bar at bottom of header
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GOLD }
        canvas.drawRect(MARGIN + 10f, startY + headerH - 4f, MARGIN + CONTENT_WIDTH - 10f, startY + headerH, goldPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 19f
            typeface = boldFont
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 238, 232)
            textSize = 11f
            typeface = baseFont
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 224, 174)
            textSize = 10f
            typeface = boldFont
        }

        drawTextBox(canvas, report.businessName, MARGIN + 16f, startY + 14f, CONTENT_WIDTH - 32f, titlePaint, Layout.Alignment.ALIGN_OPPOSITE)
        drawTextBox(canvas, "${report.title} — ${report.scopeLabel}", MARGIN + 16f, startY + 42f, CONTENT_WIDTH - 32f, subPaint, Layout.Alignment.ALIGN_OPPOSITE)
        val metaLine = buildString {
            append("تاريخ الإصدار: ${report.generatedAtLabel}")
            if (report.customerPhone.isNotBlank()) {
                append("   |   الهاتف: ${report.customerPhone}")
            }
        }
        drawTextBox(canvas, metaLine, MARGIN + 16f, startY + 62f, CONTENT_WIDTH - 32f, metaPaint, Layout.Alignment.ALIGN_OPPOSITE)
        return startY + headerH
    }

    private fun drawMiniHeader(
        canvas: Canvas,
        report: ExportReportData,
        boldFont: Typeface,
        baseFont: Typeface,
        startY: Float,
    ): Float {
        val h = 34f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_EMERALD }
        canvas.drawRoundRect(RectF(MARGIN, startY, MARGIN + CONTENT_WIDTH, startY + h), 6f, 6f, bgPaint)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
            typeface = boldFont
        }
        drawTextBox(canvas, "${report.businessName} — ${report.title} (${report.scopeLabel})", MARGIN + 12f, startY + 10f, CONTENT_WIDTH - 24f, paint, Layout.Alignment.ALIGN_OPPOSITE)
        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 238, 232)
            textSize = 9.5f
            typeface = baseFont
        }
        drawTextBox(canvas, report.generatedAtLabel, MARGIN + 12f, startY + 11f, CONTENT_WIDTH - 24f, datePaint, Layout.Alignment.ALIGN_NORMAL)
        return startY + h
    }

    private fun drawSummaryCards(
        canvas: Canvas,
        report: ExportReportData,
        boldFont: Typeface,
        baseFont: Typeface,
        startY: Float,
    ): Float {
        val cardGap = 10f
        val cardW = (CONTENT_WIDTH - cardGap * 2) / 3f
        val cardH = 58f

        val cards = listOf(
            Triple("صافي الرصيد", report.balanceLabel, if (report.netBalance >= 0) COLOR_CREDIT else COLOR_DEBIT),
            Triple("إجمالي عليه (مدين)", "${ArabicVoiceParser.formatDisplayAmount(report.totalDebit)} ${report.currency}", COLOR_DEBIT),
            Triple("إجمالي له (دائن)", "${ArabicVoiceParser.formatDisplayAmount(report.totalCredit)} ${report.currency}", COLOR_CREDIT),
        )

        cards.forEachIndexed { idx, (label, value, accent) ->
            val left = MARGIN + idx * (cardW + cardGap)
            val rect = RectF(left, startY, left + cardW, startY + cardH)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }
            val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
            canvas.drawRoundRect(rect, 8f, 8f, bg)
            canvas.drawRoundRect(rect, 8f, 8f, border)
            canvas.drawRoundRect(RectF(left + 8f, startY, left + cardW - 8f, startY + 3.5f), 2f, 2f, bar)

            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 9.5f
                typeface = baseFont
            }
            val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                textSize = 12f
                typeface = boldFont
            }
            drawTextBox(canvas, label, left + 8f, startY + 12f, cardW - 16f, labelPaint, Layout.Alignment.ALIGN_CENTER)
            drawTextBox(canvas, value, left + 6f, startY + 30f, cardW - 12f, valPaint, Layout.Alignment.ALIGN_CENTER)
        }
        return startY + cardH
    }

    private fun drawTableHeader(
        canvas: Canvas,
        cols: List<ColDef>,
        boldFont: Typeface,
        startY: Float,
    ): Float {
        val h = 28f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_EMERALD }
        canvas.drawRect(MARGIN, startY, MARGIN + CONTENT_WIDTH, startY + h, bgPaint)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = boldFont
        }
        var x = MARGIN
        cols.forEach { col ->
            drawTextBox(canvas, col.title, x + 4f, startY + 7f, col.width - 8f, textPaint, Layout.Alignment.ALIGN_CENTER)
            x += col.width
        }
        return startY + h
    }

    private fun drawTableRow(
        canvas: Canvas,
        row: ExportRow,
        cols: List<ColDef>,
        currency: String,
        includeCustomer: Boolean,
        boldFont: Typeface,
        baseFont: Typeface,
        startY: Float,
        height: Float,
        bgColor: Int,
    ): Float {
        drawBorderedRect(canvas, MARGIN, startY, CONTENT_WIDTH, height, bgColor, COLOR_BORDER)

        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 9f
            typeface = baseFont
        }
        val typeColor = if (row.type == TransactionType.CREDIT) COLOR_CREDIT else COLOR_DEBIT
        val accentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = typeColor
            textSize = 9.2f
            typeface = boldFont
        }

        val values = if (includeCustomer) {
            listOf(
                "${ArabicVoiceParser.formatDisplayAmount(row.amount)} $currency",
                row.paymentMethod.arabicLabel,
                row.type.shortLabel,
                row.subject.take(28),
                row.customerName.take(22),
                row.dateFormatted,
                row.index.toString(),
            )
        } else {
            val subjectWithNote = if (row.notes.isNotBlank()) "${row.subject}\n${row.notes.take(40)}" else row.subject.take(42)
            listOf(
                "${ArabicVoiceParser.formatDisplayAmount(row.amount)} $currency",
                row.paymentMethod.arabicLabel,
                row.type.shortLabel,
                subjectWithNote,
                row.dateFormatted,
                row.index.toString(),
            )
        }

        var x = MARGIN
        cols.forEachIndexed { idx, col ->
            val paint = if (idx == 0 || idx == 2) accentPaint else cellPaint
            val textY = if (idx == 3 && !includeCustomer && row.notes.isNotBlank()) startY + 6f else startY + (height - 14f) / 2f
            drawTextBox(canvas, values[idx], x + 4f, textY, col.width - 8f, paint, col.align)
            x += col.width
            if (idx < cols.lastIndex) {
                val linePaint = Paint().apply {
                    color = COLOR_BORDER
                    strokeWidth = 0.5f
                }
                canvas.drawLine(x, startY, x, startY + height, linePaint)
            }
        }
        return startY + height
    }

    private fun drawBorderedRect(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        fillColor: Int,
        strokeColor: Int,
    ) {
        val fill = Paint().apply { color = fillColor }
        val stroke = Paint().apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
        }
        canvas.drawRect(x, y, x + w, y + h, fill)
        canvas.drawRect(x, y, x + w, y + h, stroke)
    }

    private fun drawPageFooter(canvas: Canvas, pageNum: Int, totalPages: Int, baseFont: Typeface) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8.5f
            typeface = baseFont
        }
        val lineY = PAGE_HEIGHT - 36f
        canvas.drawLine(MARGIN, lineY, MARGIN + CONTENT_WIDTH, lineY, Paint().apply {
            color = COLOR_BORDER
            strokeWidth = 0.6f
        })
        drawTextBox(canvas, "دفتر الصوت — سجل محلي محفوظ على الجهاز", MARGIN, lineY + 8f, CONTENT_WIDTH, paint, Layout.Alignment.ALIGN_OPPOSITE)
        drawTextBox(canvas, "صفحة $pageNum من $totalPages", MARGIN, lineY + 8f, CONTENT_WIDTH, paint, Layout.Alignment.ALIGN_NORMAL)
    }

    private fun drawTextBox(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        paint: TextPaint,
        alignment: Layout.Alignment,
    ) {
        val safeWidth = width.toInt().coerceAtLeast(10)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(alignment)
            .setIncludePad(false)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
