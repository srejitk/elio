package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DEFAULT_DRINKS
import io.github.srejitk.elio.data.Drink
import io.github.srejitk.elio.data.ORIGINAL_DRINKS
import io.github.srejitk.elio.data.Profile
import org.junit.Assert.assertEquals
import org.junit.Test

class DrinksTest {
    @Test fun defaults() {
        assertEquals(listOf("Espresso" to 65, "Filter coffee" to 110, "Coffee" to 95, "Cold coffee" to 120, "Ginger tea" to 40,
            "Diet Coke" to 42, "Energy drink" to 80), ORIGINAL_DRINKS.map { it.name to it.mg })
        assertEquals(listOf("Coffee" to 95, "Espresso" to 65, "Instant coffee" to 60, "Black tea" to 45, "Green tea" to 30,
            "Cola" to 35, "Energy drink" to 80), DEFAULT_DRINKS.map { it.name to it.mg })
        // a logged dose is named by its amount, so no two drinks may share one
        assertEquals(DEFAULT_DRINKS.size, DEFAULT_DRINKS.map { it.mg }.toSet().size)
    }

    @Test fun recent_first() {
        assertEquals(CoffeePreset("Cola", 35), orderedPresets(DEFAULT_DRINKS, listOf("Cola")).first())
        assertEquals(listOf(CoffeePreset("Tea", 45), CoffeePreset("Coffee", 95)),
            orderedPresets(listOf(Drink("Tea", 45), Drink("Coffee", 95)), emptyList()))
    }

    @Test fun recent_dedup() {
        val p = orderedPresets(DEFAULT_DRINKS, listOf("Coffee", "Coffee", "Espresso"))
        assertEquals(listOf("Coffee", "Espresso"), p.take(2).map { it.label })
        assertEquals(7, p.size)
    }

    @Test fun profile_without_drinks_gets_defaults() {
        assertEquals(DEFAULT_DRINKS, Profile(30, true, 75.0).drinks)
    }

    @Test fun state_unknown_mg() {
        assertEquals("Caffeine", TodayBuilder.drinkFor(7))
        assertEquals("First", TodayBuilder.drinkFor(50, listOf(Drink("First", 50), Drink("Second", 50))))
    }

    @Test fun long_names_are_cut_to_24() {
        val p = orderedPresets(listOf(Drink("x".repeat(40), 10)), emptyList())
        assertEquals(24, p.single().label.length)
    }
}
