package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.data.TestResult
import org.json.JSONObject
import java.time.LocalDate

/**
 * The built-in tester. It uses a new app the way a person would, on a scratch copy,
 * before the owner sees it. If a check fails it corrects the plan and tries again (up to three times).
 */
object AppTester {

    data class Outcome(val plan: AppPlan, val results: List<TestResult>, val rounds: Int, val fixes: List<String>) {
        val passed get() = results.all { it.passed }
    }

    fun run(plan: AppPlan, existing: List<Record>, previous: List<Record>? = null, scan: ScanResult? = null): Outcome {
        var p = plan
        val fixes = mutableListOf<String>()
        var results: List<TestResult> = emptyList()
        for (round in 1..3) {
            results = checks(p, existing, previous, scan)
            val failed = results.filter { !it.passed }
            if (failed.isEmpty()) return Outcome(p, results, round, fixes)
            val (np, f) = correct(p, failed)
            if (np == p) return Outcome(p, results, round, fixes)
            p = np; fixes += f
        }
        return Outcome(p, results, 3, fixes)
    }

    private fun sampleValue(t: FieldType, i: Int): String = when (t) {
        FieldType.TEXT -> listOf("Test entry", "Second test", "Third test")[i % 3]
        FieldType.MONEY -> listOf("450", "1,200", "75.50")[i % 3]
        FieldType.NUMBER -> listOf("2", "15", "3.5")[i % 3]
        FieldType.DATE -> LocalDate.now().plusDays(3L + i).toString()
        FieldType.PHONE -> listOf("98450 12345", "+91 9900112233", "07012345678")[i % 3]
        FieldType.CHECK -> if (i % 2 == 0) "yes" else "no"
        FieldType.CHOICE -> ""
        FieldType.PHOTO -> ""
    }

    fun checks(p: AppPlan, existing: List<Record>, previous: List<Record>?, scan: ScanResult?): List<TestResult> {
        val out = mutableListOf<TestResult>()

        // 1. a complete entry saves
        val samples = (0..2).map { i -> p.columns.associate { it.key to (if (it.type == FieldType.CHOICE && it.options.isNotEmpty()) it.options[i % it.options.size] else sampleValue(it.type, i)) } }
        val errs = samples.map { Values.validate(p, it) }
        out += TestResult("Saves a complete entry", errs.all { it.isEmpty() },
            if (errs.all { it.isEmpty() }) "3 test entries accepted" else errs.first { it.isNotEmpty() }.values.first())

        // 2. empty main field is refused
        p.titleColumn?.let { t ->
            val e = Values.validate(p, samples[0] + (t.key to ""))
            out += TestResult("Refuses an entry without ${t.name}", t.key in e,
                if (t.key in e) "Shows: \"${e[t.key]}\"" else "${t.name} could be left empty")
        }

        // 3. letters in amounts are refused
        p.columns.filter { it.type == FieldType.MONEY || it.type == FieldType.NUMBER }.forEach { c ->
            val e = Values.check(c, "4S0 abc")
            out += TestResult("Refuses letters in ${c.name}", e != null, e?.let { "Shows: \"$it\"" } ?: "Accepted \"4S0 abc\"")
        }

        // 4. very long text does not break the screen
        p.columns.firstOrNull { it.type == FieldType.TEXT }?.let { c ->
            val ok = Values.check(c, "A".repeat(100)) == null && Values.check(c, "A".repeat(300)) != null
            out += TestResult("Handles very long text", ok, if (ok) "100 letters kept, 300 asked to shorten" else "Long text not limited")
        }

        // 5. dates written the register way
        p.columns.firstOrNull { it.type == FieldType.DATE }?.let { c ->
            val forms = listOf("18-12", "19/12/2026", "20 Dec", "2026-12-21")
            val bad = forms.filter { Values.check(c, it) != null }
            out += TestResult("Reads dates like 18-12 and 20 Dec", bad.isEmpty(), if (bad.isEmpty()) "4 date styles read" else "Could not read ${bad.joinToString()}")
        }

        // 6. the total adds up
        p.totalKey?.let { k ->
            val col = p.column(k)
            val ok = col != null && col.type == FieldType.MONEY
            if (!ok) out += TestResult("Total adds up", false, "Total points to a column that is not an amount")
            else {
                val recs = samples.map { s -> Record(values = p.columns.associate { it.key to Values.clean(it, s[it.key].orEmpty()) }) }
                val want = 450.0 + 1200.0 + 75.5
                val got = Values.total(p, recs)
                out += TestResult("Total adds up", kotlin.math.abs(got - want) < 0.001, "Test total ${Values.rupees(got)}")
            }
        }

        // 7. the owner's own data still adds up the same way
        if (existing.isNotEmpty() && p.totalKey != null) {
            val unreadable = existing.count { r -> r[p.totalKey].isNotEmpty() && Values.parseMoney(r[p.totalKey]) == null }
            out += TestResult("Your ${existing.size} entries add up", unreadable == 0,
                if (unreadable == 0) "Total ${Values.rupees(Values.total(p, existing))}" else "$unreadable amounts are not numbers")
        }

        // 8. written total from the register
        scan?.writtenTotal?.let { w ->
            val c = Values.total(p, existing)
            val ok = kotlin.math.abs(c - w) < 0.5
            out += TestResult("Matches the register's written total", ok,
                if (ok) "Both ${Values.rupees(w)}" else "Register says ${Values.rupees(w)}, entries add up to ${Values.rupees(c)}")
        }

        // 9. reminders point at a real date column
        p.reminder?.let { r ->
            val col = p.column(r.dateKey)
            out += TestResult("Reminder watches a date", col?.type == FieldType.DATE,
                if (col?.type == FieldType.DATE) "${r.daysBefore} day(s) before ${col.name}" else "Reminder has no date column")
        }

        // 10. closing and reopening keeps everything
        val recs = samples.map { s -> Record(values = s) }
        val app = BuiltApp(p, recs)
        val back = BuiltApp.fromJson(JSONObject(app.toJson().toString()))
        val same = back.plan.columns == p.columns && back.records.map { it.values } == recs.map { it.values }
        out += TestResult("Keeps data after closing and reopening", same, if (same) "Saved and reopened" else "Data changed on reopening")

        // 11. a change keeps every old entry
        previous?.let { old ->
            val ids = existing.map { it.id }.toSet()
            val lost = old.count { it.id !in ids }
            out += TestResult("Keeps every existing entry", lost == 0, if (lost == 0) "${old.size} entries kept" else "$lost entries would be lost")
        }
        return out
    }

    private fun correct(p: AppPlan, failed: List<TestResult>): Pair<AppPlan, List<String>> {
        var n = p
        val fixes = mutableListOf<String>()
        failed.forEach { f ->
            when {
                f.name.startsWith("Refuses an entry without") -> {
                    val t = n.titleColumn ?: return@forEach
                    n = n.copy(columns = n.columns.map { if (it.key == t.key) it.copy(required = true) else it })
                    fixes += "Made ${t.name} required"
                }
                f.name == "Total adds up" -> {
                    val m = n.columns.firstOrNull { it.type == FieldType.MONEY }
                    n = n.copy(totalKey = m?.key)
                    fixes += m?.let { "Total moved to ${it.name}" } ?: "Total removed (no amount column)"
                }
                f.name == "Reminder watches a date" -> {
                    val d = n.columns.firstOrNull { it.type == FieldType.DATE }
                    n = n.copy(reminder = d?.let { n.reminder?.copy(dateKey = it.key) })
                    fixes += d?.let { "Reminder moved to ${it.name}" } ?: "Reminder removed (no date column)"
                }
            }
        }
        return n to fixes
    }
}
