package io.github.srejitk.elio.data

import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.data.db.ProfileRow
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.Defaults
import io.github.srejitk.elio.engine.RoomOption
import io.github.srejitk.elio.ui.state.TodayBuilder
import io.github.srejitk.elio.ui.state.TodayMode
import io.github.srejitk.elio.ui.state.WeekBuilder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** An install from before there were two sets of defaults keeps every value it ran on; a new user starts from the general ones. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefaultsUpgradeTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var db: ElioDatabase
    private lateinit var store: RoomStore
    private val date = LocalDate.of(2026, 12, 24)
    private val oldRow = """{"age":34,"male":true,"weightKg":80.5,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}"""

    @Before fun setUp() { db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()); store = RoomStore(db) }

    @After fun tearDown() { db.close() }

    /** A day with nothing recorded, so every number comes from a default. */
    private fun emptyDay(p: Profile, at: LocalTime = LocalTime.of(10, 5)) = DayModelFactory.build(
        DaySnapshot(date, ZoneOffset.UTC, date.atTime(at).toInstant(ZoneOffset.UTC), p, emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), null, null, null),
    )

    @Test fun anExistingInstallKeepsItsValues() {
        db.dao().putProfile(ProfileRow(1, oldRow))
        val p = store.profile()!!
        val m = emptyDay(p)
        assertEquals(LocalTime.of(6, 45), m.wakeTarget)
        assertEquals(date.atTime(22, 30).toInstant(ZoneOffset.UTC), m.lightsOut)
        assertEquals(900, m.budgetPts)
        assertEquals(listOf(RoomOption(Activity.TABLE_TENNIS, 80), RoomOption(Activity.RUN, 105)), m.plan.roomFor)
        assertEquals(ORIGINAL_DRINKS, p.drinks)
        assertEquals(LocalTime.of(6, 45), WeekBuilder.settings(p, null).learnedWake)
        val today = TodayBuilder.today(m, false)
        assertEquals(TodayMode.NOT_SYNCED, today.mode)
        assertEquals(listOf(Activity.TABLE_TENNIS, Activity.RUN, Activity.WALK, Activity.STRENGTH, Activity.BADMINTON, Activity.MEDITATION), today.quickStart)
    }

    @Test fun changingASettingKeepsThemToo() {
        db.dao().putProfile(ProfileRow(1, oldRow))
        store.saveProfile(store.profile()!!.copy(sounds = false))
        assertEquals(Defaults.ORIGINAL, store.profile()!!.defaults)
        assertEquals(ORIGINAL_DRINKS, store.profile()!!.drinks)
    }

    @Test fun anOldBackupBringsThemBack() {
        store.saveProfile(Profile(30, false, 60.0))
        assertEquals(Defaults.GENERAL, store.profile()!!.defaults)
        store.importBackup("""{"app":"elio","format":1,"exportedAtMs":0,"profile":${kotlinx.serialization.json.JsonPrimitive(oldRow)}}""")
        assertEquals(Defaults.ORIGINAL, store.profile()!!.defaults)
    }

    @Test fun theOldJsonFileKeepsThem() {
        val file = File(tmp.root, "elio.json").apply { writeText("""{"profile":$oldRow}""") }
        LegacyImporter(file, store).run()
        assertEquals(Defaults.ORIGINAL, store.profile()!!.defaults)
        assertEquals(ORIGINAL_DRINKS, store.profile()!!.drinks)
    }

    @Test fun aNewUserStartsFromTheGeneralOnes() {
        store.saveProfile(Profile(30, false, 60.0))
        val p = store.profile()!!
        val m = emptyDay(p, LocalTime.of(9, 55))
        assertEquals(LocalTime.of(7, 30), m.wakeTarget)
        assertEquals(date.atTime(23, 15).toInstant(ZoneOffset.UTC), m.lightsOut)
        assertEquals(400, m.budgetPts)
        assertEquals(listOf(RoomOption(Activity.WALK, 30), RoomOption(Activity.RUN, 30)), m.plan.roomFor)
        assertEquals(DEFAULT_DRINKS, p.drinks)
        assertEquals(TodayMode.FIRST_WEEK, TodayBuilder.today(m, false).mode)
        assertEquals(Activity.WALK, TodayBuilder.today(m, false).quickStart.first())
    }
}
