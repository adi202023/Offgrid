package com.novarise.offgridstudio.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.i18n.I18n
import com.novarise.offgridstudio.i18n.digits
import com.novarise.offgridstudio.i18n.tr
import java.io.File
import java.time.LocalDate

/**
 * Turns an app's entries into files to hand on: a PDF to print or send, a spreadsheet (CSV that
 * Excel and Google Sheets open) and a one-page site that opens in any browser without internet.
 * All are made on the phone, in the app's language, and leave it only when the owner shares them.
 */
object Export {

    // ---------- what each file holds (plain text, so it can be tested off the phone) ----------

    /** A value as people read it, in the app's language: ₹१,२००, 18 दिस॰, हाँ. */
    fun cell(col: Column, value: String): String = when {
        value.isBlank() -> ""
        col.type == FieldType.CHECK -> tr(if (Values.isYes(value)) "Yes" else "No")
        col.type == FieldType.PHOTO -> tr("Photo")
        else -> digits(Values.display(col, value))
    }

    /** The entries in the order the app shows them: open ones first, then by date. */
    fun ordered(app: BuiltApp): List<Record> {
        val p = app.plan
        val date = p.dateColumn; val done = p.doneColumn
        return app.records.sortedWith(compareBy<Record>(
            { r -> done?.let { r[it.key] == "yes" } ?: false },
            { r -> date?.let { r[it.key].ifEmpty { "9999" } } ?: "" },
            { it.createdAt },
        ))
    }

    /**
     * A spreadsheet. Column names are translated; amounts stay plain numbers and dates stay
     * year-month-day, so sums and sorting work in the spreadsheet. The BOM makes Excel read Hindi and Kannada.
     */
    fun csv(app: BuiltApp): String {
        val p = app.plan
        fun q(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val sb = StringBuilder("﻿")
        sb.append(p.columns.joinToString(",") { q(tr(it.name)) }).append("\r\n")
        ordered(app).forEach { r ->
            sb.append(p.columns.joinToString(",") { c ->
                val v = r[c.key]
                q(when (c.type) {
                    FieldType.MONEY -> Values.parseMoney(v)?.let { Values.plain(it) } ?: v
                    FieldType.NUMBER -> Values.parseNumber(v)?.let { Values.plain(it) } ?: v
                    FieldType.CHECK -> if (v.isBlank()) "" else tr(if (Values.isYes(v)) "Yes" else "No")
                    FieldType.PHOTO -> if (v.isBlank()) "" else tr("Photo")
                    else -> v
                })
            }).append("\r\n")
        }
        p.column(p.totalKey)?.let { m ->
            sb.append(p.columns.joinToString(",") { c ->
                when (c.key) {
                    p.titleColumn?.key -> q(tr("Total"))
                    m.key -> Values.plain(Values.total(p, app.records))
                    else -> ""
                }
            }).append("\r\n")
        }
        return sb.toString()
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /**
     * The one-page site: one self-contained file with no links to the internet, so it opens the same
     * on any phone or computer, online or not. The price, when there is one, sits beside each item;
     * a yes/no column such as "Available" greys out what is not on offer.
     */
    fun html(app: BuiltApp, today: LocalDate = LocalDate.now()): String {
        val p = app.plan
        val lang = I18n.lang.tag
        val title = tr(p.name)
        val head = p.titleColumn
        val price = p.columns.firstOrNull { it.type == FieldType.MONEY }
        val check = p.columns.firstOrNull { it.type == FieldType.CHECK }
        val rest = p.columns.filter { it.key != head?.key && it.key != price?.key && it.key != check?.key }
        val rows = ordered(app).filter { r -> p.columns.any { r[it.key].isNotBlank() } }
        val phone = Values.parsePhone(p.sitePhone)

        val items = if (rows.isEmpty()) "<p class=\"empty\">${esc(tr("No entries yet"))}</p>" else rows.joinToString("\n") { r ->
            val off = check != null && r[check.key].isNotBlank() && !Values.isYes(r[check.key])
            // a photo stays on the phone: the page is one file to share, so it isn't carried
            val details = rest.filter { r[it.key].isNotBlank() && it.type != FieldType.PHOTO }.joinToString("") { c ->
                val v = cell(c, r[c.key])
                val link = if (c.type == FieldType.PHONE) Values.parsePhone(r[c.key])?.let { "<a href=\"tel:$it\">${esc(v)}</a>" } else null
                // a long note reads as a sentence; short values carry their column name
                if (c.type == FieldType.TEXT && r[c.key].length > 24) "<p class=\"note\">${esc(v)}</p>"
                else "<p><span>${esc(tr(c.name))}</span> ${link ?: esc(v)}</p>"
            }
            val badge = if (off) "<em>${esc(tr("Not available"))}</em>" else ""
            """<li${if (off) " class=\"off\"" else ""}><div class="top"><h2>${esc(head?.let { cell(it, r[it.key]) }.orEmpty().ifBlank { "—" })}</h2>${price?.let { "<b>${esc(cell(it, r[it.key]))}</b>" } ?: ""}</div>$details$badge</li>"""
        }
        val search = if (rows.size > 6) """<input id="q" type="search" placeholder="${esc(tr("Search"))}" oninput="f(this.value)">""" else ""
        val call = phone?.let { """<a class="call" href="tel:$it">${esc(tr("Call"))} ${esc(digits(it.substring(0, 5) + " " + it.substring(5)))}</a>""" } ?: ""
        val about = p.siteAbout.takeIf { it.isNotBlank() }?.let { "<p class=\"about\">${esc(it)}</p>" } ?: ""
        val updated = tr("Updated {}").replace("{}", digits(Values.displayDate(today.toString())))

        return """<!DOCTYPE html>
<html lang="$lang">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="generator" content="Offgrid Studio">
<title>${esc(title)}</title>
<style>
:root{--paper:#FBF7EE;--ink:#1F2A24;--soft:#5C6A62;--line:#E4DCCB;--brand:#2E6B4F;--card:#FFFFFF}
*{box-sizing:border-box}
body{margin:0;background:var(--paper);color:var(--ink);font:16px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,"Noto Sans","Noto Sans Devanagari","Noto Sans Kannada",sans-serif}
main{max-width:680px;margin:0 auto;padding:28px 18px 40px}
header{border-bottom:3px double var(--line);padding-bottom:18px;margin-bottom:18px}
h1{font-size:2rem;line-height:1.15;margin:0 0 6px;letter-spacing:-.01em}
.about{margin:0 0 12px;color:var(--soft)}
.call{display:inline-block;background:var(--brand);color:#fff;text-decoration:none;padding:10px 16px;border-radius:999px;font-weight:600}
.call:focus-visible,a:focus-visible,input:focus-visible{outline:3px solid #E0A526;outline-offset:2px}
input{width:100%;font:inherit;padding:12px 14px;border:1px solid var(--line);border-radius:12px;background:var(--card);margin-bottom:14px}
ul{list-style:none;margin:0;padding:0}
li{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:14px 16px;margin-bottom:10px}
.top{display:flex;gap:12px;align-items:baseline;justify-content:space-between}
h2{font-size:1.1rem;margin:0}
b{font-size:1.1rem;white-space:nowrap;font-variant-numeric:tabular-nums}
li p{margin:4px 0 0;color:var(--soft)}
li p span{color:var(--ink);font-weight:600;margin-right:4px}
li a{color:var(--brand)}
.note{color:var(--ink)}
li.off{opacity:.55}
em{display:inline-block;margin-top:8px;font-style:normal;font-size:.85rem;border:1px solid var(--soft);border-radius:6px;padding:1px 8px}
.empty{color:var(--soft)}
footer{margin-top:26px;color:var(--soft);font-size:.85rem}
</style>
</head>
<body>
<main>
<header>
<h1>${esc(title)}</h1>
$about$call
</header>
$search
<ul id="list">
$items
</ul>
<footer>${esc(updated)}<br>${esc(tr("Made on a phone with Offgrid Studio. Works without internet."))}</footer>
</main>
${if (search.isNotEmpty()) "<script>function f(v){v=v.toLowerCase();document.querySelectorAll('#list li').forEach(function(l){l.style.display=l.textContent.toLowerCase().indexOf(v)<0?'none':''})}</script>" else ""}
</body>
</html>
"""
    }

    // ---------- files on the phone ----------

    private fun dir(ctx: Context) = File(ctx.cacheDir, "share").apply { mkdirs() }

    /** The app's name as a file name: letters of any script, digits and dashes. */
    fun fileName(plan: AppPlan, ext: String): String {
        val base = tr(plan.name).replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), "-").trim('-').take(60).ifEmpty { "offgrid-app" }
        return "$base.$ext"
    }

    fun csvFile(ctx: Context, app: BuiltApp): File =
        File(dir(ctx), fileName(app.plan, "csv")).apply { writeText(csv(app), Charsets.UTF_8) }

    fun htmlFile(ctx: Context, app: BuiltApp): File =
        File(dir(ctx), fileName(app.plan, "html")).apply { writeText(html(app), Charsets.UTF_8) }

    /** An A4 PDF: a title, then a ruled table over as many pages as it needs, then the total. */
    fun pdfFile(ctx: Context, app: BuiltApp): File {
        val p = app.plan
        val out = File(dir(ctx), fileName(p, "pdf"))
        val doc = PdfDocument()
        val w = 595; val h = 842; val m = 40f
        val ink = Color.rgb(31, 42, 36); val soft = Color.rgb(92, 106, 98); val line = Color.rgb(228, 220, 203)
        val titleP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; color = ink; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val subP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = soft }
        val headP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = ink; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val cellP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = ink }
        val ruleP = Paint().apply { color = line; strokeWidth = 0.8f }
        val fillP = Paint().apply { color = Color.rgb(246, 241, 230) }

        val rows = ordered(app)
        val cols = p.columns
        // widths follow how much each column holds, within limits, and fill the page
        val want = cols.map { c ->
            val longest = (listOf(tr(c.name)) + rows.map { cell(c, it[c.key]) }).maxOf { cellP.measureText(it) }
            longest.coerceIn(48f, 190f)
        }
        val avail = w - 2 * m
        val scale = avail / want.sum()
        val widths = want.map { it * scale }
        val rowH = 22f

        var page: PdfDocument.Page? = null
        var y = 0f
        var n = 0
        fun drawHeader(c: android.graphics.Canvas) {
            c.drawRect(m, y, w - m, y + rowH, fillP)
            var x = m
            cols.forEachIndexed { i, col ->
                val t = TextUtils.ellipsize(tr(col.name), headP, widths[i] - 8, TextUtils.TruncateAt.END).toString()
                if (col.type == FieldType.MONEY || col.type == FieldType.NUMBER) c.drawText(t, x + widths[i] - 4 - headP.measureText(t), y + 15f, headP)
                else c.drawText(t, x + 4, y + 15f, headP)
                x += widths[i]
            }
            y += rowH
            c.drawLine(m, y, w - m, y, ruleP)
        }
        fun newPage(): android.graphics.Canvas {
            page?.let { doc.finishPage(it) }
            n++
            val pg = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create())
            page = pg
            val c = pg.canvas
            y = m
            if (n == 1) {
                c.drawText(TextUtils.ellipsize(tr(p.name), titleP, avail, TextUtils.TruncateAt.END).toString(), m, y + 18f, titleP)
                y += 30f
                val count = tr(if (rows.size == 1) "1 entry" else "{} entries").replace("{}", rows.size.toString())
                c.drawText(digits("$count   ${Values.displayDate(LocalDate.now().toString())}   Offgrid Studio"), m, y + 8f, subP)
                y += 22f
            }
            c.drawText(digits(tr("Page {}").replace("{}", n.toString())), w - m - subP.measureText(digits(tr("Page {}").replace("{}", n.toString()))), h - 20f, subP)
            drawHeader(c)
            return c
        }
        var c = newPage()
        if (rows.isEmpty()) c.drawText(tr("No entries yet"), m + 4, y + 16f, cellP)
        rows.forEach { r ->
            if (y + rowH > h - 50f) c = newPage()
            var x = m
            cols.forEachIndexed { i, col ->
                val t = TextUtils.ellipsize(cell(col, r[col.key]), cellP, widths[i] - 8, TextUtils.TruncateAt.END).toString()
                if (col.type == FieldType.MONEY || col.type == FieldType.NUMBER) c.drawText(t, x + widths[i] - 4 - cellP.measureText(t), y + 15f, cellP)
                else c.drawText(t, x + 4, y + 15f, cellP)
                x += widths[i]
            }
            y += rowH
            c.drawLine(m, y, w - m, y, ruleP)
        }
        p.column(p.totalKey)?.let { money ->
            if (y + rowH + 6 > h - 50f) c = newPage()
            y += 6f
            val label = tr("Total {}").replace("{}", tr(money.name).lowercase())
            val sum = digits(Values.rupees(Values.total(p, app.records)))
            c.drawText(label, m + 4, y + 15f, headP)
            c.drawText(sum, w - m - 4 - headP.measureText(sum), y + 15f, headP)
            c.drawLine(m, y + rowH, w - m, y + rowH, ruleP)
            c.drawLine(m, y + rowH + 2.5f, w - m, y + rowH + 2.5f, ruleP)
        }
        page?.let { doc.finishPage(it) }
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }

    // ---------- handing a file on ----------

    private fun uri(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    /** The phone's share sheet: WhatsApp, Bluetooth, Files, print, whatever the owner has. */
    fun share(ctx: Context, f: File, mime: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri(ctx, f))
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, tr("Share {}").replace("{}", title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens the page in the phone's browser, straight from the file; false if there is no browser. */
    fun open(ctx: Context, f: File, mime: String): Boolean = try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri(ctx, f), mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        true
    } catch (_: ActivityNotFoundException) { false }
}
