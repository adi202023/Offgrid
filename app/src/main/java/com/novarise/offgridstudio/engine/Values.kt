package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Parsing, checking and formatting of the values people write in registers. */
object Values {

    private val devanagariDigits = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9',
    )

    /** Any script's digits (Devanagari ०-९, Bengali, Arabic-Indic…) become 0-9. */
    fun normaliseDigits(s: String): String = buildString {
        s.forEach { c ->
            val d = devanagariDigits[c]
            when {
                d != null -> append(d)
                c !in '0'..'9' && Character.isDigit(c) -> append('0' + Character.getNumericValue(c))
                else -> append(c)
            }
        }
    }

    /** "₹1,200", "1200/-", "Rs. 450", "४५०" → 1200.0 / 450.0. Null when it is not an amount. */
    fun parseMoney(raw: String): Double? {
        var s = normaliseDigits(raw).trim()
        if (s.isEmpty()) return null
        s = s.replace(Regex("(?i)^(rs\\.?|inr|₹)\\s*"), "")
            .replace(Regex("(?i)\\s*(/-|/=|rs\\.?|rupees?|रुपये|रुपए)$"), "")
            .replace(",", "")
            .trim()
        if (!Regex("^-?\\d+(\\.\\d{1,2})?$").matches(s)) return null
        return s.toDoubleOrNull()
    }

    fun parseNumber(raw: String): Double? =
        normaliseDigits(raw).trim().replace(",", "").takeIf { Regex("^-?\\d+(\\.\\d+)?$").matches(it) }?.toDouble()

    private val monthNames = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "sept" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
        "जनवरी" to 1, "फरवरी" to 2, "मार्च" to 3, "अप्रैल" to 4, "मई" to 5, "जून" to 6,
        "जुलाई" to 7, "अगस्त" to 8, "सितंबर" to 9, "अक्टूबर" to 10, "नवंबर" to 11, "दिसंबर" to 12,
    )

    /**
     * Dates as written in Indian registers: 18-12, 18/12/26, 18.12.2026, 18 Dec, 2026-12-18.
     * A date without a year is taken as the next such date from [today] (registers record due dates).
     */
    fun parseDate(raw: String, today: LocalDate = LocalDate.now()): LocalDate? {
        val s = normaliseDigits(raw).trim().lowercase(Locale.ROOT)
        if (s.isEmpty()) return null
        Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").find(s)?.let { m ->
            return safeDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        Regex("^(\\d{1,2})\\s*[-/.]\\s*(\\d{1,2})(?:\\s*[-/.]\\s*(\\d{2,4}))?$").find(s)?.let { m ->
            val d = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { if (it < 100) 2000 + it else it }
            return withYear(d, mo, y, today)
        }
        Regex("^(\\d{1,2})\\s*([a-z\\u0900-\\u097F]+)\\.?(?:\\s*,?\\s*(\\d{2,4}))?$").find(s)?.let { m ->
            val mo = monthNames[m.groupValues[2]] ?: monthNames[m.groupValues[2].take(3)] ?: return null
            val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { if (it < 100) 2000 + it else it }
            return withYear(m.groupValues[1].toInt(), mo, y, today)
        }
        return null
    }

    private fun withYear(d: Int, mo: Int, y: Int?, today: LocalDate): LocalDate? {
        if (y != null) return safeDate(y, mo, d)
        val thisYear = safeDate(today.year, mo, d) ?: return null
        // A due date more than two months in the past most likely belongs to next year.
        return if (thisYear.isBefore(today.minusMonths(2))) safeDate(today.year + 1, mo, d) else thisYear
    }

    private fun safeDate(y: Int, m: Int, d: Int): LocalDate? =
        runCatching { LocalDate.of(y, m, d) }.getOrNull()

    fun parsePhone(raw: String): String? {
        val digits = normaliseDigits(raw).filter { it.isDigit() }
        val core = when {
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            else -> digits
        }
        return core.takeIf { it.length == 10 && it[0] in '6'..'9' }
    }

    fun isYes(raw: String) = raw.trim().lowercase(Locale.ROOT) in setOf("yes", "y", "true", "1", "done", "paid", "हाँ", "हां", "✓")

    /** The dropdown option a typed or spoken value means: "t shirt", "T-Shirt" and "tshirt" all pick "T-shirt". */
    fun option(col: Column, raw: String): String? {
        fun k(x: String) = normaliseDigits(x).lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")
        val v = k(raw)
        if (v.isEmpty()) return null
        return col.options.firstOrNull { k(it) == v }
            ?: col.options.firstOrNull { k(it).removeSuffix("s") == v.removeSuffix("s") }
    }

    /** Returns an error message for the field, or null when the value is acceptable. */
    fun check(col: Column, raw: String): String? {
        val v = raw.trim()
        if (v.isEmpty()) return if (col.required) "${col.name} is needed" else null
        return when (col.type) {
            FieldType.MONEY -> if (parseMoney(v) == null) "Write ${col.name} in numbers, like 450" else null
            FieldType.NUMBER -> if (parseNumber(v) == null) "Write ${col.name} as a number" else null
            FieldType.DATE -> if (parseDate(v) == null) "Write a date like 18-12 or 18 Dec" else null
            FieldType.PHONE -> if (parsePhone(v) == null) "A mobile number has 10 digits" else null
            FieldType.TEXT -> if (v.length > 120) "Keep ${col.name} under 120 letters" else null
            FieldType.CHECK -> null
            FieldType.CHOICE -> if (col.options.isEmpty() || option(col, v) != null) null else "Pick one: ${col.options.joinToString(", ")}"
            FieldType.PHOTO -> null
        }
    }

    /** Cleans a value for storage: amounts without symbols, dates as ISO, phones as 10 digits. */
    fun clean(col: Column, raw: String): String {
        val v = raw.trim()
        if (v.isEmpty()) return ""
        return when (col.type) {
            FieldType.MONEY -> parseMoney(v)?.let { plain(it) } ?: v
            FieldType.NUMBER -> parseNumber(v)?.let { plain(it) } ?: v
            FieldType.DATE -> parseDate(v)?.toString() ?: v
            FieldType.PHONE -> parsePhone(v) ?: v
            FieldType.CHECK -> if (isYes(v)) "yes" else "no"
            FieldType.TEXT -> v.replace(Regex("\\s+"), " ")
            FieldType.CHOICE -> option(col, v) ?: v.replace(Regex("\\s+"), " ")
            FieldType.PHOTO -> v
        }
    }

    fun validate(plan: AppPlan, values: Map<String, String>): Map<String, String> =
        plan.columns.filter { it.formula == null }.mapNotNull { c -> check(c, values[c.key].orEmpty())?.let { c.key to it } }.toMap()

    /** 300 → "5:00", 5400 → "1:30:00". */
    fun clock(seconds: Int): String {
        val h = seconds / 3600; val m = seconds % 3600 / 60; val sec = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(Locale.ROOT, h, m, sec) else "%d:%02d".format(Locale.ROOT, m, sec)
    }

    fun plain(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else "%.2f".format(Locale.ROOT, d)

    /** Indian grouping: 2,300 · 1,25,000 · 12,34,56,789 */
    fun indianGroup(n: Long): String {
        val neg = n < 0
        val s = kotlin.math.abs(n).toString()
        if (s.length <= 3) return (if (neg) "-" else "") + s
        val last3 = s.takeLast(3)
        val rest = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
        return (if (neg) "-" else "") + rest + "," + last3
    }

    fun rupees(d: Double): String {
        val paiseTotal = Math.round(d * 100)
        val whole = paiseTotal / 100
        val paise = kotlin.math.abs(paiseTotal % 100)
        if (paiseTotal < 0) return "-" + rupees(-d)
        return "₹" + indianGroup(whole) + if (paise != 0L) ".%02d".format(paise) else ""
    }

    fun total(plan: AppPlan, records: List<Record>): Double {
        val key = plan.totalKey ?: return 0.0
        return records.sumOf { parseMoney(it[key]) ?: 0.0 }
    }

    fun displayDate(iso: String): String {
        val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
        val dm = "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, monthLocale())}"
        // a date more than six months away is shown with its year, so a date read with the wrong year ("2 Jan 2010") can be seen and fixed
        val far = kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), d)) > 183
        return if (far) "$dm ${d.year}" else dm
    }

    /** Month names in the app's language: "18 Dec", "18 दिस॰", "18 ಡಿಸೆಂ". */
    private fun monthLocale(): Locale = when (com.novarise.offgridstudio.i18n.I18n.lang) {
        com.novarise.offgridstudio.i18n.Lang.EN -> Locale.ENGLISH
        else -> Locale(com.novarise.offgridstudio.i18n.I18n.lang.tag, "IN")
    }

    fun spokenDate(iso: String): String {
        val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
        return "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, monthLocale())}"
    }

    fun display(col: Column, value: String): String = when {
        value.isEmpty() -> ""
        Formula.isPercent(col) -> (parseNumber(value)?.let { "%.1f".format(Locale.ROOT, it).removeSuffix(".0") } ?: value) + "%"
        col.type == FieldType.MONEY -> parseMoney(value)?.let { rupees(it) } ?: value
        col.type == FieldType.DATE -> displayDate(value)
        col.type == FieldType.PHONE && value.length == 10 -> value.substring(0, 5) + " " + value.substring(5)
        col.type == FieldType.CHECK -> if (value == "yes") "Yes" else "No"
        col.type == FieldType.PHOTO -> "Photo"
        else -> value
    }

    /** Stock at or under the level to reorder at: "Remaining 2" with "Reorder at 5". */
    fun lowStock(p: AppPlan, r: Record): Boolean {
        val at = p.columns.firstOrNull { it.name == "Reorder at" } ?: return false
        val left = p.columns.firstOrNull { it.name == "Remaining" } ?: p.columns.firstOrNull { it.name == "Stock" || it.name == "Quantity" } ?: return false
        val level = r[at.key].replace(",", "").toDoubleOrNull() ?: return false
        val now = r[left.key].replace(",", "").toDoubleOrNull() ?: return false
        return now <= level
    }

    /** "Due in 2 days", "Due today", "3 days late". */
    fun dueLabel(iso: String, today: LocalDate = LocalDate.now()): Pair<String, Int>? {
        val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return null
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, d).toInt()
        val text = when {
            days < -1 -> "${-days} days late"
            days == -1 -> "1 day late"
            days == 0 -> "Due today"
            days == 1 -> "Due tomorrow"
            else -> "Due in $days days"
        }
        return text to days
    }

    val isoFormat: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
}
