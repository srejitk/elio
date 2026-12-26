package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.Activity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant

/**
 * Copies the data that cannot be rebuilt from the old elio.json into [target], once. Night cache, the synced-from day
 * and the old type-only learned activities are not copied. The file becomes elio.json.bak only after every write
 * succeeded; on an error it stays, and a later run copies again without doubling doses or check-ins.
 */
class LegacyImporter(private val file: File, private val target: Store) {
    /** Returns the recovery note when the file was unreadable (it is set aside as .corrupt), else null. */
    fun run(): String? {
        if (!file.exists()) return null
        val old = JsonStore(file)
        old.takeRecoveryNote()?.let { return it }

        old.profile()?.let(target::saveProfile)

        val haveDoses = target.doses(Instant.EPOCH).groupingBy { it }.eachCount().toMutableMap()
        for (d in old.doses(Instant.EPOCH)) {
            val n = haveDoses[d] ?: 0
            if (n > 0) haveDoses[d] = n - 1 else target.addDose(d)
        }
        val haveCheckIns = target.checkIns(Instant.EPOCH).groupingBy { it }.eachCount().toMutableMap()
        for (c in old.checkIns(Instant.EPOCH)) {
            val n = haveCheckIns[c] ?: 0
            if (n > 0) haveCheckIns[c] = n - 1 else target.addCheckIn(c)
        }

        old.sessions(Instant.EPOCH).forEach(target::upsertSession)
        target.saveDailyPts(old.dailyPts())
        old.activityOverrides().forEach { (id, a) -> target.saveActivityOverride(id, a) }
        // learnedByOrigin straight from the file: JsonStore.learnedActivities() also folds in the old type-only keys
        learnedByOrigin().forEach { (k, a) -> target.saveLearnedActivity(k, a) }

        val bak = File(file.absoluteFile.parentFile, file.name + ".bak")
        if (!file.renameTo(bak)) Files.move(file.toPath(), bak.toPath(), StandardCopyOption.REPLACE_EXISTING)
        return null
    }

    private fun learnedByOrigin(): Map<String, Activity> {
        val obj = Json.parseToJsonElement(file.readText()).jsonObject["learnedByOrigin"] as? JsonObject ?: return emptyMap()
        return obj.mapNotNull { (k, v) ->
            val a = v.jsonPrimitive.contentOrNull?.let { runCatching { Activity.valueOf(it) }.getOrNull() }
            a?.let { k to it }
        }.toMap()
    }
}
