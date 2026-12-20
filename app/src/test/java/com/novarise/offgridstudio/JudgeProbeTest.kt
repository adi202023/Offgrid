package com.novarise.offgridstudio

import com.novarise.offgridstudio.engine.Planner
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

/** Requests a judge might type: every one builds, and what was asked for is in the app with the right kind of box. */
class JudgeProbeTest {
    private val asks = listOf(
        "make an app to track my gym members with name, phone, joining date, plan type monthly quarterly yearly, fee paid and remind me when fee is due",
        "library app with book name, author, borrower name, issue date, return date and fine",
        "hospital patient register with patient name, age, gender, blood group, doctor, admission date and bill amount",
        "expense tracker with date, category food travel rent shopping, amount and payment mode",
        "event guest list with guest name, phone, number of people, rsvp yes no maybe and table number",
        "app for my bakery to track cakes sold with cake name, flavour, weight in kg, price and customer phone",
        "vehicle service log with vehicle number, owner name, service type, km reading, cost and next service date reminder",
        "school homework tracker with subject, homework, due date and done or not",
        "rent collection app for my tenants with tenant name, room number, rent amount, paid date and remind me on 5th every month",
        "medicine reminder app with medicine name, dose, time and remind me every day",
        "cricket match scores with player name, runs, balls, fours, sixes and strike rate",
        "inventory for my mobile shop with brand, model, imei number, purchase price, selling price and profit",
        "farmer crop app with crop name, field, sowing date, harvest date, quantity in quintal and selling rate and total income",
        "salon appointments with customer name, phone, service haircut facial spa, time, price and staff name",
        "water can delivery app with house number, cans delivered, rate per can and total amount",
        "a to do list app with task, priority high medium low, due date and done",
        "electricity meter reading app with month, previous reading, current reading, units used and bill at 8 rupees per unit",
        "plant watering tracker with plant name, location and remind me every 3 days",
        "donation records with donor name, amount, date, pan number and receipt number",
        "attendance app for my employees with name, date, check in time, check out time and present or absent",
        "track my daily walk with date, steps, distance in km and calories",
        "app for my tiffin service with customer name, meals per day, price per meal, days and monthly bill",
        "volunteer register with name, phone, skills, available days and photo",
        "loan tracker with borrower name, loan amount, interest rate, months and emi",
        "college fest registration with student name, college, event name, team size and fee paid",
        "mess bill app with student name, room, breakfast lunch dinner count and total",
        "auto rickshaw daily earnings with date, trips, fuel cost, earnings and net profit",
        "lost and found register with item, found place, date, finder name and returned yes or no",
        "pet clinic with pet name, owner, species dog cat bird, vaccine date and next vaccine reminder",
        "simple calculator for emi with loan amount, interest rate and years",
    )

    private fun plan(ask: String) = (Planner.build(ask) as? Planner.Built)?.plan ?: error("not built: $ask")
    private fun col(ask: String, name: String) = plan(ask).columns.firstOrNull { it.name.equals(name, true) } ?: error("$ask: no $name in ${plan(ask).columns.map { it.name }}")

    @Test fun everyRequestBuilds() { asks.forEach { assertTrue(it, Planner.build(it) is Planner.Built) } }

    @Test fun whatWasSaidIsKept() {
        val cricket = asks[10]
        listOf("Balls", "Fours", "Sixes", "Strike rate", "Runs").forEach { assertEquals(it, com.novarise.offgridstudio.data.FieldType.NUMBER, col(cricket, it).type) }
        assertEquals(listOf("Dog", "Cat", "Bird"), col(asks[28], "Species").options)
        assertEquals(listOf("Yes", "No", "Maybe"), col(asks[4], "Coming").options)
        assertEquals(com.novarise.offgridstudio.data.FieldType.NUMBER, col(asks[24], "Team size").type)
        assertTrue(plan(asks[11]).columns.none { it.name == "Purchase price" })
        assertTrue(plan(asks[15]).columns.none { it.name == "Paid" })
        assertEquals("next_service_date", plan(asks[6]).reminder?.dateKey)
        val meter = plan(asks[16])
        assertEquals("Meter Readings", meter.name)
        assertEquals("current_reading - previous_reading", col(asks[16], "Units used").formula)
        assertEquals("units_used * 8", col(asks[16], "Bill").formula)
        assertNotNull(col(asks[2], "Blood group"))
        assertTrue(plan(asks[2]).columns.none { it.name == "Problem" || it.name == "Next visit" })
    }

    @Test fun nothingDoubledOrLost() {
        fun names(a: String) = plan(a).columns.map { it.name }
        val N = com.novarise.offgridstudio.data.FieldType.NUMBER
        assertTrue(names(asks.first { it.startsWith("library") }).none { it == "Name" })
        val guests = asks.first { it.startsWith("event guest") }
        assertEquals("Guest", names(guests).first())
        assertTrue("People" !in names(guests))
        assertEquals(N, col(guests, "Table number").type)
        assertTrue("Name" !in names(asks.first { it.contains("daily walk") }))
        val tiffin = asks.first { it.contains("tiffin") }
        assertNotNull(col(tiffin, "Days")); assertNotNull(col(tiffin, "Bill").formula)
        val mess = asks.first { it.startsWith("mess bill") }
        listOf("Breakfast", "Lunch", "Dinner").forEach { assertEquals(N, col(mess, it).type) }
        assertNotNull(col(asks.first { it.startsWith("pet clinic") }, "Owner"))
    }
}

/** Spoken requests come with no commas: choices, owners and "next" dates still land where they were said. */
class SpokenRequestTest {
    private fun plan(ask: String) = (Planner.build(ask) as Planner.Built).plan
    @Test fun petClinicSpokenInOneBreath() {
        val p = plan("pet clinic with pet name owner species dog cat bird vaccine date and next vaccine reminder")
        val names = p.columns.map { it.name }
        assertTrue(names.toString(), "Owner" in names && "Dog" !in names)
        assertEquals(listOf("Dog", "Cat", "Bird"), p.columns.first { it.name == "Species" }.options)
        assertEquals("next_vaccine", p.reminder?.dateKey)
        assertEquals("next_vaccine", plan("I run a pet clinic so make me an app with pet name and owner name and species like dog cat or bird and vaccine date and remind me before next vaccine").reminder?.dateKey)
    }
    @Test fun tickBoxAnyHowSaid() {
        listOf("gym app with name, phone, fees, paid tickbox", "gym app with name phone fees and paid check box", "make an app for gym members with name phone fees and paid tick box").forEach { a ->
            val p = plan(a)
            assertEquals(a, com.novarise.offgridstudio.data.FieldType.CHECK, p.columns.first { it.name == "Paid" }.type)
            assertTrue(a, p.columns.none { it.name.contains("box", true) })
        }
    }

    @Test fun meterWithPaidTickAndRate() {
        listOf("meter reading app with month, previous reading, current reading, paid tick box",
            "Electricity metre reading app with month previous reading current reading units used and Bill at 8 rupees per unit and paid tick box").forEach { a ->
            val p = (Planner.build(a) as Planner.Built).plan
            assertEquals(a, listOf("Month", "Previous reading", "Current reading", "Units used", "Bill", "Paid"), p.columns.map { it.name })
            assertEquals(a, com.novarise.offgridstudio.data.FieldType.CHECK, p.columns.last().type)
        }
        val p = (Planner.build("meter reading app with bill at 8 rupees per unit") as Planner.Built).plan
        assertTrue(p.columns.none { it.name == "At" || it.name == "Amount" })
        assertTrue(p.columns.first { it.name == "Bill" }.formula.orEmpty().endsWith("* 8"))
    }

    @Test fun tiffinHeardBadly() {
        val p = (Planner.build("Tiffany service app with customer name mules per day Christ per meal days and monthly bill") as Planner.Built).plan
        assertTrue(p.name, p.name.contains("Tiffin"))
        assertNotNull(p.columns.first { it.name == "Bill" }.formula)
    }

    @Test fun meterSaidAnyWay() {
        listOf("Electricity meter readings with previous reading, current reading, units and bill at 8 rupees per unit\n→ Units and Bill are worked out automatically.",
            "electricity meter app with old reading, new reading, units consumed and bill at 8 rs per unit",
            "meter reading app with opening reading, closing reading, units used and bill at 8 rupees per unit, units and bill are calculated automatically").forEach { a ->
            val p = (Planner.build(a) as Planner.Built).plan
            assertEquals(a, listOf("Month", "Previous reading", "Current reading", "Units used", "Bill"), p.columns.map { it.name })
            assertEquals(a, "units_used * 8", p.columns.first { it.name == "Bill" }.formula)
        }
        val p = (Planner.build("meter reading app with bill at 7.5 rupees per unit") as Planner.Built).plan
        assertEquals("units_used * 7.5", p.columns.first { it.name == "Bill" }.formula)
    }

    @Test fun petClinicDropdownHoweverSaid() {
        listOf("Pet clinic with pet name, owner, species dog cat bird, vaccine date and next vaccine reminder → Pet, Owner, a Species choice (Dog / Cat / Bird), Vaccine date, Next vaccine, and a reminder before the next vaccine.",
            "Pet clinic with pet name, owner, species dog cat bird, vaccine date and next vaccine reminder",
            "pet clinic with pet name owner species dog cat bird vaccine date and next vaccine reminder",
            "Pet clinic with pet name, owner, species dropdown dog cat bird, vaccine date and next vaccine reminder",
            "Pet clinic with pet name, owner, species dog, cat, bird, vaccine date and next vaccine reminder",
            "Pet clinic with pet name, owner, species dog or cat or bird, vaccine date and remind me before next vaccine").forEach { a ->
            val p = (Planner.build(a) as Planner.Built).plan
            assertEquals(a, listOf("Pet", "Owner", "Species", "Vaccine date", "Next vaccine"), p.columns.map { it.name })
            assertEquals(a, listOf("Dog", "Cat", "Bird"), p.columns.first { it.name == "Species" }.options)
            assertEquals(a, "next_vaccine", p.reminder?.dateKey)
        }
    }
}
