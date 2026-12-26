package io.github.srejitk.elio.ui.state

/**
 * One line of what Elio reads from Health Connect or saves there, for the first run and the page Android opens from
 * Health Connect. [permissions] are the names after "android.permission.health.".
 */
data class HealthConnectUse(val saves: Boolean, val what: String, val why: String, val permissions: Set<String>)

/** Everything Elio asks Health Connect for. A test holds this to the manifest; `PRIVACY.md` has the same list. */
val HEALTH_CONNECT_USES: List<HealthConnectUse> = listOf(
    HealthConnectUse(false, "Sleep", "Your sleep need and tonight\u2019s bedtime", setOf("READ_SLEEP")),
    HealthConnectUse(false, "Heart rate", "Points and heart-rate zones", setOf("READ_HEART_RATE")),
    HealthConnectUse(
        false, "Heart rate variability, resting heart rate, breathing rate and blood oxygen", "How recovered you are",
        setOf("READ_HEART_RATE_VARIABILITY", "READ_RESTING_HEART_RATE", "READ_RESPIRATORY_RATE", "READ_OXYGEN_SATURATION"),
    ),
    HealthConnectUse(
        false, "Steps and exercise", "Everyday movement, and workouts from your other apps", setOf("READ_STEPS", "READ_EXERCISE"),
    ),
    HealthConnectUse(false, "VO2 max", "Your fitness trend", setOf("READ_VO2_MAX")),
    HealthConnectUse(false, "Height", "Body measures, if you haven\u2019t entered it", setOf("READ_HEIGHT")),
    HealthConnectUse(false, "Weight", "Not used yet. Elio goes by the weight you enter", setOf("READ_WEIGHT")),
    HealthConnectUse(
        false, "Mindfulness sessions", "Brings back meditations you recorded in Elio, after a reinstall", setOf("READ_MINDFULNESS"),
    ),
    HealthConnectUse(
        false, "Older and background data", "Records from more than 30 days ago, and new ones while Elio is closed",
        setOf("READ_HEALTH_DATA_HISTORY", "READ_HEALTH_DATA_IN_BACKGROUND"),
    ),
    HealthConnectUse(true, "Sessions and meditations", "The ones you record in Elio", setOf("WRITE_EXERCISE", "WRITE_MINDFULNESS")),
    HealthConnectUse(true, "Heart rate", "From your Bluetooth strap, during a session", setOf("WRITE_HEART_RATE")),
    HealthConnectUse(true, "Caffeine and water", "What you log in Elio", setOf("WRITE_NUTRITION", "WRITE_HYDRATION")),
)
