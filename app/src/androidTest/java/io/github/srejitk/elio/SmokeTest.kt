package io.github.srejitk.elio

import android.Manifest
import android.os.Build
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.srejitk.elio.app.ElioApp
import io.github.srejitk.elio.data.HealthConnectSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import kotlin.math.roundToInt

/**
 * The parts the JVM tests fake: the real app process, its database on disk, and the phone's own Health Connect. Needs a
 * fresh install on Android 14 or later, where Health Connect is part of the system.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app: ElioApp get() = ApplicationProvider.getApplicationContext()

    @Before fun allowEverything() {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val health = HealthConnectSource.permissionsFor(HealthConnectSource.mindfulnessSupported(app), HealthConnectSource.backgroundSupported(app))
        val phone = listOfNotNull(Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 })
        (health + phone).forEach { ui.grantRuntimePermission(app.packageName, it) }
    }

    private fun wait(m: SemanticsMatcher) = rule.waitUntilAtLeastOneExists(m, 20_000)

    private fun tap(m: SemanticsMatcher) {
        wait(m)
        rule.onNode(m).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun button(text: String) = hasText(text) and hasClickAction()

    @Test fun firstRunThenACoffeeReachesHealthConnectAndSurvivesARestart() {
        val started = Instant.now()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap(button("Get started"))
            tap(button("Continue"))
            wait(hasSetTextAction())
            val fields = rule.onAllNodes(hasSetTextAction())
            fields[0].performTextReplacement("34")
            fields[1].performTextReplacement("72")
            tap(button("Male"))
            tap(button("Continue"))
            tap(button("Looks right"))
            tap(button("Open Now"))

            wait(hasTestTag("navTab_Now") and isSelected())
            wait(button("Log"))
            rule.onNode(button("Log")).performScrollTo().performClick()
            val log = hasText("Log ", substring = true) and hasClickAction() and hasAnyAncestor(isDialog())
            wait(log)
            rule.onAllNodes(log)[0].performClick()
            rule.waitUntil(20_000) { app.container.store.doses(started.minusSeconds(60)).isNotEmpty() }

            val dose = app.container.store.doses(started.minusSeconds(60)).single()
            rule.waitUntil(20_000) { caffeineInHealthConnect(started) == listOf(dose.mg.roundToInt()) }
        }
        // opened again: past first run, with every tab there
        ActivityScenario.launch(MainActivity::class.java).use {
            for (tab in listOf("Trends", "You", "Now")) {
                tap(hasTestTag("navTab_$tab"))
                wait(hasTestTag("navTab_$tab") and isSelected())
            }
        }
        assertEquals(1, app.container.store.doses(started.minusSeconds(60)).size)
        assertEquals(34, app.container.store.profile()?.age)
    }

    /** Read straight from Health Connect, not through Elio: an app may read what it wrote, if it asks for only that. */
    private fun caffeineInHealthConnect(since: Instant): List<Int> = runBlocking {
        HealthConnectClient.getOrCreate(app)
            .readRecords(
                ReadRecordsRequest(
                    NutritionRecord::class,
                    TimeRangeFilter.after(since.minusSeconds(60)),
                    dataOriginFilter = setOf(DataOrigin(app.packageName)),
                ),
            )
            .records.mapNotNull { it.caffeine?.inMilligrams?.roundToInt() }
    }
}
