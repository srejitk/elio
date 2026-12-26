package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** The store file in bad shape, and the repository reading around a failing Health Connect. */
class StoreWorstCaseTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun file() = File(tmp.root, "elio.json")

    @Test fun nonJsonFileIsSetAsideAndTheNoteIsGivenOnce() {
        file().writeText("\u0000\u0000garbage")
        val s = JsonStore(file())
        assertNull(s.profile())
        assertEquals("Saved data was unreadable, so Elio started fresh. The old copy is kept.", s.takeRecoveryNote())
        assertNull("only once", s.takeRecoveryNote())
        assertTrue(File(tmp.root, "elio.json.corrupt").exists())
        assertFalse(file().exists())
    }

    @Test fun wrongShapeJsonIsAlsoCorrupt() {
        file().writeText("""{"profile": {"age": "old"}}""")
        val s = JsonStore(file())
        assertNull(s.profile())
        assertNotNull(s.takeRecoveryNote())
        assertTrue(File(tmp.root, "elio.json.corrupt").exists())
    }

    @Test fun emptyFileIsCorruptNotCrash() {
        file().writeText("")
        val s = JsonStore(file())
        assertTrue(s.doses(Instant.EPOCH).isEmpty())
        assertNotNull(s.takeRecoveryNote())
    }

    @Test fun healthyOrMissingFileGivesNoNote() {
        assertNull(JsonStore(file()).takeRecoveryNote())
        JsonStore(file()).saveDailyPts(LocalDate.of(2026, 10, 1), 3)
        assertNull(JsonStore(file()).takeRecoveryNote())
    }

    @Test fun anOldCorruptCopyIsReplacedNotBlockingASecondRecovery() {
        File(tmp.root, "elio.json.corrupt").writeText("older")
        file().writeText("{bad")
        val s = JsonStore(file())
        assertNull(s.profile())
        assertEquals("{bad", File(tmp.root, "elio.json.corrupt").readText())
        assertNotNull(s.takeRecoveryNote())
    }

    @Test fun aDamagedDailyPointsKeyIsSkippedNotFatal() {
        file().writeText("""{"dailyPts": {"2026-10-01": 5, "not-a-date": 9, "2026-13-45": 2}}""")
        val s = JsonStore(file())
        assertEquals(mapOf(LocalDate.of(2026, 10, 1) to 5), s.dailyPts())
        assertNull("the file itself was readable", s.takeRecoveryNote())
    }

    @Test fun aWriteThatFailsThrowsAndLeavesTheOldDataIntact() {
        val dir = tmp.newFolder("ro")
        val f = File(dir, "elio.json")
        val s = JsonStore(f)
        s.addDose(CaffeineDose(Instant.ofEpochMilli(1000), 95.0))
        dir.setWritable(false)
        try {
            org.junit.Assume.assumeFalse("root ignores file modes", runCatching { File(dir, "probe").createNewFile() }.getOrDefault(false))
            try { s.addDose(CaffeineDose(Instant.ofEpochMilli(2000), 65.0)); fail("expected a write failure") } catch (e: java.io.IOException) { }
            assertEquals("a failed write is not cached as saved", 1, s.doses(Instant.EPOCH).size)
            assertEquals(1, JsonStore(f).doses(Instant.EPOCH).size)
        } finally {
            dir.setWritable(true)
        }
    }
}
