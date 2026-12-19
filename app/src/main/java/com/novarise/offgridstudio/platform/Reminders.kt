package com.novarise.offgridstudio.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.novarise.offgridstudio.MainActivity
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.R
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Values
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Due-date reminders. They are set on the phone's alarm clock, so they fire with no internet and the app closed. */
object Reminders {
    const val CHANNEL = "reminders"
    private val remindAt: LocalTime = LocalTime.of(9, 0)

    fun createChannel(c: Context) {
        val ch = NotificationChannel(CHANNEL, "Due-date reminders", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "Reminders set by your Offgrid Studio apps"
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun requestCode(recordId: String) = recordId.hashCode()

    /** Names one reminder: the entry, its due date and how early. A new due date is a new reminder. */
    fun keyFor(app: BuiltApp, r: Record): String? {
        repeatFor(app, r)?.let { (next, _) -> return "${r.id}@again@$next" }
        val rem = app.plan.reminder ?: return null
        if (rem.monthDay > 0) return "${r.id}@month@" + java.time.Instant.ofEpochMilli(nextMonthly(rem.monthDay)).atZone(ZoneId.systemDefault()).toLocalDate()
        val col = app.plan.column(rem.dateKey) ?: return null
        return "${r.id}@${r[col.key]}@${rem.daysBefore}"
    }

    private fun shown(c: Context) = c.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    fun wasShown(c: Context, key: String) = shown(c).getBoolean(key, false)
    fun markShown(c: Context, key: String) = shown(c).edit().putBoolean(key, true).apply()

    /**
     * When the reminder for this record should ring, or null if it has none.
     * A reminder whose time has passed rings a minute later only when [catchUp] (the person just saved the entry);
     * rescheduling after a restart, an update or an app change never rings it again.
     */
    /**
     * "Remind me of what I paid": for the newest of a run of like payments (petrol every month), the day it is
     * likely due again and what was paid before. Only the newest one carries it, so a run rings once.
     */
    fun repeatFor(app: BuiltApp, r: Record, today: LocalDate = LocalDate.now()): Pair<LocalDate, com.novarise.offgridstudio.engine.Similar.Recall>? {
        if (!app.plan.recall) return null
        val title = app.plan.titleColumn?.let { r[it.key] }.orEmpty()
        val rc = com.novarise.offgridstudio.engine.Similar.recall(app.plan, app.records, title, today = today) ?: return null
        if (rc.matches.firstOrNull()?.id != r.id) return null
        val next = rc.nextDate?.takeIf { !it.isBefore(today) } ?: return null
        return next to rc
    }

    fun whenFor(app: BuiltApp, r: Record, today: LocalDate = LocalDate.now(), catchUp: Boolean = false): Long? {
        repeatFor(app, r, today)?.let { (next, _) ->
            val at = next.minusDays(1).atTime(remindAt).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val now = System.currentTimeMillis()
            return if (at < now) (if (catchUp) now + 60_000 else null) else at
        }
        val rem = app.plan.reminder ?: return null
        if (rem.monthDay > 0) {
            // every month on that day, for the entries not ticked as paid or done
            app.plan.doneColumn?.let { if (r[it.key] == "yes") return null }
            return nextMonthly(rem.monthDay)
        }
        val col = app.plan.column(rem.dateKey) ?: return null
        val due = runCatching { LocalDate.parse(r[col.key]) }.getOrNull() ?: return null
        if (due.isBefore(today)) return null
        app.plan.doneColumn?.let { if (r[it.key] == "yes") return null }
        val at = due.minusDays(rem.daysBefore.toLong()).atTime(remindAt).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        // already past the reminder time but not yet due: remind in a minute, once, if the entry was just saved
        return if (at < now) (if (catchUp) now + 60_000 else null) else at
    }

    /** The next time a "every month on the [day]th" reminder rings: 9 am that day, this month or the next. Day 31 in a short month rings on its last day. */
    fun nextMonthly(day: Int, now: java.time.ZonedDateTime = java.time.ZonedDateTime.now()): Long {
        fun on(m: java.time.YearMonth) = m.atDay(day.coerceIn(1, m.lengthOfMonth())).atTime(remindAt).atZone(now.zone)
        val ym = java.time.YearMonth.from(now)
        val here = on(ym)
        return (if (here.isAfter(now)) here else on(ym.plusMonths(1))).toInstant().toEpochMilli()
    }

    fun schedule(c: Context, app: BuiltApp, r: Record, catchUp: Boolean = false) {
        cancel(c, r.id)
        val key = keyFor(app, r) ?: return
        if (wasShown(c, key)) return
        val at = whenFor(app, r, catchUp = catchUp) ?: return
        val tr = { s: String -> com.novarise.offgridstudio.i18n.tr(s) }
        val title = app.plan.titleColumn?.let { r[it.key] }.orEmpty().ifBlank { tr("An entry") }
        val dateCol = app.plan.column(app.plan.reminder?.dateKey)
        val sub = app.plan.subtitleColumn?.let { r[it.key] }.orEmpty()
        val amount = app.plan.column(app.plan.totalKey)?.let { col -> Values.parseMoney(r[col.key])?.let { " · ${tr(col.name)} ${Values.rupees(it)}" } }.orEmpty()
        val again = repeatFor(app, r)
        val monthly = app.plan.reminder?.monthDay?.takeIf { it > 0 }
        val text = if (monthly != null) listOf(sub, tr("Due this month")).filter { it.isNotBlank() }.joinToString(" · ") + amount
        else if (again != null) com.novarise.offgridstudio.engine.Similar.describe(again.second).joinToString(". ")
        else listOf(sub, dateCol?.let { "${tr(it.name)} ${Values.displayDate(r[it.key])}" }).filter { !it.isNullOrBlank() }.joinToString(" · ") + amount
        val i = Intent(c, ReminderReceiver::class.java)
            .putExtra("title", "$title — ${tr(app.plan.name)}")
            .putExtra("key", key)
            .putExtra("text", text)
            .putExtra("appId", app.plan.id)
            .putExtra("recordId", r.id)
        val pi = PendingIntent.getBroadcast(c, requestCode(r.id), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    fun cancel(c: Context, recordId: String) {
        val pi = PendingIntent.getBroadcast(c, requestCode(recordId), Intent(c, ReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (pi != null) { c.getSystemService(AlarmManager::class.java).cancel(pi); pi.cancel() }
    }

    fun scheduleApp(c: Context, app: BuiltApp) = app.records.forEach { schedule(c, app, it) }

    fun rescheduleAll(c: Context) {
        val store = (c.applicationContext as OffgridApp).store
        store.apps.value.forEach { scheduleApp(c, it) }
    }

    fun nextReminder(app: BuiltApp): Pair<Record, Long>? =
        app.records.mapNotNull { r -> whenFor(app, r)?.let { r to it } }.minByOrNull { it.second }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        // an app installed on its own (made with "Get app") reminds from there: don't ring twice
        val appId = intent.getStringExtra("appId")
        if (appId != null && !Standalone.isCopy(context) &&
            Cloner.isInstalled(context, CloneApk.packageFor(context.packageName, appId))) return
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("appId", intent.getStringExtra("appId"))
            .putExtra("recordId", intent.getStringExtra("recordId"))
        val pi = PendingIntent.getActivity(context, intent.getStringExtra("recordId").hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, Reminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(intent.getStringExtra("title"))
            .setContentText(intent.getStringExtra("text"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(intent.getStringExtra("recordId").hashCode(), n)
        intent.getStringExtra("key")?.let { Reminders.markShown(context, it) }
        // a monthly reminder sets itself again for next month
        runCatching {
            val store = (context.applicationContext as OffgridApp).store
            store.apps.value.firstOrNull { it.plan.id == appId && (it.plan.reminder?.monthDay ?: 0) > 0 }?.let { app ->
                app.records.firstOrNull { it.id == intent.getStringExtra("recordId") }?.let { Reminders.schedule(context, app, it) }
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Reminders.rescheduleAll(context)
    }
}
