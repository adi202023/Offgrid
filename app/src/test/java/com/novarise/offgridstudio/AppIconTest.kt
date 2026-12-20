package com.novarise.offgridstudio

import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.platform.AppIcon
import org.junit.Assert.assertEquals
import org.junit.Test

/** The icon says what the app is for: a tailor gets scissors, a clothes shop never does. */
class AppIconTest {
    private fun icon(ask: String) = AppIcon.look((Planner.build(ask) as Planner.Built).plan).symbol

    @Test fun iconFitsTheWork() {
        mapOf(
            "app for my tailoring orders" to "✂️",
            "tiffin service app with customer name, meals per day, price per meal, days and monthly bill" to "🍱",
            "electricity meter reading app with previous reading, current reading, units used and bill at 8 rupees per unit" to "⚡",
            "gym members app with name, phone, fee, due date and paid tick box" to "🏋️",
            "pet clinic with pet name, owner, species dog cat bird, vaccine date and next vaccine reminder" to "🐾",
            "milk delivery app with litres and rate" to "🥛",
        ).forEach { (ask, want) -> assertEquals(ask, want, icon(ask)) }
    }
}
