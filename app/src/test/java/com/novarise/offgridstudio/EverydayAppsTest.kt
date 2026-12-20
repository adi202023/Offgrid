package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.i18n.I18n
import com.novarise.offgridstudio.i18n.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beyond a shop's register: what people ask for, in English, Hindi and Kannada, and the kind of app they get. */
class EverydayAppsTest {
    private fun built(r: String) = (Planner.build(r) as? Planner.Built)?.plan ?: error("not built: $r -> ${Planner.build(r)}")

    @Test fun eachRequestGetsItsKindOfApp() {
        val cases = mapOf(
            "habit tracker for daily exercise and reading" to "Habit Tracker",
            "track my workouts with sets reps and weight" to "Workout Log",
            "water intake tracker" to "Water Intake",
            "my weight loss tracker" to "Weight Log",
            "blood pressure and sugar readings for my father" to "Health Readings",
            "sleep log" to "Sleep Log",
            "diary" to "Diary",
            "study planner for exams with subjects and marks" to "Study Planner",
            "shopping list" to "Shopping List",
            "recipe book" to "Recipes",
            "birthday reminders for family" to "Birthdays",
            "movie watchlist" to "Watchlist",
            "books I have read with rating" to "Reading List",
            "vaccination record for my child" to "Vaccinations",
            "pet care for my dog with vet visits" to "Pet Care",
            "travel plan with places and dates" to "Travel Plan",
            "warranty tracker for appliances" to "Renewals",
            "cricket match scores" to "Match Scores",
            "football team players with goals" to "Team Players",
            "fuel log for my bike" to "Vehicle Log",
            "job applications tracker with company and status" to "Job Applications",
            "sales leads with follow up date" to "Leads",
            "bug tracker" to "Issues",
            "fixed deposits with maturity date" to "Investments",
            "hotel room bookings with check in and check out" to "Room Bookings",
            "school bus students with pickup point" to "School Transport",
            "blood donors list with blood group" to "Blood Donors",
            "volunteer list for temple festival" to "Temple Volunteers",
            "bike rental with deposit" to "Rentals",
            "wedding gift register" to "Gift Register",
            "event guest list with RSVP" to "Guest List",
            "आदत ट्रैकर रोज़ व्यायाम के लिए" to "Habit Tracker",
            "मेरे वजन का हिसाब" to "Weight Log",
            "खरीदारी की लिस्ट" to "Shopping List",
            "बच्चों के होमवर्क का ऐप" to "Study Planner",
            "ब्लड प्रेशर और शुगर की रीडिंग" to "Health Readings",
            "जन्मदिन याद दिलाने वाला ऐप" to "Birthdays",
            "ವ್ಯಾಯಾಮ ಟ್ರ್ಯಾಕರ್" to "Workout Log",
            "ಶಾಪಿಂಗ್ ಪಟ್ಟಿ" to "Shopping List",
            "ಹುಟ್ಟುಹಬ್ಬ ನೆನಪಿಸುವ ಆ್ಯಪ್" to "Birthdays",
            // a shop's register still wins over the everyday kinds
            "ಹಾಲಿನ ಲೆಕ್ಕ" to "Milk Deliveries",
            "milk diary" to "Milk Deliveries",
            "repair jobs app with phone" to "Repair Jobs",
        )
        val wrong = cases.mapNotNull { (ask, want) -> built(ask).name.takeIf { it != want }?.let { "$ask -> $it (want $want)" } }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun noRupeeTotalUnlessMoneyIsMeant() {
        listOf("sleep log", "mood journal", "my plant collection", "cricket match scores", "homework tracker for my kids").forEach { ask ->
            assertTrue(ask, built(ask).columns.none { it.type == FieldType.MONEY })
        }
    }

    @Test fun runTogetherColumnsSplitAndRepeatsAreDropped() {
        val w = built("track my workouts with sets reps and weight").columns.map { it.name }
        assertEquals(listOf("Exercise", "Sets", "Reps", "Weight", "Date"), w)
        val h = built("hotel room bookings with check in and check out").columns.map { it.name }
        assertEquals(listOf("Guest", "Phone", "Room", "Check-in", "Check-out", "Amount"), h)
        assertEquals(1, built("insurance policies with renewal date").columns.count { it.type == FieldType.DATE })
    }

    @Test fun notARegisterIsDeclined() {
        listOf("password manager").forEach { assertTrue(it, Planner.build(it) is Planner.Declined) }
        listOf("a calculator", "ಕ್ಯಾಲ್ಕುಲೇಟರ್ ಆ್ಯಪ್").forEach { assertEquals(it, com.novarise.offgridstudio.data.AppPlan.KIND_CALCULATOR, built(it).kind) }
    }

    @Test fun everyNewNameAndColumnIsTranslated() {
        val names = listOf("Habit Tracker", "Workout Log", "Health Readings", "Study Planner", "Guest List", "Odometer (km)", "Check-in", "Pickup point")
        try {
            for (l in listOf(Lang.HI, Lang.KN)) { I18n.use(l); names.forEach { assertTrue("$l $it", com.novarise.offgridstudio.i18n.tr(it) != it) } }
        } finally { I18n.use(Lang.EN) }
    }
}
