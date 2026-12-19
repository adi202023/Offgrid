package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.data.Reminder

/** Turns a checked register page into an app plan plus the entries already written in it. */
object Factory {

    /** A name for the app from the register's own columns. */
    fun suggestName(scan: ScanResult): String {
        val names = scan.columns.joinToString(" ") { it.name.lowercase() }
        return when {
            listOf("blouse", "kurta", "shirt", "suit").any { w -> scan.rows.any { r -> r.any { it.text.lowercase().contains(w) } } } -> "Tailor Orders"
            listOf("fee", "फीस", "ಶುಲ್ಕ").any { it in names } -> "Tuition Fees"
            listOf("rent", "किराया", "ಬಾಡಿಗೆ").any { it in names } -> "Rent Book"
            listOf("qty", "quantity", "मात्रा", "ಪ್ರಮಾಣ").any { it in names } -> "Stock List"
            listOf("balance", "due", "बाकी", "ಬಾಕಿ").any { it in names } -> "Order Book"
            else -> "My Register"
        }
    }

    fun fromScan(scan: ScanResult, name: String, remind: Boolean): Pair<AppPlan, List<Record>> {
        val taken = mutableSetOf<String>()
        val cols = scan.columns.mapIndexed { i, c ->
            Column(Column.keyFor(c.name, taken).also { taken += it }, c.name, c.type, required = i == 0)
        }
        val date = cols.firstOrNull { it.type == FieldType.DATE }
        val totalKey = scan.totalColumn?.let { cols.getOrNull(it) }?.takeIf { it.type == FieldType.MONEY }?.key
            ?: cols.firstOrNull { it.type == FieldType.MONEY }?.key
        val plan = AppPlan(
            name = name.trim().ifBlank { suggestName(scan) },
            columns = cols,
            totalKey = totalKey,
            reminder = if (remind && date != null) Reminder(date.key, 1) else null,
            source = "scan",
            registerTotal = scan.writtenTotal,
        )
        val now = System.currentTimeMillis()
        val records = scan.rows.mapIndexed { i, row ->
            Record(
                values = cols.mapIndexed { c, col -> col.key to Values.clean(col, row.getOrNull(c)?.text.orEmpty()) }.toMap(),
                createdAt = now + i, updatedAt = now + i,
            )
        }
        return plan to records
    }
}
