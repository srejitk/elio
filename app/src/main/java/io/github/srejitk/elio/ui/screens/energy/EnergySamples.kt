package io.github.srejitk.elio.ui.screens.energy

import io.github.srejitk.elio.engine.WindowKind
import io.github.srejitk.elio.ui.state.CaffeinePoint
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.DipOption
import io.github.srejitk.elio.ui.state.EnergyState
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.state.FeltHistoryUi
import io.github.srejitk.elio.ui.state.FeltHourUi
import io.github.srejitk.elio.ui.state.LogCoffeeState
import io.github.srejitk.elio.ui.state.LoggedDoseUi
import io.github.srejitk.elio.ui.state.WindowUi
import io.github.srejitk.elio.ui.state.orderedPresets

/** Mon 14 Dec 2026, 15:30: coffee 08:30 (95 mg), 12 mg left at 23:30, last call 14:20, dip 14:30-16:30. */
object EnergySamples {
    private fun x(h: Float) = (h - 6f) / 18f

    private val alert = listOf(6f to .3f, 8f to .55f, 10.5f to .9f, 12f to .8f, 13.5f to .5f, 15.5f to .2f, 17f to .5f, 19.25f to .78f, 21f to .5f, 22f to .3f, 24f to .15f)
    private fun alertAt(h: Float): Float {
        for (i in 1 until alert.size) {
            if (h <= alert[i].first) {
                val (h0, y0) = alert[i - 1]; val (h1, y1) = alert[i]
                return y0 + (y1 - y0) * (h - h0) / (h1 - h0)
            }
        }
        return alert.last().second
    }
    private fun caff(h: Float): Float = if (h <= 8.5f) 0f else 95f * (1 - Math.exp(-((h - 8.5) / .45)).toFloat()) * Math.pow(.5, (h - 8.5) / 5.0).toFloat()

    val energy = EnergyState(
        syncedLine = "Synced 06:58",
        strip = EnergyStripUi(
            title = "Coffee by 14:20",
            curve = (0..72).map { i -> val h = 6f + i * .25f; x(h) to alertAt(h) },
            nowX = x(15.5f),
            windows = listOf(
                WindowUi(WindowKind.SHARP, "Sharp", x(9f), x(12f)), WindowUi(WindowKind.DIP, "Dip", x(14.5f), x(16.5f)),
                WindowUi(WindowKind.SECOND_WIND, "Second wind", x(18f), x(20.5f)), WindowUi(WindowKind.WIND_DOWN, "Wind-down", x(22f), x(23.5f)),
            ),
            coffeeXs = listOf(x(8.5f)), lastCallX = x(14f + 20f / 60), bedX = x(23.5f), footer = "",
        ),
        caffeine = (0..72).map { i -> val h = 6f + i * .25f; CaffeinePoint(x(h), caff(h)) },
        coffeeLine = "Coffee at 08:30 lifted you most around 10:00 and is mostly gone.",
        lastCallLabel = "Last call 14:20", lateX = x(14f + 20f / 60), tooLateX = x(16f),
        dipTitle = "For the dip, pick one",
        dipOptions = listOf(
            DipOption("nap", "20-min nap", "15:45 \u00b7 bed stays 23:30", false),
            DipOption("walk", "10-min walk", "15:45 \u00b7 20 pts from reserve", true),
        ),
        checkInRating = 3, checkInLine = "Saved.", primaryLabel = "Set 15:45 walk",
        loggedToday = listOf(LoggedDoseUi(1_000L, 95, "08:30", "Coffee")),
        felt = FeltHistoryUi(
            (0..15).map { j -> val h = 7 + j; FeltHourUi("%02d:00".format(h), if (h < 8 || h > 20) null else if (h == 15) 2.2f else if (h == 14) 2.9f else 3.5f, 3, h == 15) },
            "Curve says 15:25; you usually feel it around 15:00. Plan the walk a little early.",
        ),
        safeMg = 40f,
        hero = DetailHeroUi("Caffeine at bed", "12", "mg", "In your afternoon dip until 16:30.", "Skip coffee: last call was 14:20."),
    )

    val logCoffee = LogCoffeeState(
        presets = orderedPresets(io.github.srejitk.elio.data.ORIGINAL_DRINKS, emptyList()),
        residualLine = "About 33 mg left at bed, 22:45.", lastCallLine = "Last call is 14:00.", nowMin = 640,
        zone = java.time.ZoneOffset.UTC, dayStartMs = java.time.Instant.parse("2026-10-21T00:00:00Z").toEpochMilli(),
    )
}
