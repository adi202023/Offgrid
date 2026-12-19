package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Keeps a stock app's counts true from a photo: a supplier's bill, a handwritten stock sheet or a list of what sold.
 * The words the on-device reader found become lines of "item and how many"; each line is matched to an item
 * already in the app (spelling slips allowed) or becomes a new item; the person checks the list and it is applied.
 */
object StockSync {

    enum class Mode {
        /** New goods came: the bill's quantities are added to the stock. */
        ADD,
        /** The shelf was counted: what is left becomes exactly the counted number. */
        SET,
        /** A list of what sold: added to Sold, or taken off the stock when there is no Sold column. */
        SOLD,
    }

    /** The columns a stock update works on. */
    data class Target(
        val item: Column,
        val count: Column,
        /** A worked-out column that says what is left ("stock - sold"); a count makes it come out right. */
        val remaining: Column?,
        val sold: Column?,
        val price: Column?,
        val date: Column?,
    )

    /** One line read from the page. */
    data class Line(val name: String, val qty: Double, val price: Double? = null, val raw: String = "")

    /** What will happen to one item; [include] is the person's tick on the review list. */
    data class Change(
        val line: Line,
        val record: Record?,
        val column: Column?,
        val before: Double?,
        val after: Double,
        val include: Boolean = true,
        val score: Double = 0.0,
    ) {
        val isNew get() = record == null
    }

    private val COUNT_WORDS = listOf("stock", "in stock", "made", "baked", "cooked", "produced", "quantity", "qty", "count", "pieces", "pcs", "units",
        "available", "opening", "received", "bought", "purchased", "packets", "boxes", "bags", "kg", "litres", "liters", "dozen", "स्टॉक", "मात्रा", "ಸ್ಟಾಕ್", "ಪ್ರಮಾಣ")
    private val SOLD_WORDS = listOf("sold", "sales", "sale", "बिका", "बिक्री", "ಮಾರಾಟ")
    private val NOT_COUNT = listOf("reorder", "minimum", "min ", "wasted", "waste", "damaged", "returned", "sold", "sales", "price", "rate", "%")
    private val REMAINING_WORDS = listOf("remaining", "left", "balance", "in hand", "closing", "available", "बचा", "ಉಳಿದ")

    private fun named(c: Column, words: List<String>) = c.name.lowercase(Locale.ROOT).let { n -> words.any { w -> n == w || n.contains(w) } }

    /** The columns to update, or null when this app does not keep counts of things. */
    fun target(plan: AppPlan): Target? {
        if (plan.isTool || plan.kind == AppPlan.KIND_QUIZ || plan.kind == AppPlan.KIND_CHECKLIST) return null
        val item = plan.columns.firstOrNull { it.type == FieldType.TEXT && it.formula == null } ?: return null
        val numbers = plan.columns.filter { it.type == FieldType.NUMBER && it.formula == null }
        // only a column named like a count of things: "Days present" or "Marks" is not stock
        val count = numbers.firstOrNull { named(it, COUNT_WORDS) && !named(it, NOT_COUNT) } ?: return null
        val remaining = plan.columns.firstOrNull { c -> c.formula != null && c.type == FieldType.NUMBER && Regex("\\b${Regex.escape(count.key)}\\b").containsMatchIn(c.formula!!) }
        val sold = numbers.firstOrNull { it !== count && named(it, SOLD_WORDS) }
        val moneyIn = plan.columns.filter { it.type == FieldType.MONEY && it.formula == null }
        val price = moneyIn.firstOrNull { named(it, listOf("cost", "purchase", "buying", "rate")) } ?: moneyIn.firstOrNull { named(it, listOf("price", "mrp")) }
        return Target(item, count, remaining, sold, price, plan.columns.firstOrNull { it.type == FieldType.DATE })
    }

    // ---------- reading the page ----------

    /** Groups the reader's words into lines, top to bottom, each read left to right. */
    fun linesOf(words: List<OcrWord>): List<String> {
        if (words.isEmpty()) return emptyList()
        val h = words.map { it.h }.sorted()[words.size / 2].coerceAtLeast(1f)
        val rows = mutableListOf<MutableList<OcrWord>>()
        for (w in words.sortedBy { it.cy }) {
            val row = rows.lastOrNull()
            if (row != null && abs(row.map { it.cy }.average().toFloat() - w.cy) < h * 0.6f) row += w else rows += mutableListOf(w)
        }
        return rows.map { r -> r.sortedBy { it.left }.joinToString(" ") { it.text } }
    }

    private val SKIP = Regex("(?i)\\b(total|sub ?total|grand|net amount|amount due|gst|cgst|sgst|igst|tax|discount|round(?:ed)? ?off|invoice|bill no|bill|receipt|gstin|phone|mobile|ph\\.?|date|time|thank|thanks|visit again|cash|change|balance|upi|paid|signature|address|qty|quantity|rate|amount|s\\.?\\s?no|sr\\.?\\s?no|item name|particulars|description)\\b|कुल|योग|जीएसटी|ಒಟ್ಟು")
    private val UNIT = "(?:kgs?|kilo|g|gm|gms|grams?|l|ltr|ltrs|litres?|liters?|ml|pcs|pc|pieces?|nos?|no\\.|dz|dozen|pkts?|packets?|box(?:es)?|bags?|bottles?|units?|x)"
    private val NUM = Regex("(?<![\\p{L}\\d])(?:₹|rs\\.?|inr)?\\s*(\\d{1,6}(?:[.,]\\d{1,2})?)\\s*($UNIT)?(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)

    /** "Bread 12 x 20 = 240", "2. Milk - 5 ltr", "Sugar 5kg 45 225": the item, how many and, when it can be told, the price of one. */
    fun parseLine(rawLine: String): Line? {
        val t = Values.normaliseDigits(rawLine).replace('|', ' ').replace(Regex("\\s+"), " ").trim()
        if (t.length < 2) return null
        // the serial number in front: "1.", "2)", "3 -"
        val body = t.replace(Regex("^\\s*\\d{1,3}\\s*[.)\\-:]\\s*(?=\\p{L})"), "")
        val nums = NUM.findAll(body).map { m -> m.groupValues[1].replace(',', '.').toDouble() to m }.toList()
        val name = NUM.replace(body, " ").replace(Regex("[₹=*@:;#+/\\\\_~()\\[\\]{}\"'.,-]"), " ").replace(Regex("\\s+"), " ").trim()
            .split(" ").filter { w -> !Regex("(?i)^(?:kgs?|gms?|grams?|ltrs?|litres?|liters?|ml|pcs|nos|dz|dozen|pkts?)$").matches(w) && w.lowercase(Locale.ROOT) !in setOf("rs", "inr", "each", "per", "at", "nos") }.joinToString(" ")
        if (name.count { it.isLetter() } < 2 || nums.isEmpty()) return null
        if (SKIP.containsMatchIn(name) && name.split(" ").size <= 3) return null
        val v = nums.map { it.first }
        var qty = v[0]
        var price: Double? = null
        if (v.size >= 3) {
            // quantity × rate = amount, in either order
            val a = v[0]; val b = v[1]; val c = v[2]
            if (c > 0 && abs(a * b - c) <= max(1.0, c * 0.02)) {
                if (a == Math.floor(a) || b != Math.floor(b)) { qty = a; price = b } else { qty = b; price = a }
            }
        } else if (v.size == 2) {
            val second = nums[1].second.value.lowercase(Locale.ROOT)
            if (second.contains("₹") || second.startsWith("rs") || body.contains("@")) price = v[1]
        }
        if (qty <= 0 || qty >= 100_000) return null
        return Line(tidyName(name), qty, price, rawLine)
    }

    private fun tidyName(n: String) = n.split(" ").joinToString(" ") { w ->
        if (w.any { it.isLetter() && it.code < 128 } && w == w.uppercase(Locale.ROOT) && w.length > 3) w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        else w.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }

    /** All the lines of a page or a typed list, with the same item said twice added up. */
    fun parse(lines: List<String>): List<Line> {
        val out = LinkedHashMap<String, Line>()
        lines.flatMap { it.split('\n') }.mapNotNull { parseLine(it) }.forEach { l ->
            val k = key(l.name)
            out[k] = out[k]?.let { it.copy(qty = it.qty + l.qty, price = it.price ?: l.price) } ?: l
        }
        return out.values.toList()
    }

    // ---------- matching ----------

    fun key(name: String): String {
        val w = Values.normaliseDigits(name).lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{M}\\d ]"), " ").trim().split(Regex("\\s+"))
        return w.joinToString(" ") { x -> if (x.length > 3 && x.endsWith("es") && !x.endsWith("ses")) x.dropLast(2) else if (x.length > 2 && x.endsWith("s") && !x.endsWith("ss")) x.dropLast(1) else x }
    }

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    /** How alike two item names are, 0 to 1. "Parle G" and "parle-g biscuit" are alike; "Milk" and "Silk" are not. */
    fun likeness(a: String, b: String): Double {
        val x = key(a); val y = key(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        val xs = x.replace(" ", ""); val ys = y.replace(" ", "")
        if (xs == ys) return 0.98
        val shortWords = minOf(xs.length, ys.length) <= 4
        val wx = x.split(" ").toSet(); val wy = y.split(" ").toSet()
        // all the words of the shorter name are in the longer one: "parle g" in "parle g biscuit"
        if (wx.containsAll(wy) || wy.containsAll(wx)) return if (minOf(wx.size, wy.size) >= 1 && minOf(xs.length, ys.length) >= 3) 0.9 else 0.6
        val sim = 1.0 - lev(xs, ys).toDouble() / max(xs.length, ys.length)
        // short names need to be spelled nearly right: one letter makes Milk into Silk
        return if (shortWords && lev(xs, ys) > 0 && xs.first() != ys.first()) sim * 0.7 else sim
    }

    const val MATCH_AT = 0.78

    private fun num(r: Record, c: Column?) = c?.let { Values.parseNumber(r[it.key]) }

    /** What the lines will do to the app's entries in this mode. Each entry is matched to one line at most. */
    fun plan(app: BuiltApp, lines: List<Line>, mode: Mode): List<Change> {
        val t = target(app.plan) ?: return emptyList()
        // by position, so two equal lines (two pages) are still two lines, each matched to its own entry
        val pairs = lines.indices.flatMap { li -> app.records.map { r -> Triple(li, r, likeness(lines[li].name, r[t.item.key])) } }
            .filter { it.third >= MATCH_AT }.sortedByDescending { it.third }
        val usedRec = HashSet<String>()
        val matched = HashMap<Int, Pair<Record, Double>>()
        for ((li, r, s) in pairs) if (li !in matched && r.id !in usedRec) { matched[li] = r to s; usedRec += r.id }
        return lines.mapIndexed { li, l ->
            val m = matched[li]
            if (m == null) {
                // something sold that is not in the list cannot be counted: a new entry would start below nothing
                if (mode == Mode.SOLD) Change(l, null, null, null, l.qty, include = false)
                else Change(l, null, t.count, null, l.qty)
            } else {
                val (r, s) = m
                val cur = num(r, t.count) ?: 0.0
                when (mode) {
                    Mode.ADD -> Change(l, r, t.count, cur, cur + l.qty, score = s)
                    Mode.SET -> {
                        // what is left must come out as the counted number: move the stock by the difference
                        val left = t.remaining?.let { rc -> Formula.eval(rc.formula!!, filled(app.plan, r.values)) } ?: cur
                        Change(l, r, t.count, cur, max(0.0, cur + (l.qty - left)), score = s)
                    }
                    Mode.SOLD -> if (t.sold != null) {
                        val before = num(r, t.sold) ?: 0.0
                        Change(l, r, t.sold, before, before + l.qty, score = s)
                    } else Change(l, r, t.count, cur, max(0.0, cur - l.qty), score = s)
                }
            }
        }
    }

    /** Blank number boxes count as 0 in a worked-out column, as they do on paper. */
    private fun filled(plan: AppPlan, v: Map<String, String>): Map<String, String> =
        v + plan.columns.filter { (it.type == FieldType.NUMBER || it.type == FieldType.MONEY) && it.formula == null && v[it.key].isNullOrBlank() }.associate { it.key to "0" }

    /** The entries after the ticked changes: counts moved, new items added with today's date. Untouched entries stay as they are. */
    fun apply(app: BuiltApp, changes: List<Change>, today: LocalDate = LocalDate.now(), now: Long = System.currentTimeMillis()): List<Record> {
        val t = target(app.plan) ?: return app.records
        val chosen = changes.filter { it.include && it.column != null }
        val byRecord = chosen.filter { !it.isNew }.associateBy { it.record!!.id }
        val updated = app.records.map { r ->
            val c = byRecord[r.id] ?: return@map r
            val v = r.values.toMutableMap()
            v[c.column!!.key] = Values.plain(c.after)
            if (c.line.price != null && t.price != null && r[t.price.key].isBlank()) v[t.price.key] = Values.plain(c.line.price)
            t.date?.let { v[it.key] = today.toString() }
            r.copy(values = v, updatedAt = now)
        }
        val added = chosen.filter { it.isNew }.map { c ->
            val v = mutableMapOf(t.item.key to c.line.name, c.column!!.key to Values.plain(c.after))
            if (c.column !== t.count) v[t.count.key] = "0"
            // the numbers a worked-out column reads start at 0, so "what is left" shows at once
            t.remaining?.formula?.let { f -> app.plan.columns.filter { it.type == FieldType.NUMBER && it.formula == null && it.key !in v && Regex("\\b${Regex.escape(it.key)}\\b").containsMatchIn(f) }.forEach { v[it.key] = "0" } }
            if (c.line.price != null && t.price != null) v[t.price.key] = Values.plain(c.line.price)
            t.date?.let { v[it.key] = today.toString() }
            Record(values = v, createdAt = now, updatedAt = now)
        }
        return updated + added
    }
}
