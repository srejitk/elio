package io.github.srejitk.elio.ui.screens.details

import androidx.compose.runtime.Composable
import io.github.srejitk.elio.ui.screens.detail.HrvDetailBody
import io.github.srejitk.elio.ui.screens.detail.RegularityDetailBody
import io.github.srejitk.elio.ui.screens.detail.StagesDetailBody
import io.github.srejitk.elio.ui.screens.detail.Vo2DetailBody
import io.github.srejitk.elio.ui.screens.energy.EnergyDetailBody
import io.github.srejitk.elio.ui.screens.sleep.SleepDetailBody
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.DetailMetric
import io.github.srejitk.elio.ui.state.EnergyState
import io.github.srejitk.elio.ui.state.LoggedDoseUi
import io.github.srejitk.elio.ui.state.RegularityState
import io.github.srejitk.elio.ui.state.SeriesDetailState
import io.github.srejitk.elio.ui.state.SleepState
import io.github.srejitk.elio.ui.state.StagesState

/** What each Detail shows; a null state drops that metric's chip. */
data class DetailsStates(
    val sleep: SleepState? = null, val stages: StagesState? = null, val regularity: RegularityState? = null,
    val hrv: SeriesDetailState? = null, val vo2: SeriesDetailState? = null, val energy: EnergyState? = null,
    val syncedAt: String? = null, val stagesNight: String? = null, val energyNow: String? = null,
)

data class DetailsActions(
    val onRemind: () -> Unit = {}, val onStartRun: (() -> Unit)? = null,
    val onDip: (String) -> Unit = {}, val onPrimary: (String?) -> Unit = {}, val onLogCoffee: () -> Unit = {},
    val onDeleteDose: (LoggedDoseUi) -> Unit = {},
    val onCheckIn: (Int) -> Unit = {},
)

internal fun DetailsStates.available(): List<DetailMetric> = DetailMetric.entries.filter { has(it) }

private fun DetailsStates.has(m: DetailMetric) = when (m) {
    DetailMetric.SLEEP -> sleep != null
    DetailMetric.STAGES -> stages != null
    DetailMetric.REGULARITY -> regularity != null
    DetailMetric.HRV -> hrv != null
    DetailMetric.VO2 -> vo2 != null
    DetailMetric.ENERGY -> energy != null
}

internal fun DetailsStates.hero(m: DetailMetric): DetailHeroUi? = when (m) {
    DetailMetric.SLEEP -> sleep?.hero
    DetailMetric.STAGES -> stages?.hero
    DetailMetric.REGULARITY -> regularity?.hero
    DetailMetric.HRV -> hrv?.hero
    DetailMetric.VO2 -> vo2?.hero
    DetailMetric.ENERGY -> energy?.hero
}

internal fun detailTitle(m: DetailMetric): String = when (m) {
    DetailMetric.SLEEP -> "Sleep"
    DetailMetric.STAGES -> "Sleep stages"
    DetailMetric.REGULARITY -> "Regularity"
    DetailMetric.HRV -> "Heart rate variability"
    DetailMetric.VO2 -> "VO2 max"
    DetailMetric.ENERGY -> "Energy"
}

private val nightOf = Regex("night (\\d+) of (\\d+)")

/** The night count the body's chart title shows: Sleep's own list, Regularity's longer of bed/wake. */
internal fun DetailsStates.nightCount(m: DetailMetric): Int = when (m) {
    DetailMetric.REGULARITY -> regularity?.let { maxOf(it.bedHours.size, it.wakeHours.size) } ?: 14
    else -> sleep?.nights?.size?.takeIf { it > 0 } ?: 14
}

/** HRV body shows 30 nights, or all of them when fewer than 31 are held back (see SeriesDetailScreen). */
internal fun DetailsStates.hrvNights(): Int = hrv?.series?.size?.let { if (it > 30) 30 else it } ?: 30

internal fun DetailsStates.span(m: DetailMetric): String {
    val early = hero(m)?.learning?.let { nightOf.find(it) }?.let { "Night ${it.groupValues[1]} of ${it.groupValues[2]}" }
    val sync = syncedAt?.let { " \u00b7 synced $it" } ?: ""
    return when (m) {
        DetailMetric.SLEEP, DetailMetric.REGULARITY -> "${early ?: "Last ${nightCount(m)} nights"}$sync"
        DetailMetric.STAGES -> stagesNight?.let { "Last night \u00b7 $it" } ?: "Last night"
        DetailMetric.HRV -> if (hrv?.series.isNullOrEmpty()) "Not from your device" else "Last ${hrvNights()} nights$sync"
        DetailMetric.VO2 -> if (vo2?.hero?.key == "\u2014") "No estimate yet" else "Last 90 days$sync"
        DetailMetric.ENERGY -> energyNow?.let { "Today \u00b7 $it" } ?: "Today"
    }
}

/** Details: [initial] is the entry metric; chips switch inside [DetailsScreen], never pushing nav entries. */
@Composable
fun DetailsRoute(initial: DetailMetric, states: DetailsStates, onBack: () -> Unit, actions: DetailsActions) {
    val available = states.available()
    DetailsScreen(
        initial = if (initial in available) initial else available.firstOrNull() ?: initial,
        available = available, title = ::detailTitle, span = { states.span(it) }, hero = { states.hero(it) }, onBack = onBack,
    ) { m ->
        when (m) {
            DetailMetric.SLEEP -> states.sleep?.let { SleepDetailBody(it, actions.onRemind) }
            DetailMetric.STAGES -> states.stages?.let { StagesDetailBody(it) }
            DetailMetric.REGULARITY -> states.regularity?.let { RegularityDetailBody(it) }
            DetailMetric.HRV -> states.hrv?.let { HrvDetailBody(it, actions.onStartRun) }
            DetailMetric.VO2 -> states.vo2?.let { Vo2DetailBody(it, actions.onStartRun) }
            DetailMetric.ENERGY -> states.energy?.let {
                EnergyDetailBody(it, actions.onDip, actions.onPrimary, actions.onLogCoffee, actions.onDeleteDose, actions.onCheckIn)
            }
        }
    }
}
