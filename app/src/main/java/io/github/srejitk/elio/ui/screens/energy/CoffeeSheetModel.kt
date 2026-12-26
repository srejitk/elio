package io.github.srejitk.elio.ui.screens.energy

import io.github.srejitk.elio.ui.state.CoffeePreset
import io.github.srejitk.elio.ui.theme.Format
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the sheet says about the drink's caffeine against bed, and whether it is a caution. */
data class Verdict(val text: String, val caution: Boolean)

/** Pure text and forecast state for the one-screen caffeine sheet. */
object CoffeeSheetModel {
    fun nameFor(mg: Int, presets: List<CoffeePreset>, picked: String?): String {
        val preset = presets.firstOrNull { it.label == picked } ?: return "Custom"
        return if (preset.mg == mg) preset.label else "Custom"
    }

    fun verdict(f: CoffeeForecast, pending: Pair<Float, Int>?): Verdict {
        if (f.bedHour <= f.startHour + 1f / 60f) {
            if (pending == null) return Verdict("Past bedtime", false)
            val clearMin = clearMinute(f, pending)
            val rounded = ((clearMin + 2) / 5) * 5
            return Verdict("Past bedtime \u00b7 clear by ${clock(rounded)}", true)
        }
        val atBed = f.level(f.bedHour, pending)
        if (atBed > f.safeMg) {
            return Verdict("Still ${atBed.roundToInt()} mg at bed. That can cost deep sleep.", true)
        }
        val clearMin = clearMinute(f, pending)
        val rounded = ((clearMin + 2) / 5) * 5
        val gap = Math.round((f.bedHour * 60f - rounded).coerceAtLeast(0f))
        return Verdict("Clear by ${clock(rounded)} \u00b7 ${Format.duration(gap)} before bed", false)
    }

    fun primaryLabel(name: String, mg: Int, caution: Boolean, editing: Boolean): String = when {
        editing -> "Save"
        caution -> "Log anyway"
        else -> "Log ${name.lowercase()}, $mg mg"
    }

    fun forecastHour(at: Instant, now: Instant, zone: ZoneId): Float {
        val local = at.atZone(zone)
        val days = ChronoUnit.DAYS.between(local.toLocalDate(), now.atZone(zone).toLocalDate())
        return (local.hour + local.minute / 60f) - 24f * days
    }

    fun withoutDose(f: CoffeeForecast, hour: Float, mg: Int): CoffeeForecast {
        val i = f.doses.indices
            .filter { f.doses[it].second == mg }
            .minByOrNull { abs(f.doses[it].first - hour) } ?: return f
        if (abs(f.doses[i].first - hour) > 2f / 60f) return f
        return f.copy(doses = f.doses.filterIndexed { index, _ -> index != i })
    }

    /** First whole minute after the dose has absorbed where the level sits below the safe line. */
    private fun clearMinute(f: CoffeeForecast, pending: Pair<Float, Int>?): Int {
        val doseHour = pending?.first ?: f.startHour
        val start = ((doseHour + 0.5f) * 60f).roundToInt()
        val end = ((maxOf(f.bedHour, doseHour + 0.5f) + 48f) * 60f).roundToInt()
        var m = start
        while (m <= end) {
            if (f.level(m / 60f, pending) < f.safeMg) return m
            m++
        }
        return end
    }

    private fun clock(minute: Int): String {
        val m = minute.coerceAtLeast(0) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }
}
