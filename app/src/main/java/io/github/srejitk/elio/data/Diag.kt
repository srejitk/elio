package io.github.srejitk.elio.data

import android.util.Log

/**
 * Warning lines under the "Elio" tag for failures the app recovers from on its own. They name what failed and the
 * exception's class only, never its message or any record: messages can carry health data. Log failures (no Android
 * runtime in plain JVM tests) are swallowed.
 */
object Diag {
    fun failed(what: String, e: Throwable) = warn("$what failed: ${e.javaClass.simpleName}")

    fun warn(msg: String) {
        try { Log.w("Elio", msg) } catch (_: RuntimeException) {} // the logger itself; nothing left to tell
    }
}
