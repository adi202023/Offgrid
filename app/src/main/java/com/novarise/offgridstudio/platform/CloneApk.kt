package com.novarise.offgridstudio.platform

import com.android.apksig.ApkSigner
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.KeyFactory
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Makes a separate, installable APK from Offgrid Studio's own: same code, new package and name,
 * the one built app placed inside, signed with the copy key. Plain JVM so it runs off the main thread
 * and can be checked on a computer.
 */
internal object CloneApk {
    const val PAYLOAD = "assets/standalone_app.json"

    fun make(
        source: File, out: File, oldPkg: String, newPkg: String, label: String, payload: String,
        keyDer: ByteArray, certDer: ByteArray, progress: (Float) -> Unit = {},
        arscSwap: Map<String, String> = emptyMap(), extra: Map<String, ByteArray> = emptyMap(),
    ) {
        val unsigned = File(out.parentFile, out.name + ".unsigned")
        try {
            ZipFile(source).use { zf ->
                val total = zf.entries().asSequence().sumOf { it.size.coerceAtLeast(0) }.coerceAtLeast(1)
                var done = 0L
                ZipOutputStream(BufferedOutputStream(FileOutputStream(unsigned), 1 shl 16)).use { zo ->
                    for (e in zf.entries()) {
                        val name = e.name
                        if (skip(name)) continue
                        if (name == "AndroidManifest.xml") {
                            val patched = Axml.patch(zf.getInputStream(e).readBytes(), oldPkg, newPkg, label)
                            zo.putNextEntry(ZipEntry(name)); zo.write(patched); zo.closeEntry()
                            continue
                        }
                        if (name == "resources.arsc" && arscSwap.isNotEmpty()) {
                            val patched = swap(zf.getInputStream(e).readBytes(), arscSwap)
                            val ne = ZipEntry(name)
                            ne.method = ZipEntry.STORED
                            ne.size = patched.size.toLong(); ne.compressedSize = ne.size
                            ne.crc = java.util.zip.CRC32().apply { update(patched) }.value
                            zo.putNextEntry(ne); zo.write(patched); zo.closeEntry()
                            continue
                        }
                        val ne = ZipEntry(name)
                        if (e.method == ZipEntry.STORED) {
                            ne.method = ZipEntry.STORED
                            ne.size = e.size; ne.compressedSize = e.size; ne.crc = e.crc
                        }
                        zo.putNextEntry(ne)
                        zf.getInputStream(e).use { it.copyTo(zo, 1 shl 16) }
                        zo.closeEntry()
                        done += e.size.coerceAtLeast(0)
                        progress(0.6f * done / total)
                    }
                    val json = payload.toByteArray(Charsets.UTF_8)
                    zo.putNextEntry(ZipEntry(PAYLOAD)); zo.write(json); zo.closeEntry()
                    for ((n, bytes) in extra) { zo.putNextEntry(ZipEntry(n)); zo.write(bytes); zo.closeEntry() }
                }
            }
            progress(0.65f)
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyDer))
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(certDer.inputStream()) as X509Certificate
            val signer = ApkSigner.SignerConfig.Builder("OFFGRID", key, listOf(cert)).build()
            out.delete()
            ApkSigner.Builder(listOf(signer))
                .setInputApk(unsigned).setOutputApk(out)
                .setMinSdkVersion(26)
                .setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(false)
                .build().sign()
            progress(1f)
        } finally {
            unsigned.delete()
        }
    }

    /**
     * Points resource files elsewhere by rewriting their paths in the resource table's string pool, in place.
     * Each new path has the same length as the old one, so no offset in the table moves.
     */
    fun swap(arsc: ByteArray, swaps: Map<String, String>): ByteArray {
        val out = arsc.copyOf()
        for ((old, new) in swaps) {
            require(old.length == new.length) { "path lengths differ" }
            val done = listOf(Charsets.UTF_8, Charsets.UTF_16LE).any { cs ->
                val o = old.toByteArray(cs); val n = new.toByteArray(cs)
                val at = find(out, o)
                if (at < 0) return@any false
                require(find(out, o, at + 1) < 0 && find(out, n) < 0) { "icon path not unique" }
                System.arraycopy(n, 0, out, at, n.size); true
            }
            require(done) { "icon not found" }
        }
        return out
    }

    private fun find(h: ByteArray, n: ByteArray, from: Int = 0): Int {
        outer@ for (i in from..h.size - n.size) {
            for (j in n.indices) if (h[i + j] != n[j]) continue@outer
            return i
        }
        return -1
    }

    /** Old signatures and the old copy of the payload are not carried over. */
    private fun skip(name: String): Boolean {
        if (name == PAYLOAD || name == "stamp-cert-sha256") return true
        if (!name.startsWith("META-INF/")) return false
        val n = name.uppercase()
        return n == "META-INF/MANIFEST.MF" || n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC")
    }

    /** A package name for the copy that stays the same for the same built app, so a reinstall updates it. */
    fun packageFor(basePkg: String, appId: String): String {
        val id = appId.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(24)
            .ifEmpty { Integer.toHexString(appId.hashCode()) }
        return "$basePkg.app.a$id"
    }

}
