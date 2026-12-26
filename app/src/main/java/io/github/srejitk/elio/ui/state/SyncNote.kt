package io.github.srejitk.elio.ui.state

import android.content.Context
import java.time.LocalDate

/** Now without the background-sync note: the question about last night, which waits behind it, takes its place. */
fun TodayState.withoutSyncNote(): TodayState =
    if (note?.kind != NowNoteKind.SYNC_PAUSED && note?.kind != NowNoteKind.SYNC_FAILED) this
    else copy(syncNote = null, note = TodayBuilder.nowNote(mode, null, null, sleepCheck))

/** The day "Not now" was tapped on the background-sync note: it stays away until the next one. */
class SyncNoteStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("elio_cues", Context.MODE_PRIVATE)

    fun hiddenOn(): LocalDate? =
        prefs.getString("sync_note_hidden", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun hide(day: LocalDate) {
        prefs.edit().putString("sync_note_hidden", day.toString()).apply()
    }
}
