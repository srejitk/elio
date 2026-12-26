package io.github.srejitk.elio.ui.screens.energy

import io.github.srejitk.elio.ui.state.CoffeePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class CoffeeSheetModelTest {
    private val presets = listOf(CoffeePreset("Espresso", 65), CoffeePreset("Coffee", 95), CoffeePreset("Cold coffee", 120))
    private val forecast = CoffeeForecast(emptyList(), safeMg = 40f, startHour = 8f, bedHour = 23.5f, bedLabel = "23:30")

    @Test fun presetName() {
        assertEquals("Coffee", CoffeeSheetModel.nameFor(95, presets, "Coffee"))
    }

    @Test fun customName() {
        assertEquals("Custom", CoffeeSheetModel.nameFor(100, presets, "Coffee"))
        assertEquals("Custom", CoffeeSheetModel.nameFor(95, presets, null))
        assertEquals("Custom", CoffeeSheetModel.nameFor(95, presets, "Caffeine"))
    }

    @Test fun clearBy() {
        val pending = (14f + 10f / 60f) to 95
        assertEquals(
            Verdict("Clear by 20:25 \u00b7 3h 05 before bed", false),
            CoffeeSheetModel.verdict(forecast, pending),
        )
    }

    @Test fun pastBedtimeSaysSo() {
        val f = forecast.copy(startHour = 1.9f, bedHour = 1.9f)
        val v = CoffeeSheetModel.verdict(f, 1.9f to 95)
        assertTrue(v.text.startsWith("Past bedtime \u00b7 clear by "))
        assertTrue(v.caution)
    }

    @Test fun pastBedtimeNoDose() {
        val f = forecast.copy(startHour = 1.9f, bedHour = 1.9f)
        assertEquals(Verdict("Past bedtime", false), CoffeeSheetModel.verdict(f, null))
    }

    @Test fun beforeBedUnchanged() {
        val pending = (14f + 10f / 60f) to 95
        assertEquals(
            Verdict("Clear by 20:25 \u00b7 3h 05 before bed", false),
            CoffeeSheetModel.verdict(forecast, pending),
        )
    }

    @Test fun stillAtBed() {
        // 104 mg exactly 5 h before bed leaves 52 mg at bed.
        val v = CoffeeSheetModel.verdict(forecast.copy(doses = listOf(18.5f to 104)), null)
        assertEquals("Still 52 mg at bed. That can cost deep sleep.", v.text)
        assertTrue(v.caution)
    }

    @Test fun labels() {
        assertEquals("Log coffee, 95 mg", CoffeeSheetModel.primaryLabel("Coffee", 95, false, false))
        assertEquals("Log anyway", CoffeeSheetModel.primaryLabel("Coffee", 95, true, false))
        assertEquals("Save", CoffeeSheetModel.primaryLabel("Coffee", 95, true, true))
        assertFalse(CoffeeSheetModel.verdict(forecast, (14f + 10f / 60f) to 95).caution)
    }

    @Test fun withoutDoseRemovesNearestMatch() {
        val f = forecast.copy(doses = listOf(8.5f to 95, 8.53f to 95))
        val r = CoffeeSheetModel.withoutDose(f, 8.52f, 95)
        assertEquals(listOf(8.5f to 95), r.doses)
        assertEquals(f.safeMg, r.safeMg)
    }

    @Test fun withoutDoseIgnoresOtherAmounts() {
        val f = forecast.copy(doses = listOf(8.5f to 65, 8.51f to 95))
        assertEquals(listOf(8.5f to 65), CoffeeSheetModel.withoutDose(f, 8.5f, 95).doses)
        val g = forecast.copy(doses = listOf(8.5f to 65))
        assertEquals(g, CoffeeSheetModel.withoutDose(g, 8.5f, 95))
    }

    @Test fun withoutDoseKeepsForecastWhenNothingNear() {
        val f = forecast.copy(doses = listOf(8.5f to 95))
        assertEquals(f, CoffeeSheetModel.withoutDose(f, 14f, 95))
    }

    @Test fun forecastHourForYesterdayIsBeforeStart() {
        val now = Instant.parse("2026-12-15T10:00:00Z")
        val at = Instant.parse("2026-12-14T22:00:00Z")
        assertEquals(-2f, CoffeeSheetModel.forecastHour(at, now, ZoneId.of("UTC")), 0.0001f)
    }

    @Test fun forecastHourIgnoresStaleStart() {
        val zone = ZoneId.of("UTC")
        val tick = Instant.parse("2026-12-15T10:15:00Z")
        val at = Instant.parse("2026-12-15T09:00:00Z")
        val f = forecast.copy(doses = listOf(9f to 95), startHour = 10f)
        val hour = CoffeeSheetModel.forecastHour(at, tick, zone)
        assertEquals(9f, hour, 0.0001f)
        assertTrue(CoffeeSheetModel.withoutDose(f, hour, 95).doses.isEmpty())
    }

    @Test fun editPreviewMovesVerdict() {
        val zone = ZoneId.of("UTC")
        val now = Instant.parse("2026-12-15T23:00:00Z")
        val oldAt = Instant.parse("2026-12-15T08:30:00Z")
        val newAt = Instant.parse("2026-12-15T22:00:00Z")
        val f = forecast.copy(doses = listOf(8.5f to 95), startHour = 23f)
        assertFalse(CoffeeSheetModel.verdict(f, null).caution)
        val shown = CoffeeSheetModel.withoutDose(f, CoffeeSheetModel.forecastHour(oldAt, now, zone), 95)
        assertTrue(shown.doses.isEmpty())
        val pending = CoffeeSheetModel.forecastHour(newAt, now, zone) to 300
        assertTrue(CoffeeSheetModel.verdict(shown, pending).caution)
    }
}
