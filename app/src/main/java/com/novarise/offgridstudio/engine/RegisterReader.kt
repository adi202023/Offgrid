package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.FieldType
import kotlin.math.abs

/** One word found on the page, with its box in image pixels. */
data class OcrWord(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float = 1f,
) {
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
    val h get() = bottom - top
}

data class ScanCell(val text: String, val unclear: Boolean = false, val note: String? = null)

data class ScanColumn(val name: String, val type: FieldType)

data class ScanResult(
    val columns: List<ScanColumn>,
    val rows: List<List<ScanCell>>,
    val writtenTotal: Double?,
    val totalColumn: Int?,
    val pages: Int = 1,
) {
    val computedTotal: Double?
        get() = totalColumn?.let { c -> rows.sumOf { Values.parseMoney(it.getOrNull(c)?.text.orEmpty()) ?: 0.0 } }

    val totalsMatch: Boolean?
        get() {
            val w = writtenTotal ?: return null
            val c = computedTotal ?: return null
            return abs(w - c) < 0.5
        }

    val unclearCount get() = rows.sumOf { r -> r.count { it.unclear } }
    val isEmpty get() = rows.isEmpty() || columns.isEmpty()

    fun withCell(row: Int, col: Int, text: String) = copy(
        rows = rows.mapIndexed { r, cells ->
            if (r != row) cells else cells.mapIndexed { c, cell -> if (c == col) ScanCell(text.trim()) else cell }
        }
    )

    fun withoutRow(row: Int) = copy(rows = rows.filterIndexed { i, _ -> i != row })

    fun withWrittenTotal(t: Double?) = copy(writtenTotal = t)

    /** Adds a further page of the same register. Columns are matched by position. */
    fun plus(next: ScanResult): ScanResult {
        if (isEmpty) return next.copy(pages = pages + next.pages)
        if (next.isEmpty) return copy(pages = pages + 1)
        val n = columns.size
        val moved = next.rows.map { r -> List(n) { i -> r.getOrNull(i) ?: ScanCell("") } }
        val written = when {
            writtenTotal == null -> next.writtenTotal
            next.writtenTotal == null -> writtenTotal
            else -> writtenTotal + next.writtenTotal
        }
        return copy(rows = rows + moved, writtenTotal = written, pages = pages + next.pages)
    }
}

/**
 * Rebuilds a handwritten table from the words the on-device reader found:
 * groups words into rows by height, finds the header and the written total,
 * places every word in a column, guesses each column's kind and marks anything doubtful.
 */
object RegisterReader {

    private val headerWords = listOf(
        "name", "customer", "item", "items", "balance", "bal", "due", "date", "amount", "amt", "qty", "quantity",
        "phone", "mobile", "price", "rate", "fee", "fees", "rent", "paid", "advance", "adv", "class", "room", "dress",
        "नाम", "आइटम", "बाकी", "तारीख", "रकम", "फोन", "मोबाइल", "मात्रा", "कीमत", "जमा",
        "ಹೆಸರು", "ಫೋನ್", "ಮೊಬೈಲ್", "ಬಾಕಿ", "ದಿನಾಂಕ", "ತಾರೀಖು", "ಮೊತ್ತ", "ಹಣ", "ಪ್ರಮಾಣ", "ಬೆಲೆ", "ಜಮಾ", "ಶುಲ್ಕ", "ಬಾಡಿಗೆ", "ವಸ್ತು", "ಸಾಮಾನು", "ಪಾವತಿ",
    ).map { Planner.normalise(it).trim() }
    private val totalWords = listOf("total", "totals", "grand total", "sum", "कुल", "टोटल", "योग", "ಒಟ್ಟು", "ಒಟ್ಟು ಮೊತ್ತ", "ಮೊತ್ತ ಒಟ್ಟು")
        .map { Planner.normalise(it).trim() }

    private fun clean(t: String) = Planner.normalise(t).trim()

    private fun isHeaderWord(t: String) = clean(t).let { c -> headerWords.any { h -> c == h || c.startsWith("$h ") || c.endsWith(" $h") } }
    private fun isTotalWord(t: String) = clean(t).let { c -> totalWords.any { c == it || c.startsWith(it) } }

    fun read(words: List<OcrWord>, minConfidence: Float = 0.55f): ScanResult {
        val ws = words.filter { it.text.isNotBlank() && it.h > 0 }
        if (ws.isEmpty()) return ScanResult(emptyList(), emptyList(), null, null)
        val medH = ws.map { it.h }.sorted()[ws.size / 2]

        // 1. rows
        val rows = mutableListOf<MutableList<OcrWord>>()
        ws.sortedBy { it.cy }.forEach { w ->
            val row = rows.lastOrNull()
            if (row != null && abs(w.cy - row.map { it.cy }.average().toFloat()) < medH * 0.6f) row += w else rows += mutableListOf(w)
        }
        rows.forEach { r -> r.sortBy { it.left } }

        // 2. cells inside each row: words close together belong to one cell
        fun cellsOf(r: List<OcrWord>): List<List<OcrWord>> {
            val out = mutableListOf<MutableList<OcrWord>>()
            r.forEach { w ->
                val last = out.lastOrNull()?.last()
                if (last != null && w.left - last.right < medH * 0.9f) out.last() += w else out += mutableListOf(w)
            }
            return out
        }
        val rowCells = rows.map { cellsOf(it) }

        // 3. header row and column anchors
        val headerIndex = rowCells.indexOfFirst { cells -> cells.count { c -> isHeaderWord(c.joinToString(" ") { it.text }) } >= 2 }
        var anchors: List<Float>
        var names: List<String>
        if (headerIndex >= 0) {
            anchors = rowCells[headerIndex].map { c -> (c.first().left + c.last().right) / 2 }
            names = rowCells[headerIndex].map { c -> c.joinToString(" ") { it.text }.trim().replaceFirstChar { it.titlecase() } }
        } else {
            val counts = rowCells.map { it.size }.filter { it >= 2 }
            if (counts.isEmpty()) return ScanResult(emptyList(), emptyList(), null, null)
            val k = counts.groupingBy { it }.eachCount().maxWith(compareBy({ it.value }, { it.key })).key
            val sample = rowCells.filter { it.size == k }
            anchors = (0 until k).map { i -> sample.map { c -> (c[i].first().left + c[i].last().right) / 2 }.average().toFloat() }
            names = List(k) { "" }
        }
        // Columns where entries actually sit: a header word may be missed (written on a ruled line,
        // or underlined), so data that lines up away from every header word becomes its own column.
        if (headerIndex >= 0) {
            val dataRows = rowCells.drop(headerIndex + 1).filter { cells -> cells.none { c -> isTotalWord(c.joinToString(" ") { it.text }) } }
            val centers = dataRows.flatMapIndexed { ri, cells -> cells.map { c -> ri to (c.first().left + c.last().right) / 2 } }.sortedBy { it.second }
            val clusters = mutableListOf<MutableList<Pair<Int, Float>>>()
            centers.forEach { p -> if (clusters.isEmpty() || p.second - clusters.last().last().second > medH * 2.2f) clusters += mutableListOf(p) else clusters.last() += p }
            val needed = maxOf(2, (dataRows.size * 0.4f).toInt())
            val spacing = if (anchors.size > 1) anchors.zipWithNext { a, b -> b - a }.minOrNull()!! else medH * 6
            val extra = clusters.filter { cl -> cl.map { it.first }.toSet().size >= needed }
                .map { cl -> cl.map { it.second }.average().toFloat() }
                .filter { c -> anchors.all { kotlin.math.abs(it - c) > maxOf(spacing * 0.45f, medH * 2.5f) } }
            if (extra.isNotEmpty()) {
                val merged = (anchors.zip(names) + extra.map { it to "" }).sortedBy { it.first }
                anchors = merged.map { it.first }
                names = merged.map { it.second }
            }
        }
        val n = anchors.size

        fun columnOf(x: Float): Int = anchors.indices.minBy { abs(anchors[it] - x) }

        // 4. data rows and the written total
        var writtenTotal: Double? = null
        var totalRowCells: List<List<OcrWord>>? = null
        val data = mutableListOf<List<ScanCell>>()
        rowCells.forEachIndexed { i, cells ->
            if (i <= headerIndex) return@forEachIndexed
            val rowText = cells.joinToString(" ") { c -> c.joinToString(" ") { it.text } }
            if (cells.any { c -> isTotalWord(c.joinToString(" ") { it.text }) } || isTotalWord(rowText)) {
                totalRowCells = cells
                return@forEachIndexed
            }
            if (headerIndex < 0 && cells.size < 2) return@forEachIndexed // a title line, not a row
            val slots = Array(n) { mutableListOf<OcrWord>() }
            cells.forEach { c -> c.forEach { w -> slots[columnOf(w.cx)] += w } }
            if (slots.count { it.isNotEmpty() } < 2 && n > 2) return@forEachIndexed
            data += slots.map { ws2 ->
                val raw = plainLatin(ws2.sortedBy { it.left }.joinToString(" ") { it.text }.trim())
                val txt = fixCapitalI(raw)
                val low = ws2.any { it.confidence < minConfidence }
                when {
                    txt != raw -> ScanCell(txt, unclear = true, note = "Read \"$raw\" as $txt. Check it")
                    else -> ScanCell(txt, unclear = low, note = if (low) "Hard to read" else null)
                }
            }
        }

        // 5. what each column holds
        val types = (0 until n).map { c -> inferType(data.map { it[c].text }, names[c]) }
        if (names.any { it.isBlank() }) {
            val used = names.filter { it.isNotBlank() }.toMutableSet()
            names = types.mapIndexed { i, t ->
                if (names[i].isNotBlank()) return@mapIndexed names[i]
                val base = when (t) {
                    FieldType.MONEY -> "Amount"; FieldType.DATE -> "Date"; FieldType.PHONE -> "Phone"
                    FieldType.NUMBER -> "Quantity"; FieldType.CHECK -> "Paid"; FieldType.CHOICE -> "Type"; FieldType.PHOTO -> "Photo"
                    FieldType.TEXT -> if (i == 0 || types.take(i).none { it == FieldType.TEXT }) "Name" else "Item"
                }
                var nm = base; var k = 2
                while (nm in used) nm = base + " " + k++
                used += nm; nm
            }
        }

        // 6. numbers that the reader may have confused (O for 0, l for 1, S for 5)
        val fixed = data.map { row ->
            row.mapIndexed { c, cell ->
                if (types[c] == FieldType.MONEY || types[c] == FieldType.NUMBER) fixNumber(cell) else cell
            }
        }

        val moneyCol = types.indexOfFirst { it == FieldType.MONEY }.takeIf { it >= 0 }
        var totalCol = moneyCol
        totalRowCells?.let { cells ->
            // the total sits under the money column it adds up
            val nums = cells.flatten().mapNotNull { w -> Values.parseMoney(fixDigits(w.text))?.let { it to columnOf(w.cx) } }
            val best = nums.firstOrNull { types[it.second] == FieldType.MONEY } ?: nums.lastOrNull()
            best?.let { (v, c) -> writtenTotal = v; if (types[c] == FieldType.MONEY) totalCol = c }
        }

        return ScanResult(
            columns = names.zip(types).map { (nm, t) -> ScanColumn(nm.ifBlank { "Column" }, t) },
            rows = fixed.filter { r -> r.any { it.text.isNotBlank() } },
            writtenTotal = writtenTotal,
            totalColumn = totalCol,
        )
    }

    private val headerTypeHints = mapOf(
        "phone" to FieldType.PHONE, "mobile" to FieldType.PHONE, "फोन" to FieldType.PHONE,
        "date" to FieldType.DATE, "due" to FieldType.DATE, "तारीख" to FieldType.DATE,
        "balance" to FieldType.MONEY, "bal" to FieldType.MONEY, "amount" to FieldType.MONEY, "amt" to FieldType.MONEY,
        "price" to FieldType.MONEY, "rate" to FieldType.MONEY, "fee" to FieldType.MONEY, "fees" to FieldType.MONEY,
        "rent" to FieldType.MONEY, "advance" to FieldType.MONEY, "adv" to FieldType.MONEY, "बाकी" to FieldType.MONEY, "रकम" to FieldType.MONEY,
        "qty" to FieldType.NUMBER, "quantity" to FieldType.NUMBER, "मात्रा" to FieldType.NUMBER,
        "paid" to FieldType.CHECK,
        "मोबाइल" to FieldType.PHONE,
        "ಫೋನ್" to FieldType.PHONE, "ಮೊಬೈಲ್" to FieldType.PHONE, "ದಿನಾಂಕ" to FieldType.DATE, "ತಾರೀಖು" to FieldType.DATE,
        "ಬಾಕಿ" to FieldType.MONEY, "ಮೊತ್ತ" to FieldType.MONEY, "ಹಣ" to FieldType.MONEY, "ಬೆಲೆ" to FieldType.MONEY,
        "ಶುಲ್ಕ" to FieldType.MONEY, "ಬಾಡಿಗೆ" to FieldType.MONEY, "ಜಮಾ" to FieldType.MONEY, "ಪ್ರಮಾಣ" to FieldType.NUMBER,
        "ಪಾವತಿ" to FieldType.CHECK,
    ).mapKeys { Planner.normalise(it.key).trim() }

    fun inferType(values: List<String>, header: String): FieldType {
        val h = clean(header)
        headerTypeHints.entries.firstOrNull { h == it.key || h.split(" ").contains(it.key) }?.let { return it.value }
        val v = values.map { it.trim() }.filter { it.isNotEmpty() }
        if (v.isEmpty()) return FieldType.TEXT
        fun share(f: (String) -> Boolean) = v.count(f).toDouble() / v.size
        if (share { Values.parsePhone(it) != null } >= 0.6) return FieldType.PHONE
        if (share { Regex("[-/.]|[a-zA-Z]").containsMatchIn(it) && Values.parseDate(it) != null } >= 0.6) return FieldType.DATE
        if (share { Values.parseMoney(fixDigits(it)) != null } >= 0.6) return FieldType.MONEY
        return FieldType.TEXT
    }

    private val confusions = mapOf('O' to '0', 'o' to '0', 'D' to '0', 'Q' to '0', 'G' to '6', 'b' to '6', 'T' to '7', 'l' to '1', 'I' to '1', '|' to '1', 'i' to '1', 'S' to '5', 's' to '5', 'B' to '8', 'Z' to '2', 'z' to '2', 'g' to '9', 'q' to '9')

    fun fixDigits(t: String): String {
        val n = Values.normaliseDigits(t)
        if (!n.any { it in '0'..'9' }) return t
        return n.map { confusions[it] ?: it }.joinToString("")
    }

    /** A handwritten capital I often comes out as "(", "[", "|", "1" or "!" before lower-case letters: "(mran" → "Imran". */
    internal fun fixCapitalI(s: String): String =
        s.split(" ").joinToString(" ") { w -> if (Regex("^[(\\[|1!{][a-z]{2,}$").matches(w)) "I" + w.substring(1) else w }

    /** Handwriting gives OCR stray accents ("Fatíma"); Indian registers don't use them on Latin letters. */
    internal fun plainLatin(s: String): String {
        if (s.none { it.code in 0xC0..0x24F }) return s
        val d = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
        val out = StringBuilder()
        for (i in d.indices) {
            val ch = d[i]
            val accent = ch.code in 0x300..0x36F
            if (accent && i > 0 && d[i - 1].code < 0x250) continue
            out.append(ch)
        }
        return java.text.Normalizer.normalize(out.toString(), java.text.Normalizer.Form.NFC)
    }

    private fun fixNumber(cell: ScanCell): ScanCell {
        if (cell.text.isBlank()) return cell
        val norm = Values.normaliseDigits(cell.text)
        if (Values.parseMoney(norm) != null) return if (norm == cell.text) cell else cell.copy(text = norm)
        val f = fixDigits(cell.text)
        return if (Values.parseMoney(f) != null) ScanCell(f, unclear = true, note = "Read \"${cell.text}\" as $f")
        else cell.copy(unclear = true, note = "Not a clear number")
    }
}
