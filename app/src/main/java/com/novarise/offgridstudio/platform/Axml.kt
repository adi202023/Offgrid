package com.novarise.offgridstudio.platform

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Rewrites the compiled AndroidManifest.xml of Offgrid Studio's own APK so the copy installs as a
 * different app: a new package, its own provider authorities and permissions, and its own name.
 * Class names are left alone, so the copy still runs the same code.
 */
internal object Axml {
    private const val RES_XML = 0x0003
    private const val RES_STRING_POOL = 0x0001
    private const val RES_XML_START_ELEMENT = 0x0102
    private const val TYPE_STRING = 0x03

    fun patch(input: ByteArray, oldPkg: String, newPkg: String, label: String): ByteArray {
        val b = ByteBuffer.wrap(input).order(ByteOrder.LITTLE_ENDIAN)
        require(u16(b, 0) == RES_XML) { "Not a binary manifest" }
        val pool = u16(b, 2) // the file header is followed by the string pool
        require(u16(b, pool) == RES_STRING_POOL) { "No string pool" }
        val poolHeader = u16(b, pool + 2)
        val poolSize = b.getInt(pool + 4)
        val count = b.getInt(pool + 8)
        val styles = b.getInt(pool + 12)
        val flags = b.getInt(pool + 16)
        val stringsStart = b.getInt(pool + 20)
        require(styles == 0) { "Styled strings in manifest" }
        val utf8 = flags and 0x100 != 0
        val strings = MutableList(count) { i -> readString(b, pool + stringsStart + b.getInt(pool + poolHeader + i * 4), utf8) }

        val rest = input.copyOfRange(pool + poolSize, input.size)
        val r = ByteBuffer.wrap(rest).order(ByteOrder.LITTLE_ENDIAN)
        fun intern(s: String): Int {
            val i = strings.indexOf(s)
            if (i >= 0) return i
            strings += s
            return strings.size - 1
        }
        fun swap(v: String) = if (v == oldPkg || v.startsWith("$oldPkg.")) newPkg + v.removePrefix(oldPkg) else v

        var p = 0
        while (p + 8 <= rest.size) {
            val type = u16(r, p)
            val size = r.getInt(p + 4)
            if (size <= 0) break
            if (type == RES_XML_START_ELEMENT) {
                val tag = strings[r.getInt(p + 20)]
                val attrStart = u16(r, p + 24)
                val attrSize = u16(r, p + 26)
                val attrCount = u16(r, p + 28)
                for (i in 0 until attrCount) {
                    val a = p + 16 + attrStart + i * attrSize
                    val name = strings[r.getInt(a + 4)]
                    val raw = r.getInt(a + 8)
                    val dataType = r.get(a + 15).toInt() and 0xff
                    val value = when {
                        dataType == TYPE_STRING -> strings[r.getInt(a + 16)]
                        raw >= 0 -> strings[raw]
                        else -> null
                    }
                    val next = when {
                        tag == "manifest" && name == "package" -> newPkg
                        value == null -> null
                        name == "authorities" -> value.split(';').joinToString(";") { swap(it) }
                        name == "permission" -> swap(value)
                        name == "name" && tag in PERMISSION_TAGS -> swap(value)
                        else -> null
                    } ?: if ((tag == "application" || tag == "activity") && name == "label") label else null
                    if (next != null && next != value) {
                        val idx = intern(next)
                        r.putInt(a + 8, idx)
                        r.put(a + 15, TYPE_STRING.toByte())
                        r.putInt(a + 16, idx)
                    }
                }
            }
            p += size
        }

        val newPool = writePool(strings, flags and 0x1.inv(), utf8)
        val out = ByteBuffer.allocate(pool + newPool.size + rest.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put(input, 0, pool)
        out.putInt(4, pool + newPool.size + rest.size)
        out.position(pool)
        out.put(newPool)
        out.put(rest)
        return out.array()
    }

    private val PERMISSION_TAGS = setOf("permission", "uses-permission", "permission-tree", "permission-group")

    private fun u16(b: ByteBuffer, at: Int) = b.getShort(at).toInt() and 0xffff

    private fun readString(b: ByteBuffer, at: Int, utf8: Boolean): String {
        if (utf8) {
            var p = at
            if (b.get(p).toInt() and 0x80 != 0) p += 2 else p += 1 // length in UTF-16 units
            var len = b.get(p).toInt() and 0xff
            if (len and 0x80 != 0) { len = ((len and 0x7f) shl 8) or (b.get(p + 1).toInt() and 0xff); p += 2 } else p += 1
            val bytes = ByteArray(len)
            for (i in 0 until len) bytes[i] = b.get(p + i)
            return String(bytes, Charsets.UTF_8)
        }
        var p = at
        var len = u16(b, p)
        if (len and 0x8000 != 0) { len = ((len and 0x7fff) shl 16) or u16(b, p + 2); p += 4 } else p += 2
        val chars = CharArray(len) { i -> b.getShort(p + i * 2).toInt().toChar() }
        return String(chars)
    }

    private fun writePool(strings: List<String>, flags: Int, utf8: Boolean): ByteArray {
        val data = ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        strings.forEachIndexed { i, s ->
            offsets[i] = data.size()
            if (utf8) {
                val bytes = s.toByteArray(Charsets.UTF_8)
                len8(data, s.length); len8(data, bytes.size)
                data.write(bytes); data.write(0)
            } else {
                val n = s.length
                if (n > 0x7fff) { le16(data, 0x8000 or (n ushr 16)); le16(data, n and 0xffff) } else le16(data, n)
                s.forEach { le16(data, it.code) }
                le16(data, 0)
            }
        }
        while (data.size() % 4 != 0) data.write(0)
        val header = 28
        val stringsStart = header + strings.size * 4
        val total = stringsStart + data.size()
        val out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_STRING_POOL.toShort()).putShort(header.toShort()).putInt(total)
            .putInt(strings.size).putInt(0).putInt(flags).putInt(stringsStart).putInt(0)
        offsets.forEach { out.putInt(it) }
        out.put(data.toByteArray())
        return out.array()
    }

    private fun len8(o: ByteArrayOutputStream, n: Int) {
        if (n > 0x7f) { o.write(0x80 or (n ushr 8)); o.write(n and 0xff) } else o.write(n)
    }

    private fun le16(o: ByteArrayOutputStream, v: Int) { o.write(v and 0xff); o.write((v ushr 8) and 0xff) }
}
