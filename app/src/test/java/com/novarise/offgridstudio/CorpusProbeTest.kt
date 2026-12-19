package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.engine.Planner
import org.junit.Test

/** Not an assertion test: writes what the planner makes of every request in the corpus, for a person to read. */
class CorpusProbeTest {
    private val dir = java.io.File(System.getenv("OFFGRID_PROBE_DIR") ?: "/nonexistent-offgrid-probe")
    private fun built(r: String) = (Planner.build(r) as Planner.Built).plan
    private val bases by lazy {
        mapOf(
            "stock" to built("track tshirt count sold remaining expenses with profit percentage"),
            "tuition" to built("track fees for my tuition students"),
            "tailor" to built("Make me an app for my tailoring orders"),
            "expense" to built("track my daily expenses"),
            "milk" to built("make an app for milk deliveries with name, phone number and litres"),
        )
    }
    private fun show(p: AppPlan) = buildString {
        append("    = ${p.name} | rem=${p.reminder?.let { "${it.daysBefore}d " + p.column(it.dateKey)?.name }} lock=${p.lock} recall=${p.recall} total=${p.column(p.totalKey)?.name}\n")
        p.columns.forEach { c -> append("      ${c.name} ${c.type}${if (c.required) " req" else ""}${c.formula?.let { " = $it" } ?: ""}${if (c.options.isNotEmpty()) " " + c.options else ""}\n") }
    }

    @Test fun probe() {
        if (!dir.exists()) return
        val out = StringBuilder()
        java.io.File(dir, "change.txt").takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() && !it.startsWith("#") }?.forEach { line ->
            val (b, r) = line.split("|", limit = 2)
            val base = bases[b] ?: return@forEach
            out.append("## [$b] $r\n")
            when (val res = Planner.change(base, r)) {
                is Planner.Changed -> { res.changes.forEach { out.append("    + $it\n") }; out.append(show(res.plan)) }
                is Planner.Declined -> out.append("    !! ${res.reason}\n")
                else -> out.append("    ?? $res\n")
            }
        }
        java.io.File(dir, "build.txt").takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() && !it.startsWith("#") }?.forEach { r ->
            out.append("## [new] $r\n")
            when (val res = Planner.build(r)) {
                is Planner.Built -> { res.understood.forEach { out.append("    + $it\n") }; out.append(show(res.plan)) }
                is Planner.Declined -> out.append("    !! ${res.reason}\n")
                else -> out.append("    ?? $res\n")
            }
        }
        java.io.File(dir, "probe.out").writeText(out.toString())
    }
}
