package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * "Remind me what I paid the last time": finds earlier entries like the one being written
 * ("Petrol" finds "petrol bunk", "Electricity bill" finds "electricity") and sums them up.
 */
object Similar {
    data class Recall(
        val matches: List<Record>,
        val lastAmount: Double?,
        val lastDate: LocalDate?,
        val total: Double,
        val everyDays: Int?,
        val nextDate: LocalDate?,
    )

    private val skip = setOf("the", "and", "for", "bill", "paid", "pay", "payment", "to", "of", "on", "at", "a", "an", "my")

    private fun words(s: String): List<String> =
        Planner.fold(s.lowercase(Locale.ROOT)).split(Regex("[^\\p{L}\\p{N}\\p{M}]+")).filter { it.length >= 2 && it !in skip }

    private fun close(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length >= 3 && b.length >= 3 && (a.startsWith(b) || b.startsWith(a))) return true
        if (a.length < 5 || b.length < 5 || kotlin.math.abs(a.length - b.length) > 1) return false
        // one letter off: "petrl" / "petrol"
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length)
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return d[a.length][b.length] <= 1
    }

    fun isSimilar(a: String, b: String): Boolean {
        val wa = words(a)
        val wb = words(b)
        if (wa.isEmpty() || wb.isEmpty()) return false
        return wa.any { x -> wb.any { y -> close(x, y) } }
    }

    private fun dateOf(plan: AppPlan, r: Record): LocalDate =
        plan.columns.firstOrNull { it.type == FieldType.DATE }?.let { c -> runCatching { LocalDate.parse(r[c.key]) }.getOrNull() }
            ?: java.time.Instant.ofEpochMilli(r.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()

    /** Earlier entries like [title], newest first; [except] is the entry being edited. */
    fun recall(plan: AppPlan, records: List<Record>, title: String, except: String? = null, today: LocalDate = LocalDate.now()): Recall? {
        val key = plan.titleColumn?.key ?: return null
        if (words(title).isEmpty()) return null
        val found = records.filter { it.id != except && isSimilar(title, it[key]) }
            .sortedByDescending { dateOf(plan, it) }
        if (found.isEmpty()) return null
        val money = plan.columns.firstOrNull { it.key == plan.totalKey } ?: plan.columns.firstOrNull { it.type == FieldType.MONEY }
        val amounts = found.map { r -> money?.let { Values.parseMoney(r[it.key]) } }
        val dates = found.map { dateOf(plan, it) }.distinct().sorted()
        val every = if (dates.size >= 2) {
            (ChronoUnit.DAYS.between(dates.first(), dates.last()) / (dates.size - 1)).toInt().takeIf { it in 1..400 }
        } else null
        val next = every?.let { dates.last().plusDays(it.toLong()) }?.takeIf { !it.isBefore(today.minusDays(3)) }
        return Recall(found, amounts.first(), dates.last(), amounts.sumOf { it ?: 0.0 }, every, next)
    }

    /** One or two plain lines, e.g. "Last time: ₹450 on 3 Dec" and "4 times before, ₹1,800 in all. Usually every 30 days, next about 2 Jan". */
    fun describe(r: Recall): List<String> = buildList {
        val amt = r.lastAmount?.let { Values.rupees(it) }
        val day = r.lastDate?.let { Values.displayDate(it.toString()) }
        add(when {
            amt != null && day != null -> tr("Last time: {} on {}", amt, day)
            else -> tr("Last time: {}", amt ?: day.orEmpty())
        })
        val n = r.matches.size
        val parts = mutableListOf(if (n == 1) tr("Once before") else tr("{} times before", "$n"))
        if (r.total > 0 && n > 1) parts += tr("{} in all", Values.rupees(r.total))
        var line = parts.joinToString(", ")
        if (r.everyDays != null) {
            line += ". " + tr("Usually every {} days", "${r.everyDays}")
            r.nextDate?.let { line += ", " + tr("next about {}", Values.displayDate(it.toString())) }
        }
        add(line)
    }

    /** A pattern from the phrase table with its values put in, so the line reads in the app's language. */
    private fun tr(pattern: String, vararg args: String): String {
        var en = pattern
        args.forEach { a -> en = en.replaceFirst("{}", a) }
        return com.novarise.offgridstudio.i18n.tr(en)
    }
}
