package com.novarise.offgridstudio.platform

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.novarise.offgridstudio.data.AppPlan
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * Each separate app's own look: a symbol and a colour taken from what the app is for, drawn as a tilted 3D
 * token with depth, gloss and a shadow. The launcher icon of the copy is made from these two layers
 * (background + foreground of an adaptive icon), and the copy's landing page animates the same token.
 */
object AppIcon {
    data class Look(val symbol: String, val hue: Float, val tagline: String)

    // most particular first: "clothing stock" is a shop's stock, not tailoring; "gym fees" is a gym, not a school
    private val kinds = listOf(
        listOf("gym", "fitness", "workout", "yoga") to Look("🏋️", 12f, "Every member, every plan, on time."),
        listOf("pet", "vet", "veterinary", "dog", "cat", "animal") to Look("🐾", 30f, "Every pet, every vaccine, on time."),
        listOf("tiffin", "mess", "meal", "lunch", "dabba", "canteen") to Look("🍱", 22f, "Every meal counted, every bill right."),
        listOf("meter", "electricity", "electric", "power", "units") to Look("⚡", 48f, "Every reading, every bill, worked out."),
        listOf("water", "can", "cans") to Look("💧", 205f, "Every can delivered, every rupee counted."),
        listOf("library", "book", "books", "borrower") to Look("📖", 220f, "Every book, back on the shelf."),
        listOf("guest", "guests", "wedding", "event", "rsvp", "party", "fest") to Look("🎉", 300f, "Every guest, every seat."),
        listOf("walk", "steps", "running", "run", "jog") to Look("🚶", 140f, "Every step counted."),
        listOf("vehicle", "car", "bike", "auto", "rickshaw", "taxi", "trip", "trips") to Look("🚗", 210f, "Every trip, every service."),
        listOf("repair", "service", "mechanic", "fix") to Look("🔧", 25f, "Every job, from in to out."),
        listOf("crop", "farm", "farmer", "harvest", "field") to Look("🌾", 90f, "Every crop, every quintal."),
        listOf("cricket", "match", "score", "scores", "player", "team") to Look("🏏", 120f, "Every run, every match."),
        listOf("plant", "plants", "garden", "watering") to Look("🌱", 110f, "Every plant, watered on time."),
        listOf("donation", "donor", "temple", "charity") to Look("🙏", 38f, "Every gift, received with care."),
        listOf("homework", "task", "tasks", "todo", "to-do", "chores") to Look("✅", 160f, "Every task, done on time."),
        listOf("bakery", "cake", "cakes", "sweet", "sweets") to Look("🎂", 335f, "Every cake, every order."),
        listOf("mobile", "phones", "imei") to Look("📱", 215f, "Every handset, bought and sold."),
        listOf("volunteer", "volunteers", "ngo") to Look("🤝", 175f, "Every helper, every day."),
        listOf("lost", "found") to Look("🔍", 250f, "Everything found goes home."),
        listOf("hospital", "patient", "patients", "clinic", "doctor", "health", "medicine", "medicines", "dose") to Look("💊", 355f, "Care, on time, every time."),
        listOf("salon", "parlour", "parlor", "spa", "haircut", "barber") to Look("💇", 292f, "Every booking, never missed."),
        listOf("appointment", "appointments", "booking", "bookings", "slot") to Look("📅", 292f, "Every booking, never missed."),
        listOf("attendance", "staff", "worker", "workers", "labour", "employee", "employees") to Look("👥", 270f, "Your team, present and paid."),
        listOf("tailor", "tailoring", "stitch", "stitching", "blouse", "alteration", "measurement", "measurements") to Look("✂️", 328f, "Every order, measured and delivered."),
        listOf("clothing", "clothes", "garment", "garments", "saree", "sarees", "dress") to Look("👕", 340f, "Every piece in stock, every sale."),
        listOf("milk", "dairy") to Look("🥛", 200f, "Every litre counted, every day."),
        listOf("rent", "tenant", "tenants", "pg", "hostel", "landlord") to Look("🏠", 190f, "Every rent, collected on time."),
        listOf("tuition", "coaching", "student", "students", "school", "class", "college", "exam") to Look("📚", 232f, "Every student, every fee, on time."),
        listOf("loan", "loans", "udhar", "credit", "khata", "lend", "emi") to Look("📒", 42f, "Who owes what, always clear."),
        listOf("expense", "expenses", "spend", "spending", "kharch", "budget") to Look("💰", 150f, "Know where every rupee goes."),
        listOf("stock", "inventory", "item", "items", "godown", "warehouse") to Look("📦", 28f, "Your stock, always in view."),
        listOf("sale", "sales", "bill", "invoice", "customer", "customers", "shop", "store") to Look("🧾", 165f, "Every sale, written and summed."),
        listOf("order", "orders", "delivery") to Look("🛍️", 316f, "Every order, from ask to done."),
        listOf("fee", "fees") to Look("📚", 232f, "Every fee, on time."),
    )

    private fun words(t: String) = t.lowercase().split(Regex("[^\\p{L}\\p{N}-]+")).filter { it.isNotBlank() }.toSet()

    fun look(plan: AppPlan): Look {
        // the app's own name says what it is for; its boxes only help when the name says nothing
        listOf(words(plan.name), words(plan.columns.joinToString(" ") { it.name })).forEach { ws ->
            kinds.firstOrNull { (keys, _) -> keys.any { it in ws } }?.let { return it.second }
        }
        val letter = plan.name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "★"
        return Look(letter, (abs(plan.id.hashCode()) % 360).toFloat(), "Your register, ready on its own.")
    }

    private fun hsv(h: Float, s: Float, v: Float, a: Int = 255) = Color.HSVToColor(a, floatArrayOf(((h % 360) + 360) % 360, s, v))

    /** Full-bleed layer: deep gradient in the app's colour, a soft light and faint rings. */
    fun background(plan: AppPlan, size: Int = 432): Bitmap {
        val h = look(plan).hue
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val s = size.toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, s, s, hsv(h - 18, 0.62f, 1f), hsv(h + 28, 0.9f, 0.38f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, p)
        p.shader = RadialGradient(s * 0.28f, s * 0.22f, s * 0.7f, Color.argb(120, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = s * 0.006f
        for (i in 1..5) {
            p.color = Color.argb(34 - i * 5, 255, 255, 255)
            c.drawCircle(s / 2, s / 2, s * (0.18f + i * 0.09f), p)
        }
        return b
    }

    /** The 3D token, centred inside the adaptive-icon safe zone, on a transparent layer. */
    fun foreground(plan: AppPlan, size: Int = 432): Bitmap {
        val lk = look(plan)
        val h = lk.hue
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val s = size.toFloat()
        val cx = s / 2
        val cy = s / 2
        val t = s * 0.44f                       // token side, inside the 66% safe circle once tilted
        val face = RectF(cx - t / 2, cy - t / 2, cx + t / 2, cy + t / 2)
        val r = t * 0.26f

        // ground shadow
        val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 0, 0, 0)
            maskFilter = BlurMaskFilter(s * 0.035f, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawOval(RectF(cx - t * 0.48f, cy + t * 0.5f, cx + t * 0.56f, cy + t * 0.68f), sh)

        // tilt the token in 3D
        val m = Matrix()
        Camera().apply { rotateX(14f); rotateY(-20f); getMatrix(m) }
        m.preTranslate(-cx, -cy); m.postTranslate(cx, cy)
        c.save()
        c.concat(m)

        // depth: the same shape stacked behind, darker towards the back
        val depth = (t * 0.13f).toInt()
        val side = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in depth downTo 1) {
            val k = i.toFloat() / depth
            side.color = hsv(h + 8, 0.85f, 0.42f - 0.18f * k)
            c.drawRoundRect(RectF(face).apply { offset(i * 0.55f, i * 1f) }, r, r, side)
        }
        // face: light, tinted, with a soft gradient
        val fp = Paint(Paint.ANTI_ALIAS_FLAG)
        fp.shader = LinearGradient(face.left, face.top, face.right, face.bottom, Color.WHITE, hsv(h, 0.22f, 0.97f), Shader.TileMode.CLAMP)
        c.drawRoundRect(face, r, r, fp)
        // rim
        fp.shader = null
        fp.style = Paint.Style.STROKE
        fp.strokeWidth = t * 0.025f
        fp.color = hsv(h, 0.5f, 1f, 200)
        c.drawRoundRect(face, r, r, fp)
        // the symbol, lifted off the face by its own shadow
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (lk.symbol.length <= 2 && lk.symbol[0].isLetterOrDigit()) t * 0.62f else t * 0.56f
            color = hsv(h, 0.85f, 0.55f)
            setShadowLayer(t * 0.05f, t * 0.02f, t * 0.04f, Color.argb(90, 0, 0, 0))
        }
        val fm = tp.fontMetrics
        c.drawText(lk.symbol, cx, cy - (fm.ascent + fm.descent) / 2, tp)
        // gloss across the top half
        c.save()
        val clip = Path().apply { addRoundRect(face, r, r, Path.Direction.CW) }
        c.clipPath(clip)
        val gl = Paint(Paint.ANTI_ALIAS_FLAG)
        gl.shader = LinearGradient(0f, face.top, 0f, cy, Color.argb(150, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawOval(RectF(face.left - t * 0.3f, face.top - t * 0.55f, face.right + t * 0.3f, cy + t * 0.02f), gl)
        c.restore()
        c.restore()

        // sparkle
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        star(c, cx + t * 0.52f, cy - t * 0.55f, t * 0.09f, sp)
        sp.alpha = 170
        star(c, cx - t * 0.6f, cy - t * 0.3f, t * 0.05f, sp)
        return b
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, p: Paint) {
        val path = Path().apply {
            moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r); quadTo(x, y, x - r, y); quadTo(x, y, x, y - r); close()
        }
        c.drawPath(path, p)
    }

    /** Both layers in a rounded tile, for showing the icon inside the app. */
    fun preview(plan: AppPlan, size: Int = 432): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val s = size.toFloat()
        c.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, s, s), s * 0.24f, s * 0.24f, Path.Direction.CW) })
        // adaptive layers are 108dp with the visible 72dp in the middle: crop the same way
        val src = android.graphics.Rect((s / 6).toInt(), (s / 6).toInt(), (s * 5 / 6).toInt(), (s * 5 / 6).toInt())
        val dst = android.graphics.Rect(0, 0, size, size)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(background(plan, size), src, dst, p)
        c.drawBitmap(foreground(plan, size), src, dst, p)
        return b
    }

    fun png(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}
