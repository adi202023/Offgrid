package com.novarise.offgridstudio.platform

import android.content.Context
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.data.BuiltApp
import org.json.JSONObject

/**
 * A copy of Offgrid Studio made by "Install as separate app" carries one built app inside it.
 * That copy opens straight into the app, keeps its own entries, and is changed from inside itself.
 */
object Standalone {
    private var checked = false
    private var id: String? = null

    /** The id of the one app this copy runs, or null in Offgrid Studio itself. Puts the app in place on first launch. */
    @Synchronized
    fun appId(ctx: Context): String? {
        if (checked) return id
        checked = true
        val text = runCatching { ctx.assets.open("standalone_app.json").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            ?: return null
        val app = runCatching { BuiltApp.fromJson(JSONObject(text)) }.getOrNull() ?: return null
        val store = (ctx.applicationContext as OffgridApp).store
        // first launch: put the app in place. After an update from Offgrid Studio (a new payload): take its
        // latest plan and any entries this copy doesn't have yet, keeping everything written in the copy.
        val prefs = ctx.getSharedPreferences("standalone", Context.MODE_PRIVATE)
        val stamp = text.length.toString() + ":" + text.hashCode()
        val have = store.get(app.plan.id)
        if (have == null) store.save(app)
        else if (prefs.getString("applied", null) != stamp) {
            val ids = have.records.map { it.id }.toHashSet()
            val plan = app.plan
            store.save(
                have.copy(
                    plan = plan,
                    records = have.records + app.records.filter { it.id !in ids },
                    history = if (have.plan != plan) (listOf(have.plan) + have.history).take(10) else have.history,
                ),
            )
        }
        prefs.edit().putString("applied", stamp).apply()
        id = app.plan.id
        return id
    }

    fun isCopy(ctx: Context) = appId(ctx) != null
}
