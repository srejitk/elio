package io.github.srejitk.elio.notify

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NudgePlannerReviewTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 10, 23)
    private fun at(h: Int, m: Int = 0): Instant = date.atTime(h, m).atZone(zone).toInstant()
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    private fun model(windDown: Boolean = true, review: Boolean = true): DayModel {
        val snap = DaySnapshot(date, zone, at(10), Profile(30, true, 75.0, windDownReminder = windDown, eveningReview = review),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, null, null)
        val night = SleepDay(date, SleepRecord(at(0).minusSeconds(40 * 60), at(6, 40), 440), emptyList(), 440, 3.0)
        return DayModel(snap, emptyList(), night, 7.75, 0.4, RecoveryRead(emptySet(), Level.NORMAL, 1.0, null),
            HrParams(54.0, 190.0, true), 900, false, emptyList(), 300, at(7), at(22, 45), emptyList(),
            listOf(Window(WindowKind.SHARP, t(9), t(12))), at(13), 33.0,
            DayPlan(Directive.PUSH, 600, emptyList(), emptyList()), 20, t(7))
    }

    private fun wind(m: DayModel) = NudgePlanner.plan(m, at(10)).firstOrNull { it.kind == NudgeKind.WIND_DOWN }
    private fun review(m: DayModel) = NudgePlanner.plan(m, at(10)).firstOrNull { it.kind == NudgeKind.REVIEW }

    @Test fun review_cue_is_ninety_minutes_before_bed() {
        val n = review(model())!!
        assertEquals(at(21, 15), n.at)
        assertEquals("Review today", n.title)
        assertEquals("Label today's moments before you wind down.", n.text)
        assertEquals("review", n.route)
    }

    @Test fun review_cue_at_22_for_goal_bed_23_30() {
        val m = model().let { it.copy(lightsOut = at(23, 30)) }
        assertEquals(at(22, 0), review(m)!!.at)
        assertEquals(at(22, 45), wind(m)!!.at)
    }

    @Test fun wind_down_keeps_its_own_text_whatever_review_is() {
        for (r in listOf(true, false)) {
            val n = wind(model(review = r))!!
            assertEquals("Start winding down", n.title)
            assertEquals("Bed by 22:45", n.text)
            assertEquals("winddown", n.route)
            assertEquals(at(22, 0), n.at)
        }
    }

    @Test fun no_review_cue_when_review_off() {
        assertNull(review(model(review = false)))
        assertNotNull(wind(model(review = false)))
    }

    @Test fun no_cues_when_wind_down_reminder_off() {
        assertNull(wind(model(windDown = false)))
        assertNull(review(model(windDown = false, review = true)))
    }

    private fun postedIntent(route: String?): Intent {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val ri = ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = app.packageName; name = "x.Main" } }
        shadowOf(app.packageManager).addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.packageName), ri)
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(NudgeScheduler.post(app, NudgeKind.WIND_DOWN, "Review today", "Bed by 22:45", route))
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(shadowOf(nm).allNotifications.single().contentIntent).savedIntent
    }

    @Test fun content_intent_carries_route() {
        assertEquals("review", postedIntent("review").getStringExtra(NudgeScheduler.EXTRA_ROUTE))
    }

    @Test fun route_intent_is_single_top_clear_top() {
        val f = postedIntent("review").flags
        assertTrue(f and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertTrue(f and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
    }

    @Test fun plain_intent_has_no_single_top_clear_top() {
        val f = postedIntent(null).flags
        assertEquals(0, f and Intent.FLAG_ACTIVITY_SINGLE_TOP)
        assertEquals(0, f and Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
