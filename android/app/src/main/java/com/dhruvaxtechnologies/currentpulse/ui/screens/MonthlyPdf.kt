package com.dhruvaxtechnologies.currentpulse.ui.screens

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.data.Library
import java.io.OutputStream
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Month notes": every item of a month, grouped by subject, as an A4 PDF (made on the phone). */
object MonthlyPdf {
    private const val W = 595
    private const val H = 842
    private const val M = 40

    fun write(out: OutputStream, lib: Library, month: YearMonth, lang: String) {
        val doc = PdfDocument()
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(27, 58, 107) }
        val h2 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(27, 58, 107) }
        val h3 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = Color.rgb(40, 40, 40) }
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f; color = Color.GRAY }
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            page!!.canvas.drawText("Current Pulse · ${month.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${month.year}" +
                "   ·   page $pageNo", M.toFloat(), (H - 20).toFloat(), small)
            y = M.toFloat()
        }

        fun block(text: String, paint: TextPaint, indent: Int = 0, gapAfter: Float = 4f) {
            val width = W - 2 * M - indent
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(1f, 1.1f).build()
            if (y + layout.height > H - 50) newPage()
            val c = page!!.canvas
            c.save()
            c.translate((M + indent).toFloat(), y)
            layout.draw(c)
            c.restore()
            y += layout.height + gapAfter
        }

        newPage()
        block("Monthly notes · ${month.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${month.year}", title, gapAfter = 6f)
        block("AI-written summaries of official releases (All India Radio, RBI, UN News, Wikipedia). Always confirm with the official source. " +
              "Not affiliated with any government body.", small, gapAfter = 14f)
        val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        val days = lib.days.filter { YearMonth.from(it.localDate) == month }.sortedBy { it.date }
        val all = days.flatMap { d -> d.items.map { d to it } }
        for (cat in Catalog.categories) {
            val list = all.filter { it.second.category == cat.id }
            if (list.isEmpty()) continue
            if (y > H - 140) newPage()
            block(Catalog.catName(cat.id, lang).let { if (lang == "hi") it else it.uppercase() }, h2, gapAfter = 8f)
            for ((d, item) in list) {
                val b = item.block(lang)
                block("${d.localDate.format(fmt)} — ${b.title}", h3, gapAfter = 3f)
                b.bullets.forEach { block("•  $it", body, indent = 8, gapAfter = 2f) }
                if (b.facts.isNotEmpty()) block(b.facts.joinToString("   ") { "${it.k}: ${it.v}" }, body, indent = 8, gapAfter = 2f)
                if (b.context.isNotEmpty()) block("Background: " + b.context.joinToString(" → "), small, indent = 8, gapAfter = 2f)
                block("Source: ${item.source.name}", small, indent = 8, gapAfter = 10f)
            }
        }
        if (all.isEmpty()) block("No news saved on this phone for this month.", body)
        page?.let { doc.finishPage(it) }
        doc.writeTo(out)
        doc.close()
    }
}
