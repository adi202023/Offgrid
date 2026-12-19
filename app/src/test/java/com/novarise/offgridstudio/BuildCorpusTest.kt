package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Hundreds of requests the way people really say them, in English, Hinglish, Hindi and Kannada.
 * Every one must make a sensible app: no decline for an everyday register, no junk or doubled columns,
 * no column name longer than a few words, and every column the line expects (see corpus/build.txt).
 */
class BuildCorpusTest {
    private val lines by lazy {
        javaClass.classLoader!!.getResource("corpus/build.txt")!!.readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
    }

    // words that are never part of a real column name
    private val junk = setOf("or", "and", "tick", "its", "it's", "their", "ka", "ki", "ke", "ho", "auto", "dropdown", "yes", "no",
        "with", "the", "my", "column", "app", "want", "need", "also", "each", "every", "how", "much", "many", "when", "who", "i",
        "you", "is", "are", "aur", "hai", "naam", "kitne", "status", "wale", "rakhne", "banao", "jisme", "chahiye", "kg", "per")
    private val junkOk = setOf("Out of", "Status", "Receipt no", "Roll no")

    private fun words(n: String) = n.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}'%]+")).filter { it.isNotEmpty() }

    private fun problems(req: String, expect: List<String>): List<String> {
        val out = mutableListOf<String>()
        val res = Planner.build(req)
        if (res is Planner.Declined) {
            if ("DECLINE" !in expect) out += "declined: ${res.reason}"
            return out
        }
        if ("DECLINE" in expect) { out += "expected a decline"; return out }
        val plan: AppPlan = (res as Planner.Built).plan
        val cols = plan.columns
        val names = cols.map { it.name.lowercase(Locale.ROOT) }
        names.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { out += "duplicate column $it" }
        cols.forEach { c ->
            val ws = words(c.name)
            val plain = c.formula == null && !c.name.contains("(") && !c.name.contains("%")
            if (plain && ws.size > 3) out += "long name '${c.name}'"
            if (plain && c.name !in junkOk && ws.any { it in junk }) out += "junk name '${c.name}'"
            if (c.type == FieldType.CHOICE && c.options.size < 2) out += "dropdown '${c.name}' with ${c.options}"
        }
        // a dropdown's choices are not columns of their own
        cols.filter { it.type == FieldType.CHOICE }.flatMap { it.options }.forEach { o ->
            if (cols.any { it.name.equals(o, true) }) out += "option '$o' is also a column"
        }
        if (words(plan.name).any { it in junk } || words(plan.name).size > 5) out += "junk title '${plan.name}'"
        expect.forEach { e ->
            when {
                e.startsWith("@") -> if (!plan.name.contains(e.drop(1), true)) out += "title '${plan.name}' lacks ${e.drop(1)}"
                e.startsWith("!") -> if (cols.any { it.name.equals(e.drop(1), true) }) out += "unwanted column ${e.drop(1)}"
                else -> {
                    val name = e.substringBefore(":")
                    val spec = e.substringAfter(":", "")
                    val c = cols.firstOrNull { it.name.equals(name, true) }
                    if (c == null) { out += "missing $name"; return@forEach }
                    val type = spec.substringBefore("[")
                    if (type.isNotEmpty() && c.type.name != type) out += "$name is ${c.type}, wanted $type"
                    if (spec.contains("[")) {
                        val want = spec.substringAfter("[").substringBefore("]").split(",").map { it.trim().lowercase(Locale.ROOT) }
                        if (c.options.map { it.lowercase(Locale.ROOT) } != want) out += "$name options ${c.options}, wanted $want"
                    }
                }
            }
        }
        return out
    }

    private fun show(req: String): String = when (val r = Planner.build(req)) {
        is Planner.Built -> "    = ${r.plan.name}: " + r.plan.columns.joinToString(" | ") { c ->
            c.name + (if (c.type != FieldType.TEXT) ":" + c.type else "") + (if (c.options.isNotEmpty()) c.options.toString() else "") + (if (c.formula != null) "=f" else "")
        }
        is Planner.Declined -> "    !! ${r.reason}"
        else -> "    ?? $r"
    }

    @Test fun everyRequestMakesASensibleApp() {
        val report = StringBuilder()
        var bad = 0
        lines.forEach { line ->
            val req = line.substringBefore("||").trim()
            val expect = line.substringAfter("||", "").split(";").map { it.trim() }.filter { it.isNotEmpty() }
            val p = runCatching { problems(req, expect) }.getOrElse { listOf("crashed: $it") }
            if (p.isNotEmpty()) {
                bad++
                report.append("✗ $req\n").append(show(req)).append("\n")
                p.forEach { report.append("      - $it\n") }
            }
        }
        System.getProperty("corpus.report")?.let { java.io.File(it).writeText("$bad of ${lines.size} wrong\n$report") }
        java.io.File("build/corpus-report.txt").writeText("$bad of ${lines.size} wrong\n$report")
        assertTrue("$bad of ${lines.size} requests made a wrong app:\n$report", bad == 0)
    }
}
