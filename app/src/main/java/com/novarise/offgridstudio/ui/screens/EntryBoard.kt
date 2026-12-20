package com.novarise.offgridstudio.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.focusProperties
import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.i18n.Text
import com.novarise.offgridstudio.i18n.tr
import com.novarise.offgridstudio.ui.components.FlipNumber
import com.novarise.offgridstudio.ui.components.pressable
import com.novarise.offgridstudio.ui.components.reducedMotion
import com.novarise.offgridstudio.ui.theme.Display
import com.novarise.offgridstudio.ui.theme.Handwriting
import com.novarise.offgridstudio.ui.theme.Ink
import com.novarise.offgridstudio.ui.theme.Numbers

/*
 * The entry form of an app that works things out (stock with profit, a bill, a GST sum) reads like a shop's till:
 * the answers sit on a lit board at the top and change while you write, and the form below is split into what it
 * is, how many, and how much. Nothing here is saved by itself: it only shows what the slip will say.
 */

/** "Stock − Sold": the two counts a meter of pieces can show, and the column that holds what is left. */
internal data class Meter(val whole: Column, val used: Column, val left: Column)

internal fun meterOf(p: AppPlan): Meter? = p.columns.firstNotNullOfOrNull { c ->
    val m = Regex("^\\s*([\\p{L}_][\\p{L}\\p{N}_]*)\\s*-\\s*([\\p{L}_][\\p{L}\\p{N}_]*)\\s*$").find(c.formula ?: return@firstNotNullOfOrNull null)
        ?: return@firstNotNullOfOrNull null
    val a = p.column(m.groupValues[1]); val b = p.column(m.groupValues[2])
    if (a != null && b != null && a.type == FieldType.NUMBER && b.type == FieldType.NUMBER && a.formula == null && b.formula == null) Meter(a, b, c) else null
}

/** Whether the form gets the board: it has answers worth watching. */
internal fun hasBoard(p: AppPlan) = p.kind == AppPlan.KIND_RECORDS && p.columns.count { it.formula != null } >= 1 && p.columns.size >= 4

/** The answer that matters most: the last worked-out amount (Profit after GST, Balance), else the last answer. */
private fun heroOf(p: AppPlan, meter: Meter?): Column? {
    val calc = p.columns.filter { it.formula != null && it.key != meter?.left?.key }
    return calc.lastOrNull { it.type == FieldType.MONEY } ?: calc.lastOrNull()
}

private val Good = Color(0xFF9CCFD1)     // lagoon, lit on the dark board
private val Bad = Color(0xFFFF9C9C)
private val Dim = Color(0xFFB5BDC4)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun LiveBoard(p: AppPlan, live: Map<String, String>, modifier: Modifier = Modifier) {
    // while the keyboard is up the board folds to one line, so the field being written stays in view
    val slim = WindowInsets.isImeVisible
    val meter = meterOf(p)
    val hero = heroOf(p, meter)
    val others = p.columns.filter { it.formula != null && it.key != hero?.key && it.key != meter?.left?.key }
    val anything = p.columns.any { it.formula == null && it.type in setOf(FieldType.NUMBER, FieldType.MONEY) && live[it.key].orEmpty().isNotBlank() }
    Column(
        modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.8f, stiffness = 400f))
            .clip(RoundedCornerShape(if (slim) 16.dp else 22.dp)).background(Ink.night)
            .padding(horizontal = 18.dp, vertical = if (slim) 10.dp else 14.dp),
    ) {
        if (slim) { SlimBoard(meter, hero, live, anything, hero != null && waiting(p, hero, live)); return@Column }
        if (meter != null) PieceMeter(meter, live)
        if (hero != null) {
            val v = live[hero.key].orEmpty()
            val d = (Values.parseMoney(v) ?: Values.parseNumber(v)).takeUnless { waiting(p, hero, live) }
            val neg = d != null && d < 0
            val tone by animateColorAsState(if (!anything || d == null) Dim else if (neg) Bad else Good, tween(400), label = "tone")
            Row(Modifier.fillMaxWidth().padding(top = if (meter != null) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(hero.name, style = MaterialTheme.typography.labelLarge, color = Dim)
                        AnimatedVisibility(neg && anything, enter = fadeIn(), exit = fadeOut()) {
                            Text("Loss", style = MaterialTheme.typography.labelSmall, color = Ink.night, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 8.dp).background(Bad, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
                        }
                    }
                    if (!anything) Text("Answers show here as you write", style = MaterialTheme.typography.bodySmall, color = Dim.copy(alpha = 0.7f))
                }
                FlipNumber(if (d == null || !anything) "—" else shown(hero, v), MaterialTheme.typography.headlineMedium.merge(Numbers).copy(fontWeight = FontWeight.Bold), tone)
            }
        }
        if (others.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                others.forEach { c ->
                    val v = live[c.key].orEmpty()
                    val d = (Values.parseMoney(v) ?: Values.parseNumber(v)).takeUnless { waiting(p, c, live) }
                    val tone = if (!anything || d == null) Dim else if (d < 0) Bad else Color.White
                    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Text(c.name, style = MaterialTheme.typography.labelSmall, color = Dim, maxLines = 1)
                        FlipNumber(if (d == null || !anything) "—" else shown(c, v), MaterialTheme.typography.titleMedium.merge(Numbers), tone)
                    }
                }
            }
        }
    }
}

/** The board on one line: the stock as a thin bar under the answer that matters most. */
@Composable
private fun SlimBoard(meter: Meter?, hero: Column?, live: Map<String, String>, anything: Boolean, heroWaiting: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (meter != null) {
            val whole = Values.parseNumber(live[meter.whole.key].orEmpty()) ?: 0.0
            val used = Values.parseNumber(live[meter.used.key].orEmpty()) ?: 0.0
            // both sides written before an answer: an empty one is not a zero
            val both = !live[meter.whole.key].isNullOrBlank() && !live[meter.used.key].isNullOrBlank()
            Text(meter.left.name, style = MaterialTheme.typography.labelMedium, color = Dim)
            androidx.compose.material3.Text(" " + if (both) com.novarise.offgridstudio.i18n.digits(Values.plain(whole - used)) else "—", style = MaterialTheme.typography.labelLarge.merge(Numbers),
                color = if (!both) Dim else if (used > whole && whole > 0) Bad else Good, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(14.dp))
        }
        Spacer(Modifier.weight(1f))
        if (hero != null) {
            val v = live[hero.key].orEmpty()
            val d = (Values.parseMoney(v) ?: Values.parseNumber(v)).takeUnless { heroWaiting }
            Text(hero.name, style = MaterialTheme.typography.labelMedium, color = Dim, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            FlipNumber(if (d == null || !anything) "—" else shown(hero, v), MaterialTheme.typography.titleLarge.merge(Numbers).copy(fontWeight = FontWeight.Bold),
                if (!anything || d == null) Dim else if (d < 0) Bad else Good)
        }
    }
    if (meter != null) {
        val whole = Values.parseNumber(live[meter.whole.key].orEmpty()) ?: 0.0
        val used = Values.parseNumber(live[meter.used.key].orEmpty()) ?: 0.0
        val share by animateFloatAsState(if (whole > 0) (used / whole).toFloat().coerceIn(0f, 1f) else 0f, spring(dampingRatio = 0.7f, stiffness = 160f), label = "slim")
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.14f))) {
            Box(Modifier.fillMaxWidth(share).height(4.dp).background(if (used > whole && whole > 0) Bad else Good))
        }
    }
}

/**
 * An answer still waiting for a field: below zero while a field it reads is empty ("Units used" before the current reading
 * is written shows −1200, a loss before the selling price). Shown as "—" until the field is filled, never as a false loss.
 */
private fun waiting(p: AppPlan, c: Column, live: Map<String, String>, seen: Set<String> = emptySet()): Boolean {
    val f = c.formula ?: return false
    val d = Values.parseMoney(live[c.key].orEmpty()) ?: Values.parseNumber(live[c.key].orEmpty()) ?: return false
    if (d >= 0) return false
    return Regex("[\\p{L}_][\\p{L}\\p{M}\\p{N}_]*").findAll(f).map { it.value }.filter { it !in seen }.any { k ->
        val col = p.columns.firstOrNull { it.key == k } ?: return@any false
        if (col.formula != null) waiting(p, col, live, seen + c.key) else live[k].isNullOrBlank()
    }
}

private fun shown(c: Column, v: String): String =
    if (Formula.isPercent(c)) (Values.parseNumber(v)?.let { Values.plain(it).let { t -> if ('.' in t) t.trimEnd('0').trimEnd('.') else t } } ?: v) + "%" else Values.display(c, v)

/**
 * The stock as pieces on a shelf: each sold one is lit, each left one an outline. More than 40 pieces, and each
 * mark stands for a share. When more are sold than there were, the shelf turns red and says so.
 */
@Composable
private fun PieceMeter(m: Meter, live: Map<String, String>) {
    val still = reducedMotion()
    val whole = Values.parseNumber(live[m.whole.key].orEmpty()) ?: 0.0
    val used = Values.parseNumber(live[m.used.key].orEmpty()) ?: 0.0
    val over = used > whole && whole > 0
    val share by animateFloatAsState(if (whole > 0) (used / whole).toFloat().coerceIn(0f, 1f) else 0f,
        if (still) tween(0) else spring(dampingRatio = 0.7f, stiffness = 160f), label = "share")
    val marks = if (whole in 1.0..40.0) whole.toInt() else 40
    val label = MaterialTheme.typography.labelLarge
    Row(verticalAlignment = Alignment.CenterVertically) {
        // name and number apart: the name is translated, the number only gets the language's digits
        Text(if (whole > 0) m.used.name else m.whole.name, style = label, color = Dim)
        if (whole > 0) androidx.compose.material3.Text(" " + com.novarise.offgridstudio.i18n.digits("${Values.plain(used)} / ${Values.plain(whole)}"),
            style = label.merge(Numbers), color = if (over) Bad else Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        if (whole > 0) {
            Text(m.left.name, style = label, color = Dim)
            androidx.compose.material3.Text(" " + com.novarise.offgridstudio.i18n.digits(Values.plain(whole - used)), style = label.merge(Numbers),
                color = if (over) Bad else Good, fontWeight = FontWeight.Bold)
        }
    }
    Spacer(Modifier.height(8.dp))
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (marks - 1)) / marks
        val lit = share * marks
        for (i in 0 until marks) {
            val x = i * (w + gap)
            val on = (lit - i).coerceIn(0f, 1f)
            val r = CornerRadius(minOf(w, size.height) * 0.3f)
            drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(x, 0f), Size(w, size.height), r, style = Stroke(1.dp.toPx()))
            if (on > 0f) {
                // each piece fills from the bottom, like stock taken off a shelf
                val h = size.height * on
                drawRoundRect(if (over) Bad else Good, Offset(x, size.height - h), Size(w, h), r)
            }
        }
    }
    AnimatedVisibility(over, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Text("${tr(m.used.name)} is more than ${tr(m.whole.name)}", style = MaterialTheme.typography.bodySmall, color = Bad, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Which part of the form a column belongs to. */
internal enum class Part(val label: String) { WHAT("What"), COUNT("How many"), MONEY("Money"), MORE("More") }

internal fun partOf(c: Column): Part = when (c.type) {
    FieldType.NUMBER -> if (Formula.isPercentName(c.name)) Part.MONEY else Part.COUNT
    FieldType.MONEY -> Part.MONEY
    FieldType.DATE, FieldType.CHECK -> Part.MORE
    else -> Part.WHAT
}

/** A part's heading on the form: a short quiet label. */
@Composable
internal fun PartHeading(n: Int, part: Part) {
    Text(part.label, style = MaterialTheme.typography.labelLarge, color = Ink.brand, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, top = if (n == 1) 0.dp else 14.dp, bottom = 2.dp))
}

/** Taps that fill a field: the usual GST rates, and what was written last time. */
@Composable
internal fun QuickFills(c: Column, value: String, last: String?, onPick: (String) -> Unit) {
    val rates = if (Formula.isPercentName(c.name) && c.name.lowercase().let { "gst" in it || "tax" in it }) listOf("5", "12", "18", "28") else emptyList()
    val lastShown = last?.takeIf { it.isNotBlank() && value.isBlank() && it !in rates }
    if (rates.isEmpty() && lastShown == null) return
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 2.dp, bottom = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        rates.forEach { r ->
            val on = value.trim() == r
            Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) Ink.brand else Ink.brandSoft).focusProperties { canFocus = false }.pressable({ onPick(r) }).padding(horizontal = 12.dp, vertical = 5.dp)) {
                androidx.compose.material3.Text("$r%", color = if (on) Color.White else Ink.brand, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (lastShown != null) {
            Box(Modifier.clip(RoundedCornerShape(50)).border(1.dp, Ink.line, RoundedCornerShape(50)).focusProperties { canFocus = false }.pressable({ onPick(lastShown) }).padding(horizontal = 12.dp, vertical = 5.dp)) {
                Text("Last time: ${Values.display(c, lastShown)}", color = Ink.soft, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** − and + beside a count, so 45 can become 46 without the keyboard. */
@Composable
internal fun Nudge(value: String, onChange: (String) -> Unit) {
    val n = Values.parseNumber(value) ?: 0.0
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("−" to -1.0, "+" to 1.0).forEach { (t, step) ->
            Box(Modifier.size(34.dp).clip(CircleShape).background(if (step > 0) Ink.brand else Ink.brandSoft)
                // a tap target only: the keyboard's Next key passes over it to the following field
                .focusProperties { canFocus = false }
                .pressable({ onChange(Values.plain(maxOf(0.0, n + step))) }), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Text(t, color = if (step > 0) Color.White else Ink.brand, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    style = Handwriting.copy(fontSize = 18.sp))
            }
        }
    }
}
