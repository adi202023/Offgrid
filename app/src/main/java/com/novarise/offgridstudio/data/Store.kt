package com.novarise.offgridstudio.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/**
 * Keeps every built app and its entries in the phone's private storage, one file per app.
 * Writes go to a temporary file first and are then swapped in, so a crash never leaves half a file.
 */
class Store(context: Context) {

    private val dir = File(context.filesDir, "apps").apply { mkdirs() }
    private val _apps = MutableStateFlow(loadAll())
    val apps: StateFlow<List<BuiltApp>> = _apps.asStateFlow()

    private fun loadAll(): List<BuiltApp> =
        (dir.listFiles { f -> f.extension == "json" } ?: emptyArray())
            .mapNotNull { f -> runCatching { BuiltApp.fromJson(JSONObject(f.readText())) }.getOrNull() }
            .sortedByDescending { it.plan.createdAt }

    fun get(id: String): BuiltApp? = _apps.value.firstOrNull { it.plan.id == id }

    @Synchronized
    fun save(given: BuiltApp) {
        // calculated columns are worked out here, so every screen, total and export sees the results
        val app = if (given.plan.columns.any { it.formula != null })
            given.copy(records = given.records.map { com.novarise.offgridstudio.engine.Formula.fill(given.plan, it) }) else given
        val f = File(dir, app.plan.id + ".json")
        val tmp = File(dir, app.plan.id + ".tmp")
        tmp.writeText(app.toJson().toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        _apps.value = (_apps.value.filter { it.plan.id != app.plan.id } + app).sortedByDescending { it.plan.createdAt }
    }

    @Synchronized
    fun delete(id: String) {
        File(dir, "$id.json").delete()
        _apps.value = _apps.value.filter { it.plan.id != id }
    }

    fun upsertRecord(appId: String, record: Record) {
        val app = get(appId) ?: return
        val exists = app.records.any { it.id == record.id }
        val recs = if (exists) app.records.map { if (it.id == record.id) record.copy(updatedAt = System.currentTimeMillis()) else it }
        else app.records + record
        save(app.copy(records = recs))
    }

    fun deleteRecord(appId: String, recordId: String): Pair<Record, Int>? {
        val app = get(appId) ?: return null
        val i = app.records.indexOfFirst { it.id == recordId }
        if (i < 0) return null
        save(app.copy(records = app.records.filterIndexed { j, _ -> j != i }))
        return app.records[i] to i
    }

    fun restoreRecord(appId: String, record: Record, index: Int) {
        val app = get(appId) ?: return
        val recs = app.records.toMutableList().apply { add(index.coerceIn(0, size), record) }
        save(app.copy(records = recs))
    }

    /** Applies a new plan and keeps the old one, so the change can be undone. Entries are never touched. */
    fun applyPlan(appId: String, plan: AppPlan, report: List<TestResult>) {
        val app = get(appId) ?: return
        save(app.copy(plan = plan, history = (listOf(app.plan) + app.history).take(10), lastReport = report))
    }

    fun undoPlan(appId: String): AppPlan? {
        val app = get(appId) ?: return null
        val prev = app.history.firstOrNull() ?: return null
        save(app.copy(plan = prev, history = app.history.drop(1)))
        return prev
    }

    fun findByTag(tagId: String): Pair<BuiltApp, Record>? {
        _apps.value.forEach { a -> a.records.firstOrNull { it.tagId == tagId }?.let { return a to it } }
        return null
    }
}
