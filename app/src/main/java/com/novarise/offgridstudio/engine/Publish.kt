package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.i18n.I18n
import com.novarise.offgridstudio.i18n.digits
import com.novarise.offgridstudio.i18n.tr
import com.novarise.offgridstudio.platform.Export
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Puts an app online as an https web page, with no server of our own and nothing uploaded from
 * the phone.
 *
 * One static page, the viewer (web/viewer/index.html in this project), is hosted once at
 * [VIEWER_URL]. The app packs what the owner chose to show into the part of the link after "#".
 * A browser never sends that part to any server, so the host never sees the shop's data.
 * The page unpacks it and draws the list. Sharing the link on WhatsApp or as a QR code is how it
 * is "deployed". After a change, sharing again gives the new link.
 *
 * The app itself still has no internet permission. Only the browser of whoever opens the link
 * goes online, and only to load the viewer page.
 */
object Publish {

    /** Where the viewer page is hosted. The link is this address + "#d=" + the packed page. */
    const val VIEWER_URL = "https://adi202023.github.io/Offgrid/web/viewer/"

    /** Every chat app and browser keeps a link this long whole. Longer pages keep their newest entries. */
    const val MAX_LINK = 32_000

    /** A QR code from a phone screen scans reliably up to about this many characters. */
    const val MAX_QR = 2_900

    /** PHOTO stays on the phone (the page is one link), and customers' phone numbers stay private unless ticked. */
    fun shareable(c: Column) = c.type != FieldType.PHOTO

    /** Numbers a shop keeps to itself: what it paid, what it made, what it threw away. */
    private val PRIVATE = Regex("cost|profit|loss|margin|purchase|buying|bought|wast|expense|salary|due(?! ?date| on)|udhaar|khareed|लागत|मुनाफ|ಲಾಭ")

    fun shownByDefault(c: Column) = shareable(c) && c.type != FieldType.PHONE && !PRIVATE.containsMatchIn(c.name.lowercase())

    /** The price a customer pays: a selling price or MRP before any other amount. */
    fun priceOf(cols: List<Column>): Column? {
        val money = cols.filter { it.type == FieldType.MONEY }
        return money.firstOrNull { Regex("sell|mrp|rate|price|fee|charge").containsMatchIn(it.name.lowercase()) && !PRIVATE.containsMatchIn(it.name.lowercase()) }
            ?: money.firstOrNull { it.formula == null && !PRIVATE.containsMatchIn(it.name.lowercase()) }
            ?: money.firstOrNull { it.formula == null } ?: money.firstOrNull()
    }

    data class Page(val link: String, val shown: Int, val left: Int) {
        val fitsQr get() = link.length <= MAX_QR
    }

    /** The page as the viewer reads it. Every value is already written as people read it, in the app's language. */
    fun json(app: BuiltApp, keys: Set<String>, rows: Int = Int.MAX_VALUE, today: LocalDate = LocalDate.now()): JSONObject {
        val p = app.plan
        val cols = p.columns.filter { it.key in keys && shareable(it) }
        val head = p.titleColumn?.takeIf { it in cols }
        val price = priceOf(cols)
        // only an "available / in stock" tick greys out an entry; a "Paid" or "Done" tick is just shown as Yes / No
        val check = cols.firstOrNull { it.type == FieldType.CHECK && AVAILABLE.containsMatchIn(it.name.lowercase()) }
        val all = order(app, check).filter { r -> cols.any { r[it.key].isNotBlank() } }
        val keep = newest(app, all, rows.coerceAtLeast(0))
        val list = all.filter { it.id in keep }
        val o = JSONObject()
            .put("v", 1)
            .put("l", I18n.lang.tag)
            .put("n", tr(p.name))
            .put("a", p.siteAbout.trim())
            .put("p", Values.parsePhone(p.sitePhone) ?: "")
            .put("u", tr("Updated {}").replace("{}", digits(Values.displayDate(today.toString()))))
            .put("h", JSONArray(cols.map { tr(it.name) }))
            .put("k", JSONArray(cols.map { code(it.type) }))
            .put("ti", cols.indexOf(head))
            .put("pi", cols.indexOf(price))
            .put("ci", cols.indexOf(check))
            .put("r", JSONArray().apply {
                list.forEach { r ->
                    put(JSONArray().apply {
                        cols.forEach { c ->
                            // a phone number keeps its plain digits so the page can make it a call link
                            put(if (c.type == FieldType.PHONE) Values.parsePhone(r[c.key]) ?: Export.cell(c, r[c.key]) else Export.cell(c, r[c.key]))
                        }
                        put(if (off(r, check)) 0 else 1)
                    })
                }
            })
            .put("more", all.size - list.size)
            .put("i", JSONObject()
                .put("search", tr("Search"))
                .put("call", tr("Call"))
                .put("off", tr("Not available"))
                .put("none", tr("No entries yet"))
                .put("more", tr("{} older entries are kept on the phone"))
                .put("foot", tr("Made on a phone with Offgrid Studio")))
        p.column(p.totalKey)?.takeIf { it in cols }?.let { m ->
            // the total is the register's own, every entry counted, even when only the newest fit on the page
            o.put("t", tr("Total") + " " + digits(Values.rupees(Values.total(p, app.records))))
        }
        return o
    }

    private val AVAILABLE = Regex("availab|in stock|on offer|उपलब्ध|ಲಭ್ಯ")

    private fun off(r: Record, check: Column?) = check != null && r[check.key].isNotBlank() && !Values.isYes(r[check.key])

    /**
     * The page's order: what is on offer first; then a register with dates shows its newest entry
     * first, and a list without dates keeps the order it was written in (a menu, a price list).
     */
    fun order(app: BuiltApp, check: Column?): List<Record> {
        val date = app.plan.dateColumn
        val byWhen = if (date != null) compareByDescending<Record> { it[date.key].ifEmpty { "0000" } }.thenByDescending { it.createdAt }
            else compareBy<Record> { it.createdAt }
        return app.records.sortedWith(compareBy<Record> { off(it, check) }.then(byWhen))
    }

    /** Which entries fit: the most recently dated or written. */
    private fun newest(app: BuiltApp, rows: List<Record>, n: Int): Set<String> {
        if (n >= rows.size) return rows.map { it.id }.toSet()
        val date = app.plan.dateColumn
        val recent = if (date != null) rows.sortedWith(compareByDescending<Record> { it[date.key].ifEmpty { "0000" } }.thenByDescending { it.createdAt })
            else rows.sortedByDescending { it.createdAt }
        return recent.take(n).map { it.id }.toSet()
    }

    /** The link for what the owner ticked, cut down to its newest entries when it would be too long. */
    fun page(app: BuiltApp, keys: Set<String>, today: LocalDate = LocalDate.now(), base: String = VIEWER_URL): Page {
        val total = json(app, keys, today = today).getJSONArray("r").length()
        fun linkFor(n: Int) = base + "#d=" + pack(json(app, keys, n, today).toString())
        var best = linkFor(total)
        if (best.length <= MAX_LINK) return Page(best, total, 0)
        // the longest list of newest entries that still fits
        var lo = 0; var hi = total
        best = linkFor(0)
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            val l = linkFor(mid)
            if (l.length <= MAX_LINK) { lo = mid; best = l } else hi = mid - 1
        }
        return Page(best, lo, total - lo)
    }

    fun code(t: FieldType) = when (t) {
        FieldType.MONEY -> "m"; FieldType.NUMBER -> "n"; FieldType.DATE -> "d"; FieldType.PHONE -> "p"
        FieldType.CHECK -> "c"; FieldType.CHOICE -> "o"; FieldType.PHOTO -> "i"; FieldType.TEXT -> "t"
    }

    /** Raw deflate, then base64 without padding using only characters safe in a link. */
    fun pack(text: String): String {
        val d = Deflater(Deflater.BEST_COMPRESSION, true)
        d.setInput(text.toByteArray(Charsets.UTF_8)); d.finish()
        val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    fun unpack(s: String): String {
        val inf = Inflater(true)
        inf.setInput(Base64.getUrlDecoder().decode(s))
        val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
            out.write(buf, 0, n)
        }
        inf.end()
        return out.toString(Charsets.UTF_8.name())
    }

    /** What to tick first: every column that is safe to show. */
    fun defaults(plan: AppPlan): Set<String> = plan.columns.filter(::shownByDefault).map { it.key }.toSet()
}
