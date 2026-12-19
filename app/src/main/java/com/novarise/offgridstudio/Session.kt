package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.ScanResult
import kotlinx.coroutines.flow.MutableStateFlow

/** Work in progress that passes between screens (kept in memory only). */
object Session {
    /** Debug builds only: a recorded request (file path, language) to hear instead of the microphone. */
    val debugListen = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)

    /** What the build screen should assemble and test. */
    data class PendingBuild(
        val plan: AppPlan,
        val records: List<Record>,
        val source: String,               // "voice", "scan" or "change"
        val request: String,              // what the user said, or a summary of the scan
        val understood: List<String>,
        val appId: String? = null,        // set when changing an existing app
        val scan: ScanResult? = null,
        val changes: List<String> = emptyList(),
    )

    var pendingBuild: PendingBuild? = null

    /** From the home page: a request to show on the voice page straight away, or to start listening at once. */
    var prefill: String? = null
    var autoListen: Boolean = false
    val pendingScan = MutableStateFlow<ScanResult?>(null)

    /** App ids unlocked with the fingerprint since the phone last left the app. */
    val unlocked = mutableSetOf<String>()

    /** When set, the next NFC tag tapped is linked to this entry. */
    val linkTag = MutableStateFlow<Pair<String, String>?>(null)
}
