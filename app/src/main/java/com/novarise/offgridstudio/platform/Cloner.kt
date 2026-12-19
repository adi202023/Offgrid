package com.novarise.offgridstudio.platform

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.novarise.offgridstudio.data.BuiltApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * "Install as separate app": turns a built app into its own app on the phone, with its own icon in the
 * app drawer, its own entries, and its own editor. Works with no internet.
 */
object Cloner {
    private const val ACTION = "com.novarise.offgridstudio.CLONE_INSTALLED"

    sealed class Outcome {
        data class Installed(val pkg: String) : Outcome()
        data object NeedsPermission : Outcome()
        data object Cancelled : Outcome()
        data class Failed(val reason: String) : Outcome()
    }

    fun packageFor(ctx: Context, app: BuiltApp) = CloneApk.packageFor(basePackage(ctx), app.plan.id)

    /** Offgrid Studio's own package, also from inside a copy. */
    private fun basePackage(ctx: Context) = ctx.packageName.substringBefore(".app.a")

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    /** The settings page where the owner allows Offgrid Studio to install apps (asked once). */
    fun permissionIntent(ctx: Context) =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))

    fun isInstalled(ctx: Context, pkg: String) =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    /** Opens Android's own "uninstall this app?" question for a separate app. */
    fun uninstall(ctx: Context, pkg: String) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Copies on the phone (package, name) whose app is no longer in Offgrid Studio. */
    fun leftovers(ctx: Context, appIds: List<String>): List<Pair<String, String>> = runCatching {
        val base = basePackage(ctx)
        val mine = appIds.map { CloneApk.packageFor(base, it) }.toSet()
        val pm = ctx.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct()
            .filter { it.startsWith("$base.app.a") && it !in mine }
            .map { it to runCatching { pm.getApplicationLabel(pm.getApplicationInfo(it, 0)).toString() }.getOrDefault(it) }
    }.getOrDefault(emptyList())

    fun launch(ctx: Context, pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    suspend fun install(ctx: Context, app: BuiltApp, progress: (Float) -> Unit): Outcome {
        if (!canInstall(ctx)) return Outcome.NeedsPermission
        val info = ctx.applicationInfo
        if (!info.splitSourceDirs.isNullOrEmpty()) return Outcome.Failed("This copy of Offgrid Studio was installed in parts and can't be copied.")
        val pkg = packageFor(ctx, app)
        val dir = File(ctx.cacheDir, "clone").apply { deleteRecursively(); mkdirs() }
        val apk = File(dir, "app.apk")
        return try {
            // the copy's own icon: the launcher icon's two layers are pointed at pictures drawn for this app
            val icon = withContext(Dispatchers.Default) {
                fun path(id: Int) = android.util.TypedValue().also { ctx.resources.getValue(id, it, true) }.string.toString()
                fun png(name: String) = name.substringBeforeLast('.') + ".png"
                val bg = path(com.novarise.offgridstudio.R.drawable.ic_launcher_background)
                val fg = path(com.novarise.offgridstudio.R.drawable.ic_launcher_foreground)
                mapOf(
                    bg to (png(bg) to AppIcon.png(AppIcon.background(app.plan))),
                    fg to (png(fg) to AppIcon.png(AppIcon.foreground(app.plan))),
                )
            }
            withContext(Dispatchers.IO) {
                CloneApk.make(
                    source = File(info.sourceDir), out = apk,
                    oldPkg = ctx.packageName, newPkg = pkg, label = app.plan.name,
                    payload = app.toJson().toString(),
                    keyDer = ctx.assets.open("clone_key.der").use { it.readBytes() },
                    certDer = ctx.assets.open("clone_cert.der").use { it.readBytes() },
                    progress = { progress(it * 0.85f) },
                    arscSwap = icon.mapValues { it.value.first },
                    extra = icon.values.associate { it.first to it.second },
                )
            }
            val session = withContext(Dispatchers.IO) { write(ctx, apk, pkg) { progress(0.85f + it * 0.15f) } }
            commit(ctx, session, pkg)
        } catch (e: Throwable) {
            Outcome.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun write(ctx: Context, apk: File, pkg: String, progress: (Float) -> Unit): Int {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(pkg)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { input ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        progress(done.toFloat() / apk.length())
                    }
                }
                s.fsync(out)
            }
        }
        return id
    }

    /** Hands the APK to Android; the phone asks the owner "Install?" and the answer comes back here. */
    private suspend fun commit(ctx: Context, sessionId: Int, pkg: String): Outcome = suspendCancellableCoroutine { cont ->
        val app = ctx.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != sessionId) return
                when (val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        @Suppress("DEPRECATION")
                        val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                        if (confirm != null) app.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    else -> {
                        runCatching { app.unregisterReceiver(this) }
                        if (!cont.isActive) return
                        cont.resume(
                            when (status) {
                                PackageInstaller.STATUS_SUCCESS -> Outcome.Installed(pkg)
                                PackageInstaller.STATUS_FAILURE_ABORTED -> Outcome.Cancelled
                                else -> Outcome.Failed(i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed ($status)")
                            },
                        )
                    }
                }
            }
        }
        ContextCompat.registerReceiver(app, receiver, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        cont.invokeOnCancellation { runCatching { app.unregisterReceiver(receiver) } }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val pending = PendingIntent.getBroadcast(app, sessionId, Intent(ACTION).setPackage(app.packageName), flags)
        app.packageManager.packageInstaller.openSession(sessionId).use { it.commit(pending.intentSender) }
    }
}
