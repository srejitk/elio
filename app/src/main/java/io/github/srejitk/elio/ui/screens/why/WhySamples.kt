package io.github.srejitk.elio.ui.screens.why

import io.github.srejitk.elio.ui.state.ContributorUi
import io.github.srejitk.elio.ui.state.WhyState

object WhySamples {
    val wed21 = WhyState(
        directive = "Good to play tonight. Warm up longer.",
        budgetLine = "900 pts today, usual 940",
        contributors = listOf(
            ContributorUi("Sleep", "7h 20, 25 min short of need", "−20 pts", null, -20),
            ContributorUi("Recovery signal", "HRV 58 ms, normal range", "0", "hrv"),
            ContributorUi("Resting heart", "54 bpm, breathing normal", "0", null),
            ContributorUi("Legs", "Loaded from Monday's run", "−20 pts", null, -20),
        ),
        summary = "40 pts lower than usual: slept 25 min short, legs still loaded.",
    )
}
