package com.example.service

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.ExpenseOccurrenceEntity
import com.example.data.local.ExtraExpenseEntity
import com.example.data.local.FinancialRuleSetEntity
import com.example.data.local.IncomeEntryEntity
import com.example.data.local.MonthlySnapshotEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.LocalDate
import kotlin.math.max

data class PdfReportSections(
    val includeSummaryTable: Boolean = true,
    val includeIncomeBreakdown: Boolean = true,
    val includeExpenses: Boolean = true,
    val includeSavingsCalculations: Boolean = true,
    val includeExtraExpenseCalculations: Boolean = true,
    val includeAppliedRules: Boolean = true,
    val includeCharts: Boolean = true,
    val includeComparisonAndCumulative: Boolean = true
)

data class PdfReportInput(
    val title: String,
    val periodLabel: String,
    val language: AppLanguage,
    val snapshots: List<MonthlySnapshotEntity>,
    val incomeEntries: List<IncomeEntryEntity>,
    val expenseOccurrences: List<ExpenseOccurrenceEntity>,
    val extraExpenses: List<ExtraExpenseEntity>,
    val ruleSet: FinancialRuleSetEntity?,
    val cumulativeSavingsTotal: Double,
    val walletCashBalance: Double,
    val sections: PdfReportSections = PdfReportSections()
)

object PdfReportGenerator {
    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val MARGIN_X = 36f
    private const val CONTENT_WIDTH = A4_WIDTH - 72f

    fun generatePdfFile(context: Context, input: PdfReportInput, outputFile: File): File {
        outputFile.parentFile?.mkdirs()
        val document = PdfDocument()
        try {
            val gujaratiTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.noto_sans_gujarati)
            }.getOrNull() ?: Typeface.DEFAULT

            val devanagariTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.noto_sans_devanagari)
            }.getOrNull() ?: Typeface.DEFAULT

            val latinTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
            }.getOrNull() ?: Typeface.DEFAULT

            val primaryTypeface = when (input.language) {
                AppLanguage.GUJARATI -> gujaratiTypeface
                AppLanguage.HINDI -> devanagariTypeface
                AppLanguage.ENGLISH -> latinTypeface
            }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
                textSize = 18f
                color = Color.WHITE
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = primaryTypeface
                textSize = 10.5f
                color = Color.parseColor("#E0F2F1")
            }
            val sectionHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(primaryTypeface, Typeface.BOLD)
                textSize = 12.5f
                color = Color.parseColor("#07513A")
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = primaryTypeface
                textSize = 9.5f
                color = Color.parseColor("#1E293B")
            }
            val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(primaryTypeface, Typeface.BOLD)
                textSize = 9.5f
                color = Color.parseColor("#0F172A")
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = primaryTypeface
                textSize = 8.5f
                color = Color.parseColor("#64748B")
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 0.8f
            }

            var pageNum = 1
            var currentPage = document.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
            var canvas = currentPage.canvas
            var y = 0f

        fun drawFooter(c: Canvas, pNum: Int) {
            c.drawLine(MARGIN_X, A4_HEIGHT - 36f, A4_WIDTH - MARGIN_X, A4_HEIGHT - 36f, linePaint)
            c.drawText(
                "Dhamu Budget – મારો હિસાબ | Generated: ${DateUtils.formatDisplay(LocalDate.now())}",
                MARGIN_X,
                A4_HEIGHT - 20f,
                mutedPaint
            )
            val pageLabel = "Page $pNum"
            val w = mutedPaint.measureText(pageLabel)
            c.drawText(pageLabel, A4_WIDTH - MARGIN_X - w, A4_HEIGHT - 20f, mutedPaint)
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > A4_HEIGHT - 48f) {
                drawFooter(canvas, pageNum)
                document.finishPage(currentPage)
                pageNum++
                currentPage = document.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
                canvas = currentPage.canvas
                y = 40f
            }
        }

        fun drawHeaderBanner() {
            val bgPaint = Paint().apply { color = Color.parseColor("#07513A") }
            canvas.drawRect(0f, 0f, A4_WIDTH.toFloat(), 84f, bgPaint)
            val accentPaint = Paint().apply { color = Color.parseColor("#E6A100") }
            canvas.drawRect(0f, 80f, A4_WIDTH.toFloat(), 84f, accentPaint)
            canvas.drawText("Dhamu Budget – મારો હિસાબ", MARGIN_X, 32f, titlePaint)
            canvas.drawText("${input.title} • ${input.periodLabel}", MARGIN_X, 52f, subtitlePaint)
            canvas.drawText(
                "Date: ${DateUtils.formatDisplay(LocalDate.now())} | Currency: INR (₹)",
                MARGIN_X,
                69f,
                subtitlePaint
            )
            y = 104f
        }

        fun drawSectionTitle(text: String) {
            ensureSpace(30f)
            val pillPaint = Paint().apply { color = Color.parseColor("#ECFDF5") }
            canvas.drawRoundRect(MARGIN_X, y - 13f, A4_WIDTH - MARGIN_X, y + 6f, 4f, 4f, pillPaint)
            canvas.drawText(text, MARGIN_X + 6f, y, sectionHeaderPaint)
            y += 18f
        }

        fun drawKeyValueRow(label: String, value: String, valueColor: Int = Color.parseColor("#0F172A")) {
            ensureSpace(16f)
            canvas.drawText(label, MARGIN_X + 6f, y, bodyPaint)
            val vp = Paint(bodyBoldPaint).apply { color = valueColor }
            val vw = vp.measureText(value)
            canvas.drawText(value, A4_WIDTH - MARGIN_X - 6f - vw, y, vp)
            y += 15f
        }

        drawHeaderBanner()

        val totalIncome = input.snapshots.sumOf { it.expectedIncome }
        val totalReceived = input.snapshots.sumOf { it.actualReceivedIncome }
        val totalExpenses = input.snapshots.sumOf { it.totalExpenses }
        val totalSavings = input.snapshots.sumOf { it.finalSavings }
        val totalExtraAlloc = input.snapshots.sumOf { it.allocatedExtraBudget }
        val totalExtraSpent = input.snapshots.sumOf { it.actualExtraSpending }

        // 1. Summary Table
        if (input.sections.includeSummaryTable) {
            drawSectionTitle("1. Financial Summary (નાણાકીય સારાંશ)")
            drawKeyValueRow("Total Expected Income (અપેક્ષિત આવક)", CurrencyUtils.formatRupees(totalIncome), Color.parseColor("#15803D"))
            drawKeyValueRow("Actual Received Income (મળેલ આવક)", CurrencyUtils.formatRupees(totalReceived), Color.parseColor("#15803D"))
            drawKeyValueRow("Total Expenses (કુલ જાવક)", CurrencyUtils.formatRupees(totalExpenses), Color.parseColor("#B91C1C"))
            drawKeyValueRow("Final Savings (અંતિમ બચત)", CurrencyUtils.formatRupees(totalSavings), Color.parseColor("#1D4ED8"))
            drawKeyValueRow("Allocated Extra Budget (વધતો ખર્ચ બજેટ)", CurrencyUtils.formatRupees(totalExtraAlloc), Color.parseColor("#C2410C"))
            drawKeyValueRow("Actual Extra Spending (વાસ્તવિક વધારાનો ખર્ચ)", CurrencyUtils.formatRupees(totalExtraSpent), Color.parseColor("#C2410C"))
            drawKeyValueRow("Separate Opening Cash Balance (રોકડ બેલેન્સ)", CurrencyUtils.formatRupees(input.walletCashBalance))
            if (input.sections.includeComparisonAndCumulative) {
                drawKeyValueRow("Cumulative All-Time Savings (કુલ સંચિત બચત)", CurrencyUtils.formatRupees(input.cumulativeSavingsTotal), Color.parseColor("#1D4ED8"))
            }
            y += 6f
        }

        // 2. Charts (Pie Chart + Monthly Comparison Bar Chart)
        if (input.sections.includeCharts && (totalIncome > 0.0 || input.snapshots.isNotEmpty())) {
            drawSectionTitle("2. Visual Allocation & Trends (ચાર્ટ અને તુલના)")
            ensureSpace(155f)
            val chartTop = y
            // Pie Chart on left
            val pieRect = RectF(MARGIN_X + 10f, chartTop, MARGIN_X + 120f, chartTop + 110f)
            val totalSlice = max(1.0, totalExpenses + totalSavings + totalExtraAlloc)
            val expAngle = ((totalExpenses / totalSlice) * 360.0).toFloat()
            val savAngle = ((totalSavings / totalSlice) * 360.0).toFloat()
            val extAngle = (360f - expAngle - savAngle).coerceAtLeast(0f)

            val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            slicePaint.color = Color.parseColor("#DC2626")
            canvas.drawArc(pieRect, -90f, expAngle, true, slicePaint)
            slicePaint.color = Color.parseColor("#2563EB")
            canvas.drawArc(pieRect, -90f + expAngle, savAngle, true, slicePaint)
            slicePaint.color = Color.parseColor("#EA580C")
            canvas.drawArc(pieRect, -90f + expAngle + savAngle, extAngle, true, slicePaint)

            // Legend under pie
            canvas.drawText("■ Expenses: ${CurrencyUtils.formatRupees(totalExpenses)}", MARGIN_X + 135f, chartTop + 26f, Paint(bodyPaint).apply { color = Color.parseColor("#DC2626") })
            canvas.drawText("■ Savings: ${CurrencyUtils.formatRupees(totalSavings)}", MARGIN_X + 135f, chartTop + 44f, Paint(bodyPaint).apply { color = Color.parseColor("#2563EB") })
            canvas.drawText("■ Extra Budget: ${CurrencyUtils.formatRupees(totalExtraAlloc)}", MARGIN_X + 135f, chartTop + 62f, Paint(bodyPaint).apply { color = Color.parseColor("#EA580C") })

            // Bar Chart on right for snapshots
            if (input.sections.includeComparisonAndCumulative && input.snapshots.isNotEmpty()) {
                val barStartX = MARGIN_X + 305f
                val barAreaW = 210f
                val barBaseY = chartTop + 105f
                val maxVal = max(1.0, input.snapshots.maxOf { max(it.expectedIncome, max(it.totalExpenses, it.finalSavings)) })
                canvas.drawLine(barStartX, barBaseY, barStartX + barAreaW, barBaseY, linePaint)
                val shown = input.snapshots.takeLast(4)
                val groupW = barAreaW / max(1, shown.size)
                shown.forEachIndexed { idx, snap ->
                    val gx = barStartX + idx * groupW + 6f
                    val bw = (groupW - 18f) / 3f
                    val incH = ((snap.expectedIncome / maxVal) * 85.0).toFloat()
                    val expH = ((snap.totalExpenses / maxVal) * 85.0).toFloat()
                    val savH = ((snap.finalSavings / maxVal) * 85.0).toFloat()
                    slicePaint.color = Color.parseColor("#16A34A")
                    canvas.drawRect(gx, barBaseY - incH, gx + bw, barBaseY, slicePaint)
                    slicePaint.color = Color.parseColor("#DC2626")
                    canvas.drawRect(gx + bw + 2f, barBaseY - expH, gx + 2 * bw + 2f, barBaseY, slicePaint)
                    slicePaint.color = Color.parseColor("#2563EB")
                    canvas.drawRect(gx + 2 * bw + 4f, barBaseY - savH, gx + 3 * bw + 4f, barBaseY, slicePaint)
                    canvas.drawText(snap.monthKey.takeLast(5), gx, barBaseY + 12f, mutedPaint)
                }
            }
            y = chartTop + 135f
        }

        // 3. Income Breakdown
        if (input.sections.includeIncomeBreakdown) {
            drawSectionTitle("3. Income Breakdown & Payment Dates (આવક વિગત)")
            if (input.incomeEntries.isEmpty()) {
                ensureSpace(16f)
                canvas.drawText("No income entries recorded for this period.", MARGIN_X + 6f, y, mutedPaint)
                y += 16f
            } else {
                input.incomeEntries.forEach { inc ->
                    ensureSpace(18f)
                    val dateStr = DateUtils.formatDisplay(inc.expectedDateIso)
                    val amt = if (inc.isOverride && inc.actualReceivedAmount != null) inc.actualReceivedAmount else inc.expectedAmount
                    val label = "${inc.sourceName} | Date: $dateStr | Cancel: ${inc.cancelledTiffins} | ${inc.status}"
                    canvas.drawText(label.take(64), MARGIN_X + 6f, y, bodyPaint)
                    val valStr = CurrencyUtils.formatRupees(amt)
                    val w = bodyBoldPaint.measureText(valStr)
                    canvas.drawText(valStr, A4_WIDTH - MARGIN_X - 6f - w, y, bodyBoldPaint)
                    y += 15f
                }
            }
            y += 6f
        }

        // 4. One-Time & Recurring Expenses
        if (input.sections.includeExpenses) {
            drawSectionTitle("4. One-Time & Recurring Expenses (જાવક વિગત)")
            if (input.expenseOccurrences.isEmpty()) {
                ensureSpace(16f)
                canvas.drawText("No expenses recorded for this period.", MARGIN_X + 6f, y, mutedPaint)
                y += 16f
            } else {
                val grouped = input.expenseOccurrences.groupBy { "${it.title} (${it.expenseType})" }
                grouped.forEach { (title, list) ->
                    ensureSpace(16f)
                    val sumAmt = list.filter { it.status != "CANCELLED" }.sumOf { it.amountDue }
                    val paidAmt = list.sumOf { it.amountPaid }
                    val sampleDate = DateUtils.formatDisplay(list.first().dueDateIso)
                    val info = "$title × ${list.size} (from $sampleDate) | Paid: ${CurrencyUtils.formatRupees(paidAmt)}"
                    canvas.drawText(info.take(64), MARGIN_X + 6f, y, bodyPaint)
                    val valStr = CurrencyUtils.formatRupees(sumAmt)
                    val w = bodyBoldPaint.measureText(valStr)
                    canvas.drawText(valStr, A4_WIDTH - MARGIN_X - 6f - w, y, bodyBoldPaint)
                    y += 15f
                }
            }
            y += 6f
        }

        // 5. Detailed Savings & Extra Expense Calculations
        if (input.sections.includeSavingsCalculations || input.sections.includeExtraExpenseCalculations) {
            drawSectionTitle("5. Savings & Extra Expense Breakdown (બચત અને વધતો ખર્ચ ગણતરી)")
            input.snapshots.forEach { snap ->
                ensureSpace(64f)
                canvas.drawText(
                    "${DateUtils.formatMonthTitle(snap.monthKey, input.language)} (${DateUtils.formatDisplay(snap.periodStartIso)} to ${DateUtils.formatDisplay(snap.periodEndIso)})",
                    MARGIN_X + 6f,
                    y,
                    bodyBoldPaint
                )
                y += 14f
                if (input.sections.includeSavingsCalculations) {
                    drawKeyValueRow(
                        "  Remaining: ${CurrencyUtils.formatRupees(snap.remainingBalance)} | Basic Savings: ${CurrencyUtils.formatRupees(snap.basicSavings)}",
                        "Final Savings: ${CurrencyUtils.formatRupees(snap.finalSavings)}",
                        Color.parseColor("#1D4ED8")
                    )
                    drawKeyValueRow(
                        "  Target Adj: +${CurrencyUtils.formatRupees(snap.adjustmentTransferToSavings)} | Overflow: +${CurrencyUtils.formatRupees(snap.overflowTransferToSavings)}",
                        "Rule v${snap.appliedRuleVersion}"
                    )
                }
                if (input.sections.includeExtraExpenseCalculations) {
                    val spendableLeft = (snap.freelySpendableBudget - snap.actualExtraSpending).coerceAtLeast(0.0)
                    drawKeyValueRow(
                        "  Extra Budget: ${CurrencyUtils.formatRupees(snap.allocatedExtraBudget)} | Protected: ${CurrencyUtils.formatRupees(snap.protectedReserve)}",
                        "Spendable Left: ${CurrencyUtils.formatRupees(spendableLeft)}",
                        Color.parseColor("#C2410C")
                    )
                }
                y += 4f
            }
            if (input.sections.includeExtraExpenseCalculations && input.extraExpenses.isNotEmpty()) {
                ensureSpace(20f)
                canvas.drawText("Recorded Extra Expenses:", MARGIN_X + 6f, y, bodyBoldPaint)
                y += 14f
                input.extraExpenses.forEach { ex ->
                    ensureSpace(15f)
                    canvas.drawText("• ${ex.title} (${DateUtils.formatDisplay(ex.dateIso)})", MARGIN_X + 10f, y, bodyPaint)
                    val amt = CurrencyUtils.formatRupees(ex.amount)
                    canvas.drawText(amt, A4_WIDTH - MARGIN_X - 6f - bodyBoldPaint.measureText(amt), y, bodyBoldPaint)
                    y += 14f
                }
            }
            y += 6f
        }

        // 6. Applied Financial Rules
        if (input.sections.includeAppliedRules && input.ruleSet != null) {
            val r = input.ruleSet
            drawSectionTitle("6. Applied Financial Rules (Version ${r.versionNumber})")
            drawKeyValueRow("Tiffin Price × Per Day (Max Days)", "₹${r.tiffinPrice.toInt()} × ${r.tiffinsPerDay}/day (Max ${r.maxPayableDaysPerPayment} days)")
            drawKeyValueRow("Additional Income & Payment Dates", "₹${r.additionalIncomePerPayment.toInt()} on ${r.paymentDay1}th & ${r.paymentDay2}th")
            drawKeyValueRow("Savings % / Min / Max / Rounding", "${r.savingsPercentage.toInt()}% | ₹${r.minBasicSavings.toInt()}–₹${r.maxBasicSavings.toInt()} | Nearest ₹${r.savingsRoundingMultiple.toInt()}")
            drawKeyValueRow("Target Adjustment & Protected Reserve", "Target ₹${r.savingsTargetMultiple.toInt()} (Max ₹${r.maxAdjustmentTransfer.toInt()}) | Reserve ₹${r.protectedReserve.toInt()}")
            drawKeyValueRow("Max Extra Expense Budget", CurrencyUtils.formatRupees(r.maxExtraExpenseBudget))
        }

        drawFooter(canvas, pageNum)
        document.finishPage(currentPage)

        FileOutputStream(outputFile).use { out ->
            document.writeTo(out)
        }
        return outputFile
        } catch (e: IllegalStateException) {
            writeFallbackA4Pdf(input, outputFile)
            return outputFile
        } finally {
            runCatching { document.close() }
        }
    }

    private fun writeFallbackA4Pdf(input: PdfReportInput, outputFile: File) {
        val totalIncome = input.snapshots.sumOf { it.expectedIncome }
        val totalExpenses = input.snapshots.sumOf { it.totalExpenses }
        val totalSavings = input.snapshots.sumOf { it.finalSavings }
        val totalExtra = input.snapshots.sumOf { it.allocatedExtraBudget }
        val streamContent = buildString {
            appendLine("BT")
            appendLine("/F1 14 Tf")
            appendLine("36 800 Td")
            appendLine("(Dhamu Budget - Financial Report) Tj")
            appendLine("0 -20 Td")
            appendLine("/F1 10 Tf")
            appendLine("(Period: ${input.periodLabel} | Date: ${DateUtils.formatDisplay(LocalDate.now())}) Tj")
            appendLine("0 -18 Td")
            appendLine("(Total Income: INR ${totalIncome.toInt()} | Expenses: INR ${totalExpenses.toInt()}) Tj")
            appendLine("0 -16 Td")
            appendLine("(Final Savings: INR ${totalSavings.toInt()} | Extra Budget: INR ${totalExtra.toInt()}) Tj")
            appendLine("0 -16 Td")
            appendLine("(Cumulative Savings: INR ${input.cumulativeSavingsTotal.toInt()} | Cash Balance: INR ${input.walletCashBalance.toInt()}) Tj")
            appendLine("ET")
        }
        val pdfBytes = buildString {
            appendLine("%PDF-1.4")
            appendLine("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj")
            appendLine("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj")
            appendLine("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >> endobj")
            appendLine("4 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj")
            appendLine("5 0 obj << /Length ${streamContent.length} >> stream")
            append(streamContent)
            appendLine("endstream endobj")
            appendLine("trailer << /Root 1 0 R >>")
            appendLine("%%EOF")
        }
        outputFile.writeText(pdfBytes, Charsets.UTF_8)
    }

    fun renderPdfPagesToBitmaps(file: File): List<Bitmap> {
        if (!file.exists()) return emptyList()
        val bitmaps = mutableListOf<Bitmap>()
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val maxPages = minOf(renderer.pageCount, 20)
                    for (i in 0 until maxPages) {
                        renderer.openPage(i).use { page ->
                            val w = ((page.width * 3) / 2).coerceAtLeast(1)
                            val h = ((page.height * 3) / 2).coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmaps.add(bmp)
                        }
                    }
                }
            }
        } catch (oom: OutOfMemoryError) {
            CrashLogger.recordError(null, "PdfReportGenerator", "Out of memory rendering PDF preview", oom)
        } catch (t: Throwable) {
            CrashLogger.recordError(null, "PdfReportGenerator", "Failed rendering PDF preview", t)
        }
        return bitmaps
    }

    fun savePdfToDownloads(context: Context, sourcePdf: File, displayFileName: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayFileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DhamuBudget")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(sourcePdf).use { input ->
                input.copyTo(out)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }

    fun sharePdf(context: Context, pdfFile: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Dhamu Budget Financial Report")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share PDF Report").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
        } catch (t: Throwable) {
            CrashLogger.recordError(context, "PdfReportGenerator", "Unable to share PDF", t)
        }
    }

    fun printPdf(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }
}
