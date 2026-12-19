package com.novarise.offgridstudio.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Kinds of field a ready-made part can hold. */
enum class FieldType(val label: String) {
    TEXT("Text"),
    MONEY("Amount (₹)"),
    NUMBER("Number"),
    DATE("Date"),
    PHONE("Phone"),
    CHECK("Yes / No"),
    /** A dropdown: pick one of the column's options. */
    CHOICE("Choice"),
    /** A photo taken with the camera or picked from the gallery, kept inside the app. */
    PHOTO("Photo");

    companion object {
        fun of(s: String) = entries.firstOrNull { it.name == s } ?: TEXT
    }
}

data class Column(
    val key: String,
    val name: String,
    val type: FieldType,
    val required: Boolean = false,
    /** A calculated column: arithmetic over other columns' keys ("stock - sold"). See engine/Formula.kt. */
    val formula: String? = null,
    /** The choices of a dropdown (CHOICE) column, in the order they are shown. */
    val options: List<String> = emptyList(),
    /** What a new entry starts with ("18" for GST %), until it is changed. */
    val default: String? = null,
) {
    fun toJson() = JSONObject().put("key", key).put("name", name).put("type", type.name).put("required", required)
        .apply { if (formula != null) put("formula", formula) }
        .apply { if (options.isNotEmpty()) put("options", JSONArray(options)) }
        .apply { if (default != null) put("default", default) }

    companion object {
        fun fromJson(o: JSONObject) = Column(
            key = o.getString("key"),
            name = o.getString("name"),
            type = FieldType.of(o.optString("type")),
            required = o.optBoolean("required", false),
            formula = o.optString("formula").ifEmpty { null },
            options = o.optJSONArray("options")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
            default = o.optString("default").ifEmpty { null },
        )

        fun keyFor(name: String, taken: Collection<String>): String {
            val base = name.lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F\\u0C80-\\u0CFF]+"), "_").trim('_').ifEmpty { "field" }
            var k = base
            var i = 2
            while (k in taken) k = base + "_" + i++
            return k
        }
    }
}

data class Reminder(val dateKey: String, val daysBefore: Int = 1, /** 1-31: rings on this day of every month instead ("fees on the 5th"). */ val monthDay: Int = 0) {
    fun toJson() = JSONObject().put("dateKey", dateKey).put("daysBefore", daysBefore).put("monthDay", monthDay)

    companion object {
        fun fromJson(o: JSONObject?) = o?.let { Reminder(it.optString("dateKey", ""), it.optInt("daysBefore", 1), it.optInt("monthDay", 0).coerceIn(0, 31)) }
    }
}

/** A sound the owner taught the app, kept as a numeric fingerprint of each example. */
data class SoundTrigger(
    val id: String,
    val name: String,
    val message: String,
    val examples: List<FloatArray>,
    val threshold: Float,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("message", message).put("threshold", threshold.toDouble())
        .put("examples", JSONArray().apply {
            examples.forEach { ex -> put(JSONArray().apply { ex.forEach { put(it.toDouble()) } }) }
        })

    companion object {
        fun fromJson(o: JSONObject): SoundTrigger {
            val ex = o.getJSONArray("examples")
            return SoundTrigger(
                id = o.getString("id"),
                name = o.getString("name"),
                message = o.optString("message"),
                threshold = o.optDouble("threshold", 0.9).toFloat(),
                examples = (0 until ex.length()).map { i ->
                    val a = ex.getJSONArray(i); FloatArray(a.length()) { a.getDouble(it).toFloat() }
                },
            )
        }
    }
}

/**
 * The app plan: the language engine never writes program code, it only fills this short,
 * fixed format. The phone then builds the app from tested parts.
 */
data class AppPlan(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val columns: List<Column>,
    val totalKey: String? = null,
    val reminder: Reminder? = null,
    val nfc: Boolean = false,
    val lock: Boolean = false,
    val triggers: List<SoundTrigger> = emptyList(),
    val source: String = "voice",
    val createdAt: Long = System.currentTimeMillis(),
    /** The total written at the bottom of the scanned register pages, if there was one. */
    val registerTotal: Double? = null,
    /** The app also makes a one-page site from its entries: a file that opens in any browser, no internet. */
    val site: Boolean = false,
    /** A line about the shop or class, and a phone to call, shown at the top of the page. */
    val siteAbout: String = "",
    val sitePhone: String = "",
    /** While an entry is written, show the earlier ones like it: what was paid, when, and how often. */
    val recall: Boolean = false,
    /** What sort of app: "records" (a register), or a tool: "calculator", "counter", "timer", "quiz", "checklist". */
    val kind: String = KIND_RECORDS,
    /** A timer's countdown in seconds; 0 is a stopwatch. */
    val seconds: Int = 0,
    /** A checklist whose ticks clear every morning. */
    val daily: Boolean = false,
) {
    /** Tools work by themselves on their own panel; their entries are what was saved from it. */
    val isTool: Boolean get() = kind == KIND_CALCULATOR || kind == KIND_COUNTER || kind == KIND_TIMER

    fun column(key: String?) = columns.firstOrNull { it.key == key }
    // a dropdown names the entry as well as a text column does ("T-shirt")
    val titleColumn: Column? get() = columns.firstOrNull { it.type == FieldType.TEXT || it.type == FieldType.CHOICE } ?: columns.firstOrNull()
    val subtitleColumn: Column? get() = columns.filter { it.type == FieldType.TEXT || it.type == FieldType.CHOICE }.getOrNull(1)
    val dateColumn: Column? get() = column(reminder?.dateKey) ?: columns.firstOrNull { it.type == FieldType.DATE }
    val doneColumn: Column? get() = columns.firstOrNull { it.type == FieldType.CHECK }
    /** Dates are things to get done by (a reminder, or a tick to finish them); otherwise they only say when it happened. */
    val datesAreDue: Boolean get() = reminder != null || doneColumn != null

    /** Parts the plan uses, as shown to the user while the app is assembled. */
    fun parts(): List<String> = buildList {
        when (kind) {
            KIND_CALCULATOR -> add("Calculator")
            KIND_COUNTER -> add("Counter")
            KIND_TIMER -> add(if (seconds > 0) "Countdown timer" else "Stopwatch")
            KIND_QUIZ -> add("Quiz practice")
            KIND_CHECKLIST -> add(if (daily) "Checklist, clears every morning" else "Checklist")
        }
        add("List")
        if (!isTool) add("Form")
        if (columns.any { it.type == FieldType.DATE }) add("Date")
        if (totalKey != null) add("Total")
        if (reminder != null) add("Reminder")
        if (nfc) add("NFC tag")
        if (lock) add("Fingerprint")
        if (columns.any { it.type == FieldType.PHONE }) add("Phone")
        if (triggers.isNotEmpty()) add("Sound trigger")
        if (site) add("Web page")
        if (recall) add("Similar entries")
        add("Search")
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("app", name)
        .put("columns", JSONArray().apply { columns.forEach { put(it.toJson()) } })
        .put("total", totalKey ?: JSONObject.NULL)
        .put("reminder", reminder?.toJson() ?: JSONObject.NULL)
        .put("open_with", if (nfc) "nfc_tag" else JSONObject.NULL)
        .put("lock", if (lock) "fingerprint" else JSONObject.NULL)
        .put("triggers", JSONArray().apply { triggers.forEach { put(it.toJson()) } })
        .put("source", source)
        .put("createdAt", createdAt)
        .put("registerTotal", registerTotal ?: JSONObject.NULL)
        .put("site", site).put("siteAbout", siteAbout).put("sitePhone", sitePhone)
        .put("recall", recall)
        .put("kind", kind).put("seconds", seconds).put("daily", daily)

    /** The short plan text shown to the user, without internal ids. */
    fun planText(): String {
        val o = JSONObject()
            .put("app", name)
            .put("columns", JSONArray().apply {
                columns.forEach { put(JSONObject().put("name", it.name).put("type", it.type.name.lowercase())) }
            })
        totalKey?.let { o.put("total", column(it)?.name) }
        reminder?.let { r -> o.put("reminder", if (r.monthDay > 0) JSONObject().put("every_month_on", r.monthDay) else JSONObject().put("column", column(r.dateKey)?.name).put("days_before", r.daysBefore)) }
        if (nfc) o.put("open_with", "nfc_tag")
        if (lock) o.put("lock", "fingerprint")
        if (site) o.put("web_page", true)
        if (recall) o.put("similar_entries", true)
        if (kind != KIND_RECORDS) o.put("kind", kind)
        if (seconds > 0) o.put("countdown_seconds", seconds)
        if (daily) o.put("clears_daily", true)
        // shown to people: a plain "/" in names such as "Profit / Loss" (still valid JSON)
        return o.toString(2).replace("\\/", "/")
    }

    companion object {
        fun fromJson(o: JSONObject): AppPlan {
            val cols = o.getJSONArray("columns")
            val trig = o.optJSONArray("triggers") ?: JSONArray()
            return AppPlan(
                id = o.getString("id"),
                name = o.getString("app"),
                columns = (0 until cols.length()).map { Column.fromJson(cols.getJSONObject(it)) },
                totalKey = o.optString("total").takeIf { !o.isNull("total") && it.isNotEmpty() },
                reminder = if (o.isNull("reminder")) null else Reminder.fromJson(o.optJSONObject("reminder")),
                nfc = o.optString("open_with") == "nfc_tag",
                lock = o.optString("lock") == "fingerprint",
                triggers = (0 until trig.length()).map { SoundTrigger.fromJson(trig.getJSONObject(it)) },
                source = o.optString("source", "voice"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                registerTotal = if (o.isNull("registerTotal")) null else o.optDouble("registerTotal").takeIf { !it.isNaN() },
                site = o.optBoolean("site", false),
                siteAbout = o.optString("siteAbout"),
                sitePhone = o.optString("sitePhone"),
                recall = o.optBoolean("recall", false),
                kind = o.optString("kind").ifEmpty { KIND_RECORDS },
                seconds = o.optInt("seconds", 0),
                daily = o.optBoolean("daily", false),
            )
        }

        const val KIND_RECORDS = "records"
        const val KIND_CALCULATOR = "calculator"
        const val KIND_COUNTER = "counter"
        const val KIND_TIMER = "timer"
        const val KIND_QUIZ = "quiz"
        const val KIND_CHECKLIST = "checklist"
    }
}

data class Record(
    val id: String = UUID.randomUUID().toString(),
    val values: Map<String, String>,
    val tagId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    operator fun get(key: String?) = key?.let { values[it] }.orEmpty()

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("values", JSONObject().apply { values.forEach { (k, v) -> put(k, v) } })
        .put("tag", tagId ?: JSONObject.NULL)
        .put("createdAt", createdAt).put("updatedAt", updatedAt)

    companion object {
        fun fromJson(o: JSONObject): Record {
            val v = o.getJSONObject("values")
            return Record(
                id = o.getString("id"),
                values = v.keys().asSequence().associateWith { v.getString(it) },
                tagId = if (o.isNull("tag")) null else o.optString("tag").ifEmpty { null },
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
            )
        }
    }
}

/** One built app on the phone: its current plan, earlier plans (for going back) and its data. */
data class BuiltApp(
    val plan: AppPlan,
    val records: List<Record>,
    val history: List<AppPlan> = emptyList(),
    val lastReport: List<TestResult> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("plan", plan.toJson())
        .put("records", JSONArray().apply { records.forEach { put(it.toJson()) } })
        .put("history", JSONArray().apply { history.forEach { put(it.toJson()) } })
        .put("report", JSONArray().apply { lastReport.forEach { put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject): BuiltApp {
            val r = o.getJSONArray("records")
            val h = o.optJSONArray("history") ?: JSONArray()
            val t = o.optJSONArray("report") ?: JSONArray()
            return BuiltApp(
                plan = AppPlan.fromJson(o.getJSONObject("plan")),
                records = (0 until r.length()).map { Record.fromJson(r.getJSONObject(it)) },
                history = (0 until h.length()).map { AppPlan.fromJson(h.getJSONObject(it)) },
                lastReport = (0 until t.length()).map { TestResult.fromJson(t.getJSONObject(it)) },
            )
        }
    }
}

data class TestResult(val name: String, val passed: Boolean, val detail: String) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("passed", passed).put("detail", detail)

    companion object {
        fun fromJson(o: JSONObject) = TestResult(o.getString("name"), o.getBoolean("passed"), o.optString("detail"))
    }
}
