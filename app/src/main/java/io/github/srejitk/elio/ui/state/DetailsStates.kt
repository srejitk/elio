package io.github.srejitk.elio.ui.state

/** The six Details, in chip order. */
enum class DetailMetric(val label: String) {
    SLEEP("Sleep"),
    STAGES("Stages"),
    REGULARITY("Regularity"),
    HRV("HRV"),
    VO2("VO2 max"),
    ENERGY("Energy")
}

/** The hero card on a Detail: [eyebrow], big [key] with optional [unit], two title lines, and the baseline [learning] note. */
data class DetailHeroUi(
    val eyebrow: String, val key: String, val unit: String?, val title1: String, val title2: String,
    val learning: String? = null,
)
