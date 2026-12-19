package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record

/**
 * Calculated columns: "Remaining = stock - sold", "Profit % = profit / cost * 100". A formula is plain arithmetic
 * (+ - * / and brackets) over other columns' keys and numbers. The results are written into each entry when the
 * app is saved, so lists, totals, exports and the page all read them like typed values. An empty value counts as 0;
 * a division by zero leaves the result empty (shown as "—").
 */
object Formula {
    /** The result for one entry, or null if it can't be worked out (division by zero, a bad formula). */
    fun eval(expr: String, values: Map<String, String>): Double? = runCatching {
        Parser(expr, values).run { val v = sum(); if (pos < toks.size) null else v }
    }.getOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() && kotlin.math.abs(it) <= 1e15 }

    fun isPercent(c: Column) = c.formula != null && isPercentName(c.name)
    fun isPercentName(n: String) = n.contains('%') || n.lowercase().contains("percent")

    /** Fills every calculated column of an entry, in order (a later formula may use an earlier one's result). */
    fun fill(plan: AppPlan, r: Record): Record {
        if (plan.columns.none { it.formula != null }) return r
        val v = live(plan, r.values)
        return if (v == r.values) r else r.copy(values = v)
    }

    /** The values with every calculated column worked out: for the form while it is being filled in. */
    fun live(plan: AppPlan, values: Map<String, String>): Map<String, String> {
        val calc = plan.columns.filter { it.formula != null }
        val v = values.toMutableMap()
        repeat(2) {
            calc.forEach { c ->
                val d = eval(c.formula!!, v)
                v[c.key] = if (d == null) "" else Values.plain(Math.round(d * (if (isPercent(c)) 10 else 100)) / (if (isPercent(c)) 10.0 else 100.0))
            }
        }
        return v
    }

    /** "Stock − Sold", for showing under the result. */
    fun readable(plan: AppPlan, c: Column): String {
        val f = c.formula ?: return ""
        // operators first, then names: a name like "Profit / Loss" keeps its own slash
        return Regex("[\\p{L}_][\\p{L}\\p{M}\\p{N}_]*|[-*/]").replace(f) { m ->
            when (m.value) { "-" -> "−"; "*" -> "×"; "/" -> "÷"; "pos" -> ""; else -> plan.column(m.value)?.name ?: m.value }
        }
    }

    private class Parser(expr: String, val values: Map<String, String>) {
        val toks = Regex("\\d+(?:\\.\\d+)?|[\\p{L}_][\\p{L}\\p{M}\\p{N}_]*|[-+*/()^]").findAll(expr).map { it.value }.toList()
        var pos = 0
        fun peek() = toks.getOrNull(pos)
        fun sum(): Double {
            var a = product()
            while (peek() == "+" || peek() == "-") { val op = toks[pos++]; val b = product(); a = if (op == "+") a + b else a - b }
            return a
        }
        fun product(): Double {
            var a = unary()
            while (peek() == "*" || peek() == "/") {
                val op = toks[pos++]; val b = unary()
                a = if (op == "*") a * b else { if (b == 0.0) throw ArithmeticException(); a / b }
            }
            return a
        }
        // "^" binds tighter than a leading minus and groups to the right: -2^2 = -4, 2^3^2 = 2^9 = 512
        fun unary(): Double = if (peek() == "-") { pos++; -unary() } else power()
        fun power(): Double {
            val base = atom()
            if (peek() != "^") return base
            pos++
            val v = Math.pow(base, unary())
            if (v.isNaN() || v.isInfinite() || kotlin.math.abs(v) > 1e15) throw ArithmeticException()
            return v
        }
        fun atom(): Double {
            val t = toks.getOrNull(pos++) ?: throw IllegalArgumentException()
            if (t == "(") { val v = sum(); if (toks.getOrNull(pos++) != ")") throw IllegalArgumentException(); return v }
            // pos(x): x when it is above 0, else 0 ("GST on profit" is nothing when there was a loss)
            if (t == "pos" && peek() == "(") { pos++; val v = sum(); if (toks.getOrNull(pos++) != ")") throw IllegalArgumentException(); return maxOf(0.0, v) }
            t.toDoubleOrNull()?.let { return it }
            val raw = values[t].orEmpty()
            return Values.parseMoney(raw) ?: Values.parseNumber(raw) ?: 0.0
        }
    }

    // ---------- guessing a calculation from words ----------

    private fun find(cols: List<Column>, vararg words: String, type: FieldType? = null, except: Column? = null) =
        cols.firstOrNull { c -> c != except && (type == null || c.type == type) && words.any { w -> c.name.lowercase().split(" ").any { it.startsWith(w) } } }

    /**
     * A calculation for a new column named like "Remaining", "Profit", "Profit %" or "Pending", from the columns the app
     * already has; null if the parts aren't there.
     */
    fun guess(name: String, cols: List<Column>): String? {
        val n = name.lowercase()
        val count = cols.filter { it.type == FieldType.NUMBER && it.formula == null }
        val money = cols.filter { it.type == FieldType.MONEY }
        if (Regex("remaining|left|available|in stock|balance stock").containsMatchIn(n)) {
            val total = find(count, "stock", "quantity", "qty", "total", "bought", "count", "pieces", "items")
            val out = find(count, "sold", "used", "given", "delivered", "out", except = total)
            if (total != null && out != null) return "${total.key} - ${out.key}"
        }
        val profit = find(cols.filter { it.formula != null && !isPercentName(it.name) }, "profit", "loss")
        if (isPercentName(n) && Regex("profit|margin|markup|mark up|earning|gain|loss|return").containsMatchIn(n)) {
            val cost = find(money, "cost", "buying", "purchase", except = profit)
            val exp = find(money, "expense", "expenses", except = cost)
            val sold = find(count, "sold")
            if (profit != null && (cost != null || exp != null)) {
                val spent = listOfNotNull(cost?.let { if (sold != null) "${sold.key} * ${it.key}" else it.key }, exp?.key).joinToString(" + ")
                return "${profit.key} / ($spent) * 100"
            }
        }
        if (Regex("profit|loss|margin|earning").containsMatchIn(n) && !isPercentName(n)) {
            val sell = find(money, "selling", "sale", "sales", "price", "income", "amount")
            val cost = find(money, "cost", "buying", "purchase", except = sell)
            val exp = find(money, "expense", "expenses", except = cost)
            val sold = find(count, "sold")
            if (sell != null && cost != null) {
                val gross = if (sold != null) "${sold.key} * (${sell.key} - ${cost.key})" else "${sell.key} - ${cost.key}"
                return if (exp != null) "$gross - ${exp.key}" else gross
            }
        }
        if (Regex("pending|due|balance|outstanding").containsMatchIn(n)) {
            val total = find(money, "total", "fee", "amount", "bill")
            val paid = find(money, "paid", "advance", "received", except = total)
            if (total != null && paid != null) return "${total.key} - ${paid.key}"
        }
        return null
    }
}
