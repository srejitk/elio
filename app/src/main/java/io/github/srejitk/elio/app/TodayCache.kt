package io.github.srejitk.elio.app

import io.github.srejitk.elio.ui.state.TodayState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate

/** A published Today and the logical day it is for. */
class CachedToday(val date: LocalDate, val state: TodayState, val savedAtMs: Long = 0L)

/** The last Today published after a successful Health Connect read, kept to show at once on the next start. */
interface TodayCache {
    fun load(): CachedToday? = null
    fun save(date: LocalDate, state: TodayState) {}
}

object NoTodayCache : TodayCache

@Serializable private data class TodayFile(val date: String, val state: TodayState, val savedAtMs: Long = 0L)

/** A small JSON file beside the main store. A missing, unreadable or unwritable file is just no cache. */
class FileTodayCache(private val file: File) : TodayCache {
    private val json = Json { ignoreUnknownKeys = true; allowSpecialFloatingPointValues = true }

    override fun load(): CachedToday? = runCatching {
        json.decodeFromString(TodayFile.serializer(), file.readText()).let { CachedToday(LocalDate.parse(it.date), it.state, it.savedAtMs) }
    }.getOrNull()

    override fun save(date: LocalDate, state: TodayState) {
        runCatching {
            val tmp = File(file.absoluteFile.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(TodayFile.serializer(), TodayFile(date.toString(), state, System.currentTimeMillis())))
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

/** Tells [onSaved] after every save so the home-screen widget can redraw from the new file. */
class NotifyingTodayCache(private val inner: TodayCache, private val onSaved: () -> Unit) : TodayCache {
    override fun load(): CachedToday? = inner.load()
    override fun save(date: LocalDate, state: TodayState) {
        inner.save(date, state)
        onSaved()
    }
}
