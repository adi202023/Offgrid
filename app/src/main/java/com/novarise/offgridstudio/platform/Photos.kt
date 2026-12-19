package com.novarise.offgridstudio.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import android.media.ExifInterface
import java.io.File

/**
 * Photos in a photo column: kept inside the app (files/photos), never on the internet. The entry stores only
 * the file's name, so a photo goes with its entry and is gone when the entry's app is deleted.
 */
object Photos {
    private const val MAX = 1600

    fun dir(ctx: Context): File = File(ctx.filesDir, "photos").apply { mkdirs() }
    fun file(ctx: Context, name: String): File? = name.takeIf { isName(it) }?.let { File(dir(ctx), it) }?.takeIf { it.exists() }
    fun isName(v: String) = Regex("p_[0-9a-z_]+\\.jpg").matches(v)

    /** An empty file the camera app writes into, and the address it is handed. */
    fun newShot(ctx: Context): Pair<File, Uri> {
        val f = File(dir(ctx), "shot_${System.currentTimeMillis()}.jpg")
        return f to FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }

    /** Keeps a taken or picked picture: turned upright, made no bigger than 1600 px, saved as JPEG. Returns its name. */
    fun keep(ctx: Context, from: Uri): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(from)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX) sample *= 2
        var bmp = ctx.contentResolver.openInputStream(from)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val turn = runCatching {
            ctx.contentResolver.openInputStream(from)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90; ExifInterface.ORIENTATION_ROTATE_180 -> 180; ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
        val scale = minOf(1f, MAX.toFloat() / maxOf(bmp.width, bmp.height))
        if (turn != 0 || scale < 1f) {
            val m = Matrix().apply { postRotate(turn.toFloat()); postScale(scale, scale) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val name = "p_${System.currentTimeMillis().toString(36)}_${(0..9999).random()}.jpg"
        File(dir(ctx), name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        name
    }.getOrNull()

    /** A small copy to show in a list or a field, or null when the photo isn't there. */
    fun thumb(ctx: Context, name: String, px: Int): Bitmap? {
        val f = file(ctx, name) ?: return null
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, b)
        var s = 1
        while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= px) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    /** Removes the camera's working files once a photo has been kept. */
    fun tidy(ctx: Context) { dir(ctx).listFiles()?.filter { it.name.startsWith("shot_") && System.currentTimeMillis() - it.lastModified() > 60_000 }?.forEach { it.delete() } }
}
