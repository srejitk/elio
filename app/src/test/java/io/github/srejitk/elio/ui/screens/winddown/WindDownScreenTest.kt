package io.github.srejitk.elio.ui.screens.winddown

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WindDownScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun rowStates() {
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.state, onStart = {}, onBack = {}) } }
        rule.onAllNodesWithText("Start winding down").onFirst().assertExists()
        rule.onNodeWithText("In bed, lights out").assertExists()
        assertEquals("done", rowState("done"))
        assertEquals("now", rowState("now"))
        assertEquals("next", rowState("weird"))
    }

    @Test fun startFires() {
        var n = 0
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.state, onStart = { n++ }, onBack = {}) } }
        rule.onNodeWithText("Breathe for 10 min").performClick()
        assertEquals(1, n)
    }

    @Test fun planLineShowsAndEditOpensSettings() {
        var n = 0
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.state, onStart = {}, onBack = {}, onPlan = { n++ }) } }
        rule.onNodeWithTag("planLine").assertTextEquals("At 22:45, 45 min before bed, I will put my phone down.")
        rule.onNodeWithTag("planEdit").performScrollTo().performClick()
        assertEquals(1, n)
    }

    @Test fun noPlanYetInvitesOne() {
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.state.copy(planLine = ""), onStart = {}, onBack = {}) } }
        rule.onNodeWithText("Pick a first move", substring = true).assertExists()
        rule.onNodeWithText("Set it").assertExists()
    }

    @Test fun activeStillOffersBreathing() {
        // round 6: the pill is always there, the board shows it in every phase
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.active, onStart = {}, onBack = {}) } }
        rule.onNodeWithText("Breathe for 10 min").assertExists()
    }

    @Test fun noGoalCardOffersAGoal() {
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.noGoal, onStart = {}, onBack = {}) } }
        rule.onNodeWithText("Set a sleep goal so Elio plans toward it, not your recent nights").assertExists()
        rule.onNodeWithTag("setGoal").performScrollTo().performClick()
        rule.onNodeWithText("Sleep goal").assertExists()
    }

    @Test fun goalOnHasNoCardAndShowsNeedLine() {
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.short, onStart = {}, onBack = {}) } }
        rule.onNodeWithTag("noGoalCard").assertDoesNotExist()
        rule.onNodeWithTag("needLine").assertTextEquals("Your goal gives 7h 00m. Elio thinks you need 7h 25m.")
    }

    @Test fun calloutSaysNowOnlyForTheDueRow() {
        assertEquals("Now", calloutSub(io.github.srejitk.elio.ui.state.WindDownRow("22:45", "x", "now")))
        assertEquals("22:45", calloutSub(io.github.srejitk.elio.ui.state.WindDownRow("22:45", "x", "next")))
    }

    @Test fun markerIconComesFromTheActionKind() {
        assertEquals(MarkerIcon.BELL, markerIcon(io.github.srejitk.elio.engine.ActionKind.WIND_DOWN))
        assertEquals(MarkerIcon.CUP, markerIcon(io.github.srejitk.elio.engine.ActionKind.LAST_CALL))
        assertEquals(MarkerIcon.BREATHE, markerIcon(io.github.srejitk.elio.engine.ActionKind.BREATHE))
        assertEquals(MarkerIcon.MOON, markerIcon(io.github.srejitk.elio.engine.ActionKind.BED))
        assertEquals(MarkerIcon.DOT, markerIcon(io.github.srejitk.elio.engine.ActionKind.DIP))
        assertEquals(MarkerIcon.DOT, markerIcon(io.github.srejitk.elio.engine.ActionKind.OTHER))
    }

    @Test fun heroPhases() {
        val b = windHero(WindDownSamples.state)
        assertEquals(WindPhase.BEFORE, b.phase); assertEquals("Wind-down starts in", b.label); assertEquals("25", b.num)
        val d = windHero(WindDownSamples.bedIn40)
        assertEquals(WindPhase.DURING, d.phase); assertEquals("Bed in", d.label); assertEquals("40", d.num)
        val p = windHero(WindDownSamples.pastBed)
        assertEquals(WindPhase.PAST, p.phase); assertEquals("Past your bedtime", p.label); assertEquals("+11", p.num)
        assertEquals(WindPhase.UNKNOWN, windHero(WindDownSamples.state.copy(clockMin = null, nowLabel = "")).phase)
    }

    @Test fun aBedAfterMidnightIsAheadAllEvening() {
        fun hero(clock: Int, bed: String = "00:30") = windHero(WindDownSamples.state.copy(bedtime = bed, clockMin = clock,
            rows = listOf(io.github.srejitk.elio.ui.state.WindDownRow("23:45", "Wind down", "next", 0, io.github.srejitk.elio.engine.ActionKind.WIND_DOWN))))
        val evening = hero(21 * 60)
        assertEquals(WindPhase.BEFORE, evening.phase); assertEquals("23:45", evening.num)
        assertEquals("15", hero(23 * 60 + 30).num)
        val during = hero(23 * 60 + 50)
        assertEquals(WindPhase.DURING, during.phase); assertEquals("40", during.num)
        assertEquals("10", hero(20).num)
        assertEquals("+30", hero(60).num)
        // an evening bed reads as before on both sides of midnight
        assertEquals("+60", hero(30, "23:30").num)
    }

    @Test fun theConnectorFillsAcrossMidnight() {
        val r = listOf(io.github.srejitk.elio.ui.state.WindDownRow("23:45", "a", "now"), io.github.srejitk.elio.ui.state.WindDownRow("00:30", "b", "next"))
        assertEquals(1f / 3f, linkFill(r, 0, 0, 30), 0.001f)
    }

    @Test fun connectorFillFollowsTheClock() {
        val r = WindDownSamples.bedIn40.rows
        assertEquals(1f / 6f, linkFill(r, 0, 22 * 60 + 50, 23 * 60 + 30), 0.001f)
        assertEquals(0f, linkFill(r, 1, 22 * 60 + 50, 23 * 60 + 30), 0f)
        assertEquals(1f, linkFill(WindDownSamples.pastBed.rows, 0, 23 * 60 + 41, 23 * 60 + 30), 0f)
        val mid = linkFill(listOf(io.github.srejitk.elio.ui.state.WindDownRow("22:45", "a", "now"), io.github.srejitk.elio.ui.state.WindDownRow("23:15", "b", "next")), 0, 23 * 60, 23 * 60 + 30)
        assertEquals(0.5f, mid, 0.001f)
    }

    @Test fun heroShowsPastBedAmber() {
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.pastBed, onStart = {}, onBack = {}) } }
        rule.onNodeWithTag("heroLabel").assertTextEquals("Past your bedtime")
        rule.onNodeWithTag("heroNum").assertTextEquals("+11")
    }

    @Test fun readyChecksShow() {
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.highCaffeine, onStart = {}, onBack = {}) } }
        rule.onNodeWithText("Ready for sleep").performScrollTo().assertExists()
        rule.onNodeWithText("High").assertExists()
        rule.onNodeWithText("Caffeine at bedtime").assertExists()
    }

    @Test fun inBedShowsGoodnightAndUndoGoesBack() {
        rule.setContent { ElioTheme(dark = false) { WindDownScreen(WindDownSamples.state, onStart = {}, onBack = {}) } }
        rule.onNodeWithTag("goodnight").assertDoesNotExist()
        rule.onNodeWithTag("inBed").performClick()
        rule.onNodeWithTag("goodnight").assertExists()
        rule.onNodeWithText("Not yet, undo").performClick()
        rule.onNodeWithTag("goodnight").assertDoesNotExist()
    }
}
