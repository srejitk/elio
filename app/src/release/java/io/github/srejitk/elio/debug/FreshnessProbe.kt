package io.github.srejitk.elio.debug

import android.content.Context

/** Release build: no probe. */
object FreshnessProbe {
    @Suppress("UNUSED_PARAMETER")
    suspend fun record(context: Context, source: String) {}
}
