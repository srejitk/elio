package io.github.srejitk.elio.data

import android.util.Log

/** Timing lines under the "ElioPerf" tag. Log failures (no Android runtime in JVM tests) are swallowed. */
object Perf {
    fun log(msg: String) {
        try { Log.d("ElioPerf", msg) } catch (_: RuntimeException) {} // the logger itself; nothing left to tell
    }

    /** Runs [block] and logs "[what] n=[count] ms"; [count] is the record count when the result has one. */
    inline fun <T> timed(what: String, count: (T) -> Int = { -1 }, block: () -> T): T {
        val t0 = System.nanoTime()
        val r = block()
        log("$what n=${count(r)} ${(System.nanoTime() - t0) / 1_000_000} ms")
        return r
    }
}
