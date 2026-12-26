package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.detail.DetailSamples
import io.github.srejitk.elio.ui.screens.details.DetailsActions
import io.github.srejitk.elio.ui.screens.details.DetailsRoute
import io.github.srejitk.elio.ui.screens.details.DetailsStates
import io.github.srejitk.elio.ui.screens.energy.EnergySamples
import io.github.srejitk.elio.ui.screens.sleep.SleepSamples
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.DetailMetric
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DetailsShotTest {
    private val sleepHero = DetailHeroUi("Sleep debt", "7h 58", null, "Well behind on sleep.", "Bed by 23:30.")
    private val stagesHero = DetailHeroUi("Asleep", "7h 20", null, "Deep came early.", "Nothing to change.")
    private val all = DetailsStates(
        SleepSamples.mon14.copy(hero = sleepHero), DetailSamples.stages.copy(hero = stagesHero), DetailSamples.regularity,
        DetailSamples.hrv, DetailSamples.vo2, EnergySamples.energy,
        syncedAt = "06:58", stagesNight = "Sun 13 \u2013 Mon 14 Dec", energyNow = "Mon 14 Dec \u00b7 15:30",
    )

    private fun page(name: String, m: DetailMetric, s: DetailsStates = all, scale: Float = 1f, h: Int = 1000) =
        shoot("details", name, fontScale = scale, height = h) { DetailsRoute(m, s, {}, DetailsActions()) }

    @Test fun sleep() = page("sleep", DetailMetric.SLEEP)

    @Test fun stages() = page("stages", DetailMetric.STAGES)

    @Test fun regularity() = page("regularity", DetailMetric.REGULARITY)

    @Test fun hrv() = page("hrv", DetailMetric.HRV)

    @Test fun vo2() = page("vo2", DetailMetric.VO2)

    @Test fun energy() = page("energy", DetailMetric.ENERGY)

    @Test fun learning() = page("learning", DetailMetric.SLEEP, all.copy(sleep = all.sleep!!.copy(hero = sleepHero.copy(learning = "Learning your baseline · night 4 of 14"))))

    @Test fun noHrv() = page("no-hrv", DetailMetric.HRV, all.copy(hrv = DetailSamples.hrvNoDevice))

    @Test fun font130() = page("font130", DetailMetric.SLEEP, scale = 1.3f, h = 1100)
}
