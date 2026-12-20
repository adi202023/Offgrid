package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.AppTester
import com.novarise.offgridstudio.engine.OcrWord
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.engine.RegisterReader
import com.novarise.offgridstudio.engine.SoundDetector
import com.novarise.offgridstudio.engine.SoundPrint
import com.novarise.offgridstudio.engine.Values
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ValuesTest {
    @Test fun money() {
        assertEquals(1200.0, Values.parseMoney("₹1,200")!!, 0.0)
        assertEquals(450.0, Values.parseMoney("450/-")!!, 0.0)
        assertEquals(300.0, Values.parseMoney("Rs. 300")!!, 0.0)
        assertEquals(450.0, Values.parseMoney("४५०")!!, 0.0)
        assertNull(Values.parseMoney("4S0"))
        assertNull(Values.parseMoney("abc"))
    }

    @Test fun dates() {
        val today = LocalDate.of(2026, 12, 17)
        assertEquals(LocalDate.of(2026, 12, 18), Values.parseDate("18-12", today))
        assertEquals(LocalDate.of(2026, 12, 19), Values.parseDate("19/12/26", today))
        assertEquals(LocalDate.of(2026, 12, 20), Values.parseDate("20 Dec", today))
        assertEquals(LocalDate.of(2027, 1, 5), Values.parseDate("5-1", today))
        assertNull(Values.parseDate("31-02", today))
        assertNull(Values.parseDate("Priya", today))
    }

    @Test fun phones() {
        assertEquals("9845012345", Values.parsePhone("98450 12345"))
        assertEquals("9900112233", Values.parsePhone("+91 9900112233"))
        assertNull(Values.parsePhone("12345"))
    }

    @Test fun rupeeFormat() {
        assertEquals("₹2,300", Values.rupees(2300.0))
        assertEquals("₹1,25,000", Values.rupees(125000.0))
        assertEquals("₹12,34,56,789", Values.rupees(123456789.0))
        assertEquals("₹75.50", Values.rupees(75.5))
        assertEquals("₹450", Values.rupees(450.0))
    }
}

class PlannerTest {
    @Test fun doesNotAddASecondPhoneColumn() {
        val b = Planner.build("App for tuition fees with parent phone") as Planner.Built
        val r = Planner.change(b.plan, "फ़ोन नंबर का कॉलम जोड़ो")
        assertTrue(r is Planner.Declined && r.reason.contains("Parent phone"))
    }

    @Test fun keepsWhoseFieldItIs() {
        val b = Planner.build("App for tuition fees with parent phone, remind me 2 days before") as Planner.Built
        assertTrue(b.plan.columns.any { it.name == "Parent phone" && it.type == FieldType.PHONE })
        assertEquals("Phone", Planner.classifyField("phone number").first)
    }

    @Test fun tailorFromEnglish() {
        val r = Planner.build("Make me an app for my tailoring orders") as Planner.Built
        assertEquals("Tailor Orders", r.plan.name)
        assertEquals(listOf("Name", "Item", "Balance", "Due"), r.plan.columns.map { it.name })
        assertEquals("balance", r.plan.totalKey)
        assertNotNull(r.plan.reminder)
    }

    @Test fun tailorFromHindi() {
        val r = Planner.build("मेरे सिलाई के ऑर्डर के लिए ऐप बनाओ") as Planner.Built
        assertEquals("Tailor Orders", r.plan.name)
    }

    @Test fun explicitColumnsAndFeatures() {
        val r = Planner.build("make an app for milk deliveries with name, phone number and litres, lock it with fingerprint") as Planner.Built
        assertTrue(r.plan.columns.any { it.type == FieldType.PHONE })
        assertTrue(r.plan.lock)
    }

    @Test fun leavesOutPaymentsButStillBuilds() {
        val r = Planner.build("make an app that takes UPI payment from customers")
        assertTrue("upi: $r", r is Planner.Built && r.understood.any { it.startsWith("Left out: taking payments") })
        val pay = Planner.build("make me a payment app with upi")
        assertTrue("pay: $pay", pay is Planner.Built && pay.understood.any { it.startsWith("Left out: taking payments") } && pay.plan.columns.none { it.name.contains("upi", true) })
        listOf("send whatsapp messages", "hello", "make me an app", "make a game").forEach {
            val d = Planner.build(it)
            assertTrue("$it: $d", d is Planner.Declined)
        }
    }

    /** Requests real people make, in many words. Every one must give an app, with the expected name and a sensible shape. */
    @Test fun buildsWhateverIsAsked() {
        val cases = listOf(
            "Make me an app for my tailoring orders" to "Tailor Orders",
            "make me an appointment" to "Appointments",
            "I want to track my kirana shop stock" to "Kirana Shop Stock",
            "app for my gym members fees" to "Gym Members",
            "can you create something to manage my daily expenses" to "Expenses",
            "keep track of udhar given to customers" to "Credit Book",
            "track the rent from my tenants every month" to "Rent Book",
            "an app for my salon bookings with phone number" to "Appointments",
            "help me keep my clinic patients" to "Patients",
            "app for wages of my construction workers" to "Staff Wages",
            "app for my flower shop orders" to "Flower Shop Orders",
            "make an app for my catering business" to "Event Bookings",
            "tiffin service app" to "Tiffin Service",
            "app for my school library books" to "Library",
            "track my electricity bills and emi" to "Bills",
            "mere doodh ka hisab" to "Milk Deliveries",
            "मेरे दूध के हिसाब के लिए ऐप बनाओ" to "Milk Deliveries",
            "मेरी किराना दुकान का स्टॉक" to "Stock List",
            "मजदूरों की मजदूरी का हिसाब रखने के लिए ऐप" to "Staff Wages",
            "app for tution fees" to "Tuition Fees",
            "inventry app for my shop" to "Stock List",
            "an app for my pottery classes" to "Pottery Classes",
            "app to track my plant collection" to "Plant Collection",
            "app for my band practice sessions" to "Band Practice Sessions",
            "make me an app for my telling daughters" to "Telling Daughters",
            "app for my volunteers" to "Volunteers",
            "create an app to manage my students attendance" to "Attendance",
            "I want an app to track my customers" to "Customers",
            "build me an app for my bakery" to "Cake Orders",
            "build an app for my shop" to "Shop",
            "जूतों की दुकान के लिए ऐप बनाओ" to "जूतों दुकान",
        )
        cases.forEach { (ask, name) ->
            val r = Planner.build(ask)
            assertTrue("$ask -> $r", r is Planner.Built)
            val plan = (r as Planner.Built).plan
            assertEquals(ask, name, plan.name)
            assertTrue(ask, plan.columns.size >= 3)
            assertTrue(ask, plan.columns.first().required)
        }
        // A person-shaped subject gets a phone; a time-shaped one gets a reminder.
        assertTrue((Planner.build("app for my volunteers") as Planner.Built).plan.columns.any { it.type == FieldType.PHONE })
        assertNotNull((Planner.build("an app for my pottery classes") as Planner.Built).plan.reminder)
        // "flower shop orders" is about orders (who ordered, when), not a flower seller's daily sales.
        val flower = (Planner.build("Make me an app for my flower shop orders") as Planner.Built).plan
        assertTrue(flower.columns.map { it.name }.toString(), flower.columns.any { it.name == "Name" })
        val pottery = Planner.build("app for my pottery classes with UPI payments") as Planner.Built
        assertEquals("Pottery Classes", pottery.plan.name)
        assertTrue(pottery.understood.toString(), pottery.understood.any { it.startsWith("Left out") })
        assertEquals("Repair Jobs", (Planner.build("Repair jobs app with phone and NFC tag") as Planner.Built).plan.name)
        assertEquals("Vegetable Stall", (Planner.build("app for my vegetable stall") as Planner.Built).plan.name)
    }

    /** "Make an app" alone can't say what it is for, so it offers one-tap starts, and every one of them builds. */
    @Test fun bareRequestOffersStartsThatAllBuild() {
        val r = Planner.build("build an app")
        assertTrue(r is Planner.Declined)
        val picks = (r as Planner.Declined).picks
        assertTrue(picks.size >= 6)
        picks.forEach { (label, ask) -> assertTrue("$label -> ${Planner.build(ask)}", Planner.build(ask) is Planner.Built) }
        assertTrue((Planner.build("make a game") as Planner.Declined).picks.isEmpty())
        // Misheard "an app" is still just "an app": ask, don't build an app called "Lot".
        assertTrue(Planner.build("Build me a lot") is Planner.Declined)
        assertTrue(Planner.build("make me an ap") is Planner.Declined)
        assertTrue(Planner.build("Make me a name") is Planner.Declined)
        assertEquals("Cake Orders", (Planner.build("Make me a name for my bakery orders") as Planner.Built).plan.name)
    }

    /** The phone showed the whole sentence while listening but ended with less: the whole sentence wins. */
    @Test fun keepsTheFullerHearing() {
        val live = "Build me an app for my bakery orders"
        assertEquals(live, com.novarise.offgridstudio.platform.fullerHearing(live, listOf("Put")).first())
        assertEquals(live, com.novarise.offgridstudio.platform.fullerHearing(live, emptyList()).first())
        assertEquals("make me an app for my tailoring orders",
            com.novarise.offgridstudio.platform.fullerHearing("make me an app for my", listOf("make me an app for my tailoring orders")).first())
        assertEquals("Cake Orders", (Planner.build(Planner.bestOf(com.novarise.offgridstudio.platform.fullerHearing(live, listOf("Put")))) as Planner.Built).plan.name)
        assertTrue(Planner.build("Put") is Planner.Declined)
        // Half-heard speech must not turn into some app by a near spelling ("means" is not "meals").
        for (junk in listOf("It means", "It means an", "Make an", "I want", "I want to")) assertTrue(junk, Planner.build(junk) is Planner.Declined)
        assertEquals("Tiffin Service", (Planner.build("an app for my tiffin meals") as Planner.Built).plan.name)
        assertTrue(Planner.build("I want to keep") is Planner.Declined)
    }

    @Test fun fixesCapitalIReadAsBracket() {
        assertEquals("Imran", RegisterReader.fixCapitalI("(mran"))
        assertEquals("Imran Khan", RegisterReader.fixCapitalI("|mran Khan"))
        assertEquals("(12)", RegisterReader.fixCapitalI("(12)"))
        assertEquals("Priya", RegisterReader.fixCapitalI("Priya"))
    }

    @Test fun picksTheBestHearing() {
        val heard = listOf("make me an app for telling daughters", "make me an app for tailoring orders", "make me an app for tailor in orders")
        assertEquals("make me an app for tailoring orders", Planner.bestOf(heard))
        assertEquals("Tailor Orders", (Planner.build(Planner.bestOf(heard)) as Planner.Built).plan.name)
    }

    private fun tailor() = (Planner.build("app for tailoring orders") as Planner.Built).plan

    @Test fun addColumnEnglish() {
        val r = Planner.change(tailor(), "Add a phone number column") as Planner.Changed
        assertEquals(FieldType.PHONE, r.plan.columns.last().type)
        assertEquals("Phone", r.plan.columns.last().name)
    }

    @Test fun addColumnHindiBothSpellings() {
        listOf("फ़ोन नंबर का कॉलम जोड़ो", "फोन नंबर का कॉलम जोड़ो").forEach { cmd ->
            val r = Planner.change(tailor(), cmd)
            assertTrue("$cmd -> $r", r is Planner.Changed)
            assertEquals(FieldType.PHONE, (r as Planner.Changed).plan.columns.last().type)
        }
    }

    @Test fun removeAndReminderAndLock() {
        val p = tailor()
        val r1 = Planner.change(p, "remove the item column") as Planner.Changed
        assertFalse(r1.plan.columns.any { it.name == "Item" })
        val r2 = Planner.change(p, "remind me 2 days before due") as Planner.Changed
        assertEquals(2, r2.plan.reminder!!.daysBefore)
        val r3 = Planner.change(p, "lock it with fingerprint") as Planner.Changed
        assertTrue(r3.plan.lock)
        assertTrue(Planner.change(p, "add a phone number column").let { it is Planner.Changed })
        assertTrue(Planner.change(p, "send whatsapp to customers") is Planner.Declined)
    }
}

class RegisterReaderTest {
    @Test fun stripsStrayAccentsButKeepsHindi() {
        assertEquals("Fatima", RegisterReader.plainLatin("Fatíma"))
        assertEquals("Ramesh", RegisterReader.plainLatin("Ramesh"))
        assertEquals("फ़ातिमा", RegisterReader.plainLatin("फ़ातिमा"))
    }

    // Word boxes laid out like the tailor's page in the project document
    private fun w(t: String, x: Float, y: Float, c: Float = 0.9f) = OcrWord(t, x, y, x + t.length * 14f, y + 30f, c)

    private fun page(anil: String = "650", total: String = "2,300") = listOf(
        w("Orders,", 40f, 20f), w("December", 160f, 20f),
        w("Name", 40f, 100f), w("Item", 300f, 100f), w("Balance", 520f, 100f), w("Due", 760f, 100f),
        w("Ramesh", 40f, 160f), w("Shirt", 300f, 162f), w("450", 520f, 158f), w("18-12", 760f, 160f),
        w("Priya", 40f, 220f), w("Blouse", 300f, 221f), w("300", 520f, 219f), w("19-12", 760f, 220f),
        w("Anil", 40f, 280f), w("Kurta", 300f, 282f), w(anil, 520f, 280f, 0.4f), w("20-12", 760f, 281f),
        w("Fatima", 40f, 340f), w("Suit", 300f, 340f), w("900", 520f, 341f), w("21-12", 760f, 339f),
        w("Total", 40f, 420f), w(total, 520f, 420f),
    )

    @Test fun readsTailorPage() {
        val r = RegisterReader.read(page())
        assertEquals(listOf("Name", "Item", "Balance", "Due"), r.columns.map { it.name })
        assertEquals(listOf(FieldType.TEXT, FieldType.TEXT, FieldType.MONEY, FieldType.DATE), r.columns.map { it.type })
        assertEquals(4, r.rows.size)
        assertEquals("Priya", r.rows[1][0].text)
        assertEquals(2300.0, r.writtenTotal!!, 0.0)
        assertEquals(2300.0, r.computedTotal!!, 0.0)
        assertEquals(true, r.totalsMatch)
        assertTrue(r.rows[2][2].unclear) // low confidence on Anil's amount
    }

    @Test fun fixesConfusedDigitsAndCatchesMismatch() {
        val r = RegisterReader.read(page(anil = "65O", total = "2,800"))
        assertEquals("650", r.rows[2][2].text)
        assertTrue(r.rows[2][2].unclear)
        assertEquals(false, r.totalsMatch)
        val fixed = r.withCell(2, 2, "1150")
        assertEquals(true, fixed.totalsMatch)
    }

    @Test fun noHeaderStillWorks() {
        val words = page().filter { it.top >= 160f }
        val r = RegisterReader.read(words)
        assertEquals(4, r.rows.size)
        assertEquals(FieldType.MONEY, r.columns[2].type)
        assertEquals("Name", r.columns[0].name)
    }
}

class TesterTest {
    @Test fun newAppPasses() {
        val p = (Planner.build("make me an app for my tailoring orders") as Planner.Built).plan
        val o = AppTester.run(p, emptyList())
        assertTrue(o.results.joinToString { "${it.name}:${it.passed}:${it.detail}" }, o.passed)
    }

    @Test fun correctsBrokenPlan() {
        val p = (Planner.build("make me an app for my tailoring orders") as Planner.Built).plan
        val broken = p.copy(totalKey = "item", columns = p.columns.map { it.copy(required = false) })
        val o = AppTester.run(broken, emptyList())
        assertTrue(o.passed)
        assertEquals("balance", o.plan.totalKey)
        assertTrue(o.fixes.isNotEmpty())
    }

    @Test fun roundTrip() {
        val p = (Planner.build("tailoring orders app with nfc tag and fingerprint lock") as Planner.Built).plan
        val app = BuiltApp(p, listOf(Record(values = mapOf("name" to "Priya", "balance" to "300"))))
        val back = BuiltApp.fromJson(JSONObject(app.toJson().toString()))
        assertEquals(app.plan.copy(), back.plan)
        assertEquals(app.records, back.records)
        assertTrue(back.plan.nfc && back.plan.lock)
    }

    @Test fun planTextIsShortJson() {
        val p: AppPlan = (Planner.build("app for tailoring orders") as Planner.Built).plan
        val o = JSONObject(p.planText())
        assertEquals("Tailor Orders", o.getString("app"))
    }
}

class SoundPrintTest {
    private val sr = SoundPrint.SAMPLE_RATE

    /** Two seconds of room noise with the sound starting at 0.8 s, as the phone records an example. */
    private fun inRoom(sound: FloatArray, room: Double, seed: Int): FloatArray {
        val rnd = java.util.Random(seed.toLong())
        var hum = 0.0
        return FloatArray(sr * 2) { i ->
            hum = hum * 0.97 + rnd.nextGaussian() * room // low, rumbly room noise
            val k = i - (sr * 0.8).toInt()
            (hum + (if (k in sound.indices) sound[k] else 0f)).toFloat()
        }
    }

    private fun print(clip: FloatArray) = SoundPrint.features(SoundPrint.loudestSegment(clip), SoundPrint.background(clip))

    /** The live path: a quiet bell in a loud, rumbly room is caught and recognised; other sounds are caught and refused. */
    @Test fun detectorCatchesQuietBellOverRumble() {
        val bell = { seed: Int -> SoundPrint.tone(listOf(2093.0, 2637.0, 4186.0), 1.0, noise = 0.005, seed = seed).map { it * 0.12f }.toFloatArray() }
        val examples = (1..5).map { print(inRoom(bell(it), 0.004, it)) }
        val learned = SoundPrint.learn(examples)
        val rnd = java.util.Random(3)
        var hum = 0.0
        val sounds = mapOf(2.0 to bell(50), 5.0 to SoundPrint.tone(listOf(180.0, 360.0), 1.0, decay = 2.0, seed = 7).map { it * 0.3f }.toFloatArray(),
            8.0 to bell(51), 11.0 to SoundPrint.tone(listOf(900.0), 1.0, decay = 0.5, seed = 8).map { it * 0.2f }.toFloatArray())
        val stream = FloatArray(sr * 14) { i ->
            hum = hum * 0.97 + rnd.nextGaussian() * 0.004
            var v = hum
            for ((at, snd) in sounds) { val k = i - (sr * at).toInt(); if (k in snd.indices) v += snd[k] }
            v.toFloat()
        }
        val det = SoundDetector()
        val caught = mutableListOf<Pair<Double, Float>>()
        var i = 0
        while (i + 512 <= stream.size) {
            det.feed(stream.copyOfRange(i, i + 512))?.let { caught += (i + 512).toDouble() / sr - 0.8 to SoundPrint.match(it.features, examples) }
            i += 512
        }
        println("caught: " + caught.joinToString { "%.1fs=%.3f".format(it.first, it.second) } + " threshold=${learned.threshold}")
        val near = { t: Double -> caught.firstOrNull { kotlin.math.abs(it.first - t) < 0.3 }?.second }
        assertTrue("first bell recognised", (near(2.0) ?: 0f) >= learned.threshold)
        assertTrue("second bell recognised", (near(8.0) ?: 0f) >= learned.threshold)
        assertTrue("low tone refused", (near(5.0) ?: 0f) < learned.threshold)
        assertTrue("whistle refused", (near(11.0) ?: 0f) < learned.threshold)
        assertTrue("room noise alone isn't a sound", caught.none { it.first < 1.5 || (it.first > 3.5 && it.first < 4.5) })
    }

    @Test fun bellMatchesBellNotOtherSounds() {
        val bell = { seed: Int -> SoundPrint.tone(listOf(2093.0, 2637.0, 4186.0), 1.0, noise = 0.005, seed = seed) }
        val bells = (1..5).map { print(inRoom(bell(it), 0.02, it)) }
        val learned = SoundPrint.learn(bells)
        assertTrue(learned.consistent)
        val newBell = print(inRoom(bell(42), 0.03, 99))
        val low = print(inRoom(SoundPrint.tone(listOf(180.0, 360.0), 1.0, decay = 2.0, seed = 7), 0.02, 7))
        val whistle = print(inRoom(SoundPrint.tone(listOf(900.0), 1.0, decay = 0.5, seed = 8), 0.02, 8))
        assertTrue("same bell", SoundPrint.match(newBell, bells) >= learned.threshold)
        assertTrue("low tone", SoundPrint.match(low, bells) < learned.threshold)
        assertTrue("whistle", SoundPrint.match(whistle, bells) < learned.threshold)
    }

    @Test fun roomNoiseAloneIsNotAClearSound() {
        val quiet = inRoom(FloatArray(0), 0.02, 5)
        assertTrue(SoundPrint.clarity(quiet) < 3f)
        val rung = inRoom(SoundPrint.tone(listOf(2093.0, 2637.0), 1.0, seed = 5), 0.01, 5)
        assertTrue(SoundPrint.clarity(rung) >= 3f)
    }
}

class RegisterReaderRealWorldTest {
    private fun w(t: String, x: Float, y: Float, c: Float = 0.9f) = OcrWord(t, x, y, x + t.length * 14f, y + 30f, c)

    /** As read on a real phone: the "Name" header was missed, a 6 became G, zeros came back in Devanagari. */
    @Test fun missingHeaderWordAndConfusedDigits() {
        val words = listOf(
            w("Orders,", 40f, 20f), w("December", 160f, 20f),
            w("Item", 300f, 100f), w("Balance", 520f, 100f), w("Due", 760f, 100f),
            w("Ramesh", 40f, 160f), w("Shirt", 300f, 162f), w("450", 520f, 158f), w("18-12", 760f, 160f),
            w("Priya", 40f, 220f), w("Blouse", 300f, 221f), w("300", 520f, 219f), w("19-12", 760f, 220f),
            w("Anil", 40f, 280f), w("Kurta", 300f, 282f), w("G50", 520f, 280f), w("20-12", 760f, 281f),
            w("Fatima", 40f, 340f), w("Suit", 300f, 340f), w("9००", 520f, 341f), w("21-12", 760f, 339f),
            w("Total", 40f, 420f), w("2,300", 520f, 420f),
        )
        val r = RegisterReader.read(words)
        assertEquals(listOf("Name", "Item", "Balance", "Due"), r.columns.map { it.name })
        assertEquals("Ramesh", r.rows[0][0].text)
        assertEquals("Shirt", r.rows[0][1].text)
        assertEquals("650", r.rows[2][2].text)
        assertEquals(2300.0, r.computedTotal!!, 0.0)
        assertEquals(true, r.totalsMatch)
    }
}
