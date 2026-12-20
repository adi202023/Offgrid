package com.novarise.offgridstudio

import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavGraphBuilder
import com.novarise.offgridstudio.ui.components.LocalRouteScope
import com.novarise.offgridstudio.ui.components.LocalShared
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.platform.NfcBus
import com.novarise.offgridstudio.platform.Reminders
import com.novarise.offgridstudio.platform.Speaker
import com.novarise.offgridstudio.ui.screens.AppScreen
import com.novarise.offgridstudio.ui.screens.BuildScreen
import com.novarise.offgridstudio.ui.screens.HomeScreen
import com.novarise.offgridstudio.ui.screens.RecordScreen
import com.novarise.offgridstudio.ui.screens.ReportScreen
import com.novarise.offgridstudio.ui.screens.ReviewScreen
import com.novarise.offgridstudio.ui.screens.ScanScreen
import com.novarise.offgridstudio.ui.screens.TeachScreen
import com.novarise.offgridstudio.ui.screens.VoiceScreen
import com.novarise.offgridstudio.ui.theme.Ink
import com.novarise.offgridstudio.ui.theme.OffgridTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Shows a short message at the bottom; optional action (e.g. Undo). */
class Notifier(private val host: SnackbarHostState, private val scope: kotlinx.coroutines.CoroutineScope) {
    fun show(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val r = host.showSnackbar(com.novarise.offgridstudio.i18n.tr(text), action?.let { com.novarise.offgridstudio.i18n.tr(it) }, withDismissAction = false, duration = if (action != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }
}

val LocalNotify = staticCompositionLocalOf<Notifier> { error("no notifier") }
val LocalSpeaker = staticCompositionLocalOf<Speaker> { error("no speaker") }

class MainActivity : FragmentActivity(), NfcAdapter.ReaderCallback {

    private val navRequest = MutableStateFlow<String?>(null)
    private lateinit var speaker: Speaker

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        speaker = Speaker(this)
        if (savedInstanceState == null) Reminders.rescheduleAll(this)
        handle(intent)
        setContent {
            OffgridTheme {
                val host = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val notifier = remember { Notifier(host, scope) }
                CompositionLocalProvider(LocalNotify provides notifier, LocalSpeaker provides speaker) {
                    Box(Modifier.fillMaxSize()) {
                        val nav = rememberNavController()
                        Routes(nav)
                        NfcRouter(nav, notifier)
                        LaunchedEffect(Unit) {
                            navRequest.collect { r -> if (r != null) { nav.navigate(r); navRequest.value = null } }
                        }
                        SnackbarHost(host, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp)) { d ->
                            Snackbar(
                                containerColor = Ink.night, contentColor = Color.White,
                                action = d.visuals.actionLabel?.let { l -> { TextButton({ d.performAction() }) { Text(l, color = Color(0xFFFFB59A)) } } },
                            ) { Text(d.visuals.message) }
                        }
                        // the launch: the Voice, Scan and Type opening (ui/prints)
                        // a separate app (made with "Get app") opens on its own landing page instead (ui/components/AppIntro.kt)
                        val copyApp = remember { com.novarise.offgridstudio.platform.Standalone.appId(this@MainActivity)?.let { (application as OffgridApp).store.get(it) } }
                        if (copyApp != null) com.novarise.offgridstudio.ui.components.AppIntro(copyApp)
                        else {
                            // the opening prints (Voice, Scan, Type), only when opened from the launcher
                            val fromLauncher = remember { intent?.action == Intent.ACTION_MAIN }
                            if (fromLauncher) com.novarise.offgridstudio.ui.prints.PrintsOverlay(started = true)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** A reminder notification opens its entry directly. */
    private fun handle(i: Intent?) {
        // Debug builds: hear a recorded request from a file, so speech can be tested without making a sound.
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            i?.getStringExtra("debugAudio")?.let { f ->
                Session.debugListen.value = f to (i.getStringExtra("debugLang") ?: "en-IN")
                i.removeExtra("debugAudio")
                if (i.getBooleanExtra("debugOpen", true)) navRequest.value = "voice"
                return
            }
        }
        val app = i?.getStringExtra("appId") ?: return
        val rec = i.getStringExtra("recordId")
        navRequest.value = if (rec != null) "record/$app/$rec" else "app/$app"
        i.removeExtra("appId")
    }

    override fun onResume() {
        super.onResume()
        val nfc = NfcAdapter.getDefaultAdapter(this)
        NfcBus.enabled.value = nfc?.isEnabled
        if (nfc != null && nfc.isEnabled) {
            nfc.enableReaderMode(
                this, this,
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
                null,
            )
        }
    }

    override fun onPause() {
        super.onPause()
        NfcAdapter.getDefaultAdapter(this)?.let { runCatching { it.disableReaderMode(this) } }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) Session.unlocked.clear()
    }

    override fun onDestroy() {
        super.onDestroy()
        speaker.shutdown()
    }

    override fun onTagDiscovered(tag: Tag) {
        val id = tag.id.joinToString("") { "%02X".format(it) }
        NfcBus.tags.tryEmit(id)
    }
}

@Composable
private fun NfcRouter(nav: NavHostController, notify: Notifier) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    LaunchedEffect(Unit) {
        NfcBus.tags.collect { tagId ->
            val link = Session.linkTag.value
            if (link != null) {
                val (appId, recordId) = link
                // a tag belongs to one entry only
                store.apps.value.forEach { a ->
                    a.records.filter { it.tagId == tagId && it.id != recordId }.forEach { store.upsertRecord(a.plan.id, it.copy(tagId = null)) }
                }
                val app = store.get(appId)
                val rec = app?.records?.firstOrNull { it.id == recordId }
                if (app != null && rec != null) {
                    store.upsertRecord(appId, rec.copy(tagId = tagId))
                    Haptics.success(ctx)
                    notify.show("Tag linked to ${app.plan.titleColumn?.let { rec[it.key] } ?: "this entry"}")
                }
                Session.linkTag.value = null
            } else {
                val hit = store.findByTag(tagId)
                if (hit == null) {
                    Haptics.error(ctx)
                    notify.show("This tag isn't linked yet. Open an entry and tap \"Link NFC tag\".")
                } else {
                    Haptics.tick(ctx)
                    nav.navigate("record/${hit.first.plan.id}/${hit.second.id}") { launchSingleTop = true }
                }
            }
        }
    }
}

/** A page of the app: gives its screen the scope that moves shared things between pages. */
private fun NavGraphBuilder.page(route: String, arguments: List<androidx.navigation.NamedNavArgument> = emptyList(), content: @Composable (androidx.navigation.NavBackStackEntry) -> Unit) =
    composable(route, arguments) { entry -> CompositionLocalProvider(LocalRouteScope provides this) { content(entry) } }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Routes(nav: NavHostController) {
    // a copy made by "Install as separate app" opens straight into its one app
    val ctx = LocalContext.current
    val start = remember { com.novarise.offgridstudio.platform.Standalone.appId(ctx)?.let { "app/$it" } ?: "home" }
    // pages slide like sheets being turned: quick to move, soft to settle
    val move = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 420f)
    SharedTransitionLayout {
        CompositionLocalProvider(LocalShared provides this) {
            NavHost(
                nav, startDestination = start,
                enterTransition = { slideIntoContainer(SlideDirection.Start, move, initialOffset = { it / 3 }) + fadeIn(tween(240, 40)) },
                exitTransition = { slideOutOfContainer(SlideDirection.Start, move, targetOffset = { it / 10 }) + fadeOut(tween(200)) + scaleOut(tween(300), 0.97f) },
                popEnterTransition = { slideIntoContainer(SlideDirection.End, move, initialOffset = { it / 10 }) + fadeIn(tween(240)) + scaleIn(tween(300), 0.97f) },
                popExitTransition = { slideOutOfContainer(SlideDirection.End, move, targetOffset = { it / 3 }) + fadeOut(tween(200)) },
            ) {
                page("home") { HomeScreen(nav) }
                page("voice?appId={appId}", listOf(navArgument("appId") { type = NavType.StringType; nullable = true; defaultValue = null })) {
                    VoiceScreen(nav, it.arguments?.getString("appId"))
                }
                page("scan") { ScanScreen(nav) }
                page("review") { ReviewScreen(nav) }
                page("build") { BuildScreen(nav) }
                page("app/{id}") { AppScreen(nav, it.arguments?.getString("id").orEmpty()) }
                page("record/{appId}/{recordId}") {
                    RecordScreen(nav, it.arguments?.getString("appId").orEmpty(), it.arguments?.getString("recordId").orEmpty())
                }
                page("teach/{id}") { TeachScreen(nav, it.arguments?.getString("id").orEmpty()) }
                page("report/{id}") { ReportScreen(nav, it.arguments?.getString("id").orEmpty()) }
                page("stockscan/{id}") { com.novarise.offgridstudio.ui.screens.StockScanScreen(nav, it.arguments?.getString("id").orEmpty()) }
                page("publish/{id}") { com.novarise.offgridstudio.ui.screens.PublishScreen(nav, it.arguments?.getString("id").orEmpty()) }
            }
        }
    }
}
