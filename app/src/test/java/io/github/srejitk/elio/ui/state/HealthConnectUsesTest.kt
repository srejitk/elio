package io.github.srejitk.elio.ui.state

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.RationaleScreen
import io.github.srejitk.elio.data.HealthConnectSource
import io.github.srejitk.elio.ui.screens.firstrun.FirstRunSamples
import io.github.srejitk.elio.ui.screens.firstrun.FirstRunScreen
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The two screens that explain Health Connect must name everything Elio asks it for. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HealthConnectUsesTest {
    @get:Rule val rule = createComposeRule()

    private val health = "android.permission.health."
    private val listed = HEALTH_CONNECT_USES.flatMap { it.permissions }.map { health + it }

    @Test fun theListIsExactlyWhatElioAsksFor() {
        assertEquals(HealthConnectSource.PERMISSIONS.sorted(), listed.sorted())
    }

    @Test fun theListIsExactlyWhatTheManifestDeclares() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val declared = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().filter { it.startsWith(health) }
        assertEquals(declared.sorted(), listed.sorted())
    }

    @Test fun eachLineIsOnTheRightSide() {
        HEALTH_CONNECT_USES.forEach { use ->
            use.permissions.forEach { assertEquals(it, use.saves, it.startsWith("WRITE_")) }
        }
    }

    @Test fun theFirstRunNamesEverything() {
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.hc, {}, {}, { _, _, _ -> }) } }
        assertShowsEveryUse()
    }

    @Test fun thePageHealthConnectOpensNamesEverything() {
        rule.setContent { ElioTheme(false) { RationaleScreen() } }
        assertShowsEveryUse()
        rule.onNodeWithText("What Elio saves to Health Connect").performScrollTo().assertExists()
    }

    /** By count, because heart rate is both read and saved; the reason under each line is its own. */
    private fun assertShowsEveryUse() {
        HEALTH_CONNECT_USES.groupBy { it.what }.forEach { (what, uses) ->
            assertEquals(what, uses.size, rule.onAllNodes(hasText(what)).fetchSemanticsNodes().size)
        }
        HEALTH_CONNECT_USES.forEach { rule.onNodeWithText(it.why).performScrollTo().assertExists() }
        rule.onNodeWithText("Other apps you allow in Health Connect can see what Elio saves there.").assertExists()
    }
}
