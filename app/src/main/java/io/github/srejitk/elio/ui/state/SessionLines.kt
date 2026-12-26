package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.HcMappers
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.Source
import io.github.srejitk.elio.engine.isEveryday
import io.github.srejitk.elio.ui.theme.Format

/** Session text shared by the Today, day and week rows and the session summary. */
internal object SessionLines {
    /** "34 min in zone 2+" for everyday activity. */
    fun everyday(s: ActivitySession): String = "${Format.duration((s.activeSec ?: 0) / 60)} in zone 2+"

    /** Everyday activity's one row: "Everyday activity", "34 min in zone 2+", its pts. */
    fun everydayRow(s: ActivitySession): SessionRowUi =
        SessionRowUi(s.id, Activity.EVERYDAY, Format.activityName(Activity.EVERYDAY), everyday(s), s.pts, true)

    /** "from Samsung Health" for a session another app (not Zepp, the strap's own) wrote; null otherwise. */
    fun fromApp(s: ActivitySession): String? =
        if (s.source == Source.OTHER) "from ${HcMappers.appName(s.origin)}" else null

    /** Day detail rows open the session's screen (relabel for other apps' sessions, the after screen for Elio's); everyday activity has none. */
    fun canOpen(s: ActivitySession): Boolean = !s.isEveryday

    /** Sessions other apps wrote can be corrected; Elio's own and everyday activity cannot. */
    fun canRelabel(s: ActivitySession): Boolean = s.source != Source.ELIO && !s.isEveryday
}
