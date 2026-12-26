package io.github.srejitk.elio.ui.screens.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.ui.components.Feedback
import io.github.srejitk.elio.ui.components.LocalFeedback
import io.github.srejitk.elio.ui.state.HcPermissionUi
import io.github.srejitk.elio.ui.state.HealthConnectState
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val profile = Profile(34, true, 72.0)
    private val state = SettingsState(profile, "7h 45", "Usual", "22:00", ThemePref.SYSTEM, "Connected", "0.1")

    private class Recorder : Feedback {
        val shown = mutableListOf<String>()
        var confirms = 0
        var rejects = 0
        override fun show(message: String, actionLabel: String?, onAction: (() -> Unit)?) { shown += message }
        override fun confirm() { confirms++ }
        override fun reject() { rejects++ }
    }

    /** Mirrors the nav host: a successful save becomes the new saved profile. */
    @Composable
    private fun Host(
        kind: String, initial: SettingsState, fb: Feedback = Recorder(),
        onSave: (Profile) -> Boolean = { true }, onBack: () -> Unit = {},
    ) {
        var st by remember { mutableStateOf(initial) }
        CompositionLocalProvider(LocalFeedback provides fb) {
            ElioTheme(false) {
                SettingsDetailScreen(kind, st, { p -> onSave(p).also { ok -> if (ok) st = st.copy(profile = p) } }, onBack)
            }
        }
    }

    private fun pressBack() {
        rule.waitForIdle()
        rule.runOnUiThread {
            rule.activity.onBackPressedDispatcher.onBackPressed()
        }
        rule.waitForIdle()
    }

    private fun field(tag: String) = rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))

    private val inDialog get() = hasAnyAncestor(isDialog())

    @Test fun mainRowsOpenKinds() {
        val opened = mutableListOf<String>()
        var zepp = 0
        rule.setContent { ElioTheme(false) { SettingsScreen(state, {}, { opened += it }, { zepp++ }) } }
        rule.onNodeWithText("Show Day view").assertDoesNotExist()
        // row_hc is already on screen at the top; performScrollTo on it never settles under Robolectric (spins the scroll
        // loop until the heap is gone), so click it directly.
        rule.onNodeWithTag("row_hc").performClick()
        listOf("wake", "sleepNeed", "caffeine", "reminder", "appearance").forEach {
            rule.onNodeWithTag("row_$it").performScrollTo().performClick()
        }
        rule.onNodeWithTag("row_zepp").performScrollTo().performClick()
        assertEquals(listOf("hc", "wake", "sleepNeed", "caffeine", "reminder", "appearance"), opened)
        assertEquals(1, zepp)
    }

    @Test fun yourDataRowsExportAndImport() {
        var ex = 0; var im = 0
        rule.setContent { ElioTheme(false) { SettingsScreen(state, {}, {}, {}, onExport = { ex++ }, onImport = { im++ }) } }
        rule.onNodeWithTag("row_export").performScrollTo().performClick()
        rule.onNodeWithTag("row_import").performScrollTo().performClick()
        assertEquals(1, ex); assertEquals(1, im)
    }

    @Test fun noBackupCallbacksHideTheCard() {
        rule.setContent { ElioTheme(false) { SettingsScreen(state, {}, {}, {}) } }
        rule.onNodeWithText("Your data").assertDoesNotExist()
    }

    @Test fun aboutSaysItIsNotMedicalAdvice() {
        rule.setContent { ElioTheme(false) { SettingsScreen(state, {}, {}, {}) } }
        rule.onNodeWithTag("notMedical").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(io.github.srejitk.elio.ui.state.NOT_MEDICAL_ADVICE).assertExists()
    }

    @Test fun halfLifeStepsByAnHourBetween2And12() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("caffeine", state, onSave = { saved += it; true }) }
        rule.onNodeWithTag("halfLifeValue").assertTextEquals("5 h")
        rule.onNodeWithContentDescription("Longer").performClick()
        rule.waitForIdle()
        assertTrue("stepping must not save", saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(6.0, saved.single().caffeineHalfLifeH, 1e-6)
    }

    @Test fun sensitivityPicksTheBedtimeThresholdAndMovesTheNote() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("caffeine", state.copy(bedLine = "02:25"), onSave = { saved += it; true }) }
        rule.onNodeWithContentDescription("about 6.5 h before bed", substring = true).assertExists()
        rule.onNodeWithText("Sensitive").performScrollTo().performClick()
        rule.onNodeWithContentDescription("about 8.6 h before bed", substring = true).assertExists()
        rule.onNodeWithText("Relaxed").performScrollTo().performClick()
        rule.onNodeWithContentDescription("about 4.9 h before bed", substring = true).assertExists()
        assertTrue("choosing must not save", saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(50, saved.single().caffeineThresholdMg)
    }

    @Test fun sensitivityNoteLinksSensitiveToThe8To9HourAdviceAndKeeps40AsUsual() {
        rule.setContent { Host("caffeine", state, onSave = { true }) }
        rule.onNodeWithTag("sensitiveHint").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Sensitive matches the advice to stop 8–9 hours before bed.").assertExists()
        // the hint does not move the default: 40 mg stays the one selected and the choices are unchanged
        assertEquals(40, io.github.srejitk.elio.engine.CaffeineEngine.DEFAULT_THRESHOLD_MG.toInt())
        assertEquals(listOf(30, 40, 50), io.github.srejitk.elio.engine.CaffeineEngine.THRESHOLD_CHOICES)
        rule.onNodeWithText("Usual").assertExists()
    }

    @Test fun reminderToggleOff() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("reminder", state, onSave = { saved += it; true }) }
        rule.onNodeWithTag("reminderToggle").assertIsOn().performClick()
        rule.onNodeWithTag("reminderToggle").assertIsOff()
        assertTrue(saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(false, saved.single().windDownReminder)
    }

    @Test fun reminderPlanSavesLeadAndFirstMoveAndReadsAsAPlan() {
        val saved = mutableListOf<Profile>()
        val st = state.copy(bedLine = "22:45")
        rule.setContent { Host("reminder", st, onSave = { saved += it; true }) }
        rule.onNodeWithText("At 22:00, I’ll remind you to wind down.").assertExists()
        rule.onNodeWithText("60 min").performScrollTo().performClick()
        rule.onNodeWithTag("cue_LIGHTS").performScrollTo().performClick()
        rule.onNodeWithText("At 21:45, I’ll remind you to dim the lights.").assertExists()
        assertTrue("choosing must not save", saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(60, saved.single().windDownLeadMin); assertEquals("LIGHTS", saved.single().windDownAction)
        assertEquals("22:00", minusMinutes("22:45", 45)); assertEquals(null, minusMinutes("", 45))
    }

    @Test fun reminderOffShowsOffState() {
        val off = state.copy(profile = profile.copy(windDownReminder = false), reminderLine = "Off")
        rule.setContent { Host("reminder", off) }
        rule.onNodeWithTag("reminderToggle").assertIsOff()
        rule.onNodeWithText("No reminder. Turn it on to get a nudge before bed.").assertIsDisplayed()
    }

    @Test fun appearanceSaves() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("appearance", state, onSave = { saved += it; true }) }
        rule.onNodeWithTag("theme_DARK").performScrollTo().performClick()
        assertTrue(saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(ThemePref.DARK, saved.single().theme)
    }

    @Test fun appearanceDiscardRevertsPreview() {
        rule.setContent { Host("appearance", state) }
        rule.onNodeWithTag("theme_DARK").performScrollTo().performClick()
        rule.onNodeWithTag("draftBar").assertIsDisplayed()
        rule.onNodeWithTag("draftDiscard").performClick()
        rule.onNodeWithTag("draftBar").assertDoesNotExist()
    }

    @Test fun sleepNeedReadOnly() {
        rule.setContent { ElioTheme(false) { SettingsDetailScreen("sleepNeed", state, { throw AssertionError() }, {}) } }
        rule.onNodeWithText("Learned from your nights.").assertIsDisplayed()
        rule.onNodeWithTag("draftBar").assertDoesNotExist()
    }

    @Test fun permissionNeededState() {
        var allow = 0; var open = 0
        val s = HealthConnectState(true, false, listOf(HcPermissionUi("Sleep", false)), "06:58")
        rule.setContent { ElioTheme(false) { HealthConnectScreen(s, { allow++ }, { open++ }, {}) } }
        rule.onNodeWithText("Elio can\u2019t read your data yet.").assertIsDisplayed()
        rule.onNodeWithTag("allow").performClick()
        rule.onNodeWithTag("openHc").assertDoesNotExist()
        assertEquals(1, allow); assertEquals(0, open)
    }

    @Test fun connectedHidesAllow() {
        val s = HealthConnectState(true, true, listOf(HcPermissionUi("Sleep", true)), "06:58")
        rule.setContent { ElioTheme(false) { HealthConnectScreen(s, {}, {}, {}) } }
        rule.onNodeWithTag("allow").assertDoesNotExist()
        rule.onNodeWithText("Read").assertIsDisplayed()
    }

    @Test fun ungrantedOptionalPermissionReadsOptionalNotNeeded() {
        val s = HealthConnectState(true, true, listOf(HcPermissionUi("Sleep", true), HcPermissionUi("Mindfulness", false, true)), "06:58")
        rule.setContent { ElioTheme(false) { HealthConnectScreen(s, {}, {}, {}) } }
        rule.onNodeWithText("Optional").assertIsDisplayed()
        rule.onNodeWithText("Needed").assertDoesNotExist()
        rule.onNodeWithTag("allow").assertDoesNotExist()
    }

    @Test fun aRefusedPermissionSaysWhatIsLeftOutAndOffersTheRest() {
        var allow = 0
        val s = HealthConnectState(true, true, listOf(HcPermissionUi("Sleep", true), HcPermissionUi("Weight", false, true)), "06:58")
        rule.setContent { ElioTheme(false) { HealthConnectScreen(s, { allow++ }, {}, {}) } }
        rule.onNodeWithText("Elio is syncing what you allowed.").assertIsDisplayed()
        rule.onNodeWithText("Off, so Elio uses the weight you typed in").assertExists()
        rule.onNodeWithTag("allowRest").performScrollTo().performClick()
        assertEquals(1, allow)
    }

    @Test fun missingHealthConnectOffersThePlayPage() {
        var get = 0
        val s = HealthConnectState(false, false, listOf(HcPermissionUi("Sleep", false)), "06:58", hc = io.github.srejitk.elio.data.HcAvailability.NOT_INSTALLED)
        rule.setContent { ElioTheme(false) { HealthConnectScreen(s, { get++ }, {}, {}) } }
        rule.onNodeWithText("Health Connect isn\u2019t installed.").assertIsDisplayed()
        rule.onNodeWithTag("allow").assertDoesNotExist()
        rule.onNodeWithTag("getHc").performClick()
        assertEquals(1, get)
    }

    @Test fun unsupportedPhoneHasNothingToTap() {
        val s = HealthConnectState(false, false, emptyList(), "06:58", hc = io.github.srejitk.elio.data.HcAvailability.UNSUPPORTED)
        rule.setContent { ElioTheme(false) { HealthConnectScreen(s, {}, {}, {}) } }
        rule.onNodeWithText("Health Connect doesn\u2019t run on this phone.").assertIsDisplayed()
        rule.onNodeWithTag("getHc").assertDoesNotExist()
    }

    private fun wakeState(target: LocalTime?) = state.copy(
        profile = profile.copy(targetWake = target), learnedWake = LocalTime.of(6, 40), bedLine = "22:30",
    )

    @Test fun wakeRowShowsUsual() {
        rule.setContent { ElioTheme(false) { SettingsScreen(wakeState(null), {}, {}, {}) } }
        rule.onNodeWithTag("row_wake").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Usual · 06:40").assertIsDisplayed()
    }

    @Test fun wakePlusSaves() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("wake", wakeState(LocalTime.of(7, 0)), onSave = { saved += it; true }) }
        rule.onNodeWithContentDescription("Increase").performClick()
        assertTrue(saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(LocalTime.of(7, 15), saved.single().targetWake)
    }

    @Test fun wakeMinusWraps() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("wake", wakeState(LocalTime.MIDNIGHT), onSave = { saved += it; true }) }
        rule.onNodeWithContentDescription("Decrease").performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(LocalTime.of(23, 45), saved.single().targetWake)
    }

    @Test fun useUsualClears() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("wake", wakeState(LocalTime.of(7, 0)), onSave = { saved += it; true }) }
        rule.onNodeWithText("Use my usual", substring = true).performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertNull(saved.single().targetWake)
    }

    @Test fun wakeNoteBedtime() {
        rule.setContent { Host("wake", wakeState(null)) }
        rule.onNodeWithContentDescription("Bed by about 22:30", substring = true).assertExists()
        rule.onNodeWithText("Elio eases bedtime earlier a little each night.").assertExists()
        rule.onAllNodesWithText("06:40")[0].assertIsDisplayed()
        rule.onNodeWithTag("draftBar").assertDoesNotExist()
    }

    @Test fun wakeShowsResultingBedtimeWhileDraft() {
        rule.setContent { Host("wake", wakeState(LocalTime.of(7, 0))) }
        rule.onNodeWithContentDescription("Increase").performClick()
        rule.onNodeWithContentDescription("Bed by about 22:45", substring = true).assertExists()
        rule.onNodeWithText("Eased in over 2 weeks, about 15 min a night.").assertExists()
        rule.onNodeWithTag("draftDiscard").performClick()
        rule.onNodeWithContentDescription("Bed by about 22:30", substring = true).assertExists()
    }

    @Test fun shiftedBedWrapsAndHandlesUnknown() {
        assertEquals("22:45", shiftedBed("22:30", LocalTime.of(7, 0), LocalTime.of(7, 15)))
        assertEquals("23:45", shiftedBed("00:00", LocalTime.of(0, 0), LocalTime.of(23, 45)))
        assertNull(shiftedBed("", LocalTime.of(7, 0), LocalTime.of(7, 15)))
    }

    @Test fun learnedShownWhileTargetSet() {
        rule.setContent { Host("wake", wakeState(LocalTime.of(7, 0))) }
        rule.onNodeWithText("Use my usual").assertIsDisplayed()
        rule.onNodeWithText("06:40").assertIsDisplayed()
        rule.onNodeWithText("07:00").assertIsDisplayed()
    }

    @Test fun heightSaves() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("height", state, onSave = { saved += it; true }) }
        field("heightField").performTextReplacement("180")
        assertTrue(saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(180.0, saved.single().heightCm!!, 0.0)
    }

    @Test fun waistOptional() {
        val saved = mutableListOf<Profile>()
        val s = state.copy(profile = profile.copy(heightCm = 180.0, waistCm = 90.0))
        rule.setContent { Host("height", s, onSave = { saved += it; true }) }
        field("waistField").performTextReplacement("")
        rule.onNodeWithTag("draftSave").performClick()
        assertNull(saved.single().waistCm)
        assertEquals(180.0, saved.single().heightCm!!, 0.0)
    }

    @Test fun invalidHeightDisablesSaveAndShowsHint() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("height", state, onSave = { saved += it; true }) }
        listOf("30", "300").forEach {
            field("heightField").performTextReplacement(it)
            rule.onNodeWithText("Enter 100 to 250 cm.").assertExists()
            rule.onNodeWithTag("draftSave").assertIsNotEnabled()
            rule.onNodeWithTag("draftSave").performClick()
        }
        assertTrue(saved.isEmpty())
        field("heightField").performTextReplacement("175")
        rule.onNodeWithText("Enter 100 to 250 cm.").assertDoesNotExist()
        rule.onNodeWithTag("draftSave").assertIsEnabled()
    }

    @Test fun invalidWaistDisablesSave() {
        rule.setContent { Host("height", state) }
        field("waistField").performTextReplacement("5")
        rule.onNodeWithText("Enter 40 to 200 cm.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("draftSave").assertIsNotEnabled()
    }

    @Test fun nudgesToggle() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("nudges", state, onSave = { saved += it; true }) }
        rule.onNodeWithTag("nudge_PEAK").assertIsOn().performClick()
        assertTrue(saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertTrue("PEAK" in saved.single().nudgesOff)
    }

    @Test fun nudgesToggleBackOn() {
        val saved = mutableListOf<Profile>()
        val off = state.copy(profile = profile.copy(nudgesOff = setOf("PEAK", "WEEKLY")))
        rule.setContent { Host("nudges", off, onSave = { saved += it; true }) }
        rule.onNodeWithTag("nudge_PEAK").assertIsOff().performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(setOf("WEEKLY"), saved.single().nudgesOff)
    }

    @Test fun mainRowsBodyAndNudges() {
        val opened = mutableListOf<String>()
        rule.setContent { ElioTheme(false) { SettingsScreen(state, {}, { opened += it }, {}) } }
        rule.onNodeWithText("Height, weight & waist").assertExists()
        rule.onNodeWithText("Nudges").assertExists()
        rule.onNodeWithTag("row_height").performScrollTo().performClick()
        rule.onNodeWithTag("row_nudges").performScrollTo().performClick()
        assertEquals(listOf("height", "nudges"), opened)
    }

    // ---- drafts ----

    @Test fun cleanPageShowsNoSaveBar() {
        rule.setContent { Host("nudges", state) }
        rule.onNodeWithTag("draftBar").assertDoesNotExist()
        rule.onNodeWithText("Not saved yet").assertDoesNotExist()
    }

    @Test fun editShowsBarAndRevertingHidesIt() {
        rule.setContent { Host("nudges", state) }
        rule.onNodeWithTag("nudge_PEAK").performClick()
        rule.onNodeWithText("Not saved yet").assertIsDisplayed()
        rule.onNodeWithText("Save").assertIsDisplayed()
        rule.onNodeWithTag("draftDiscard").assertIsDisplayed()
        rule.onNodeWithTag("nudge_PEAK").performScrollTo().performClick() // back to the saved value: no longer dirty
        rule.onNodeWithTag("draftBar").assertDoesNotExist()
    }

    @Test fun discardRestoresSavedAndSavesNothing() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("reminder", state, onSave = { saved += it; true }) }
        rule.onNodeWithTag("reminderToggle").performClick().assertIsOff()
        rule.onNodeWithTag("draftDiscard").performClick()
        rule.onNodeWithTag("reminderToggle").assertIsOn()
        rule.onNodeWithTag("draftBar").assertDoesNotExist()
        assertTrue(saved.isEmpty())
    }

    @Test fun discardRestoresHeightText() {
        val s = state.copy(profile = profile.copy(heightCm = 180.0))
        rule.setContent { Host("height", s) }
        field("heightField").performTextReplacement("170")
        rule.onNodeWithTag("draftDiscard").performClick()
        field("heightField").assertTextEquals("180")
    }

    @Test fun backWithDirtyAsksAndKeepEditingStays() {
        var backs = 0
        rule.setContent { Host("nudges", state, onBack = { backs++ }) }
        rule.onNodeWithTag("nudge_PEAK").performClick()
        pressBack()
        rule.onNodeWithText("Discard changes?").assertIsDisplayed()
        assertEquals(0, backs)
        rule.onNode(hasText("Keep editing") and inDialog).performClick()
        rule.onNodeWithText("Discard changes?").assertDoesNotExist()
        rule.onNodeWithTag("draftBar").assertIsDisplayed()
        assertEquals(0, backs)
    }

    @Test fun backDialogDiscardLeaves() {
        var backs = 0
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("nudges", state, onSave = { saved += it; true }, onBack = { backs++ }) }
        rule.onNodeWithTag("nudge_PEAK").performClick()
        pressBack()
        rule.onNode(hasText("Discard") and inDialog).performClick()
        assertEquals(1, backs)
        assertTrue(saved.isEmpty())
    }

    @Test fun headerBackWithDirtyAsks() {
        var backs = 0
        rule.setContent { Host("nudges", state, onBack = { backs++ }) }
        rule.onNodeWithTag("nudge_PEAK").performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Discard changes?").assertIsDisplayed()
        assertEquals(0, backs)
    }

    @Test fun backWhenCleanLeavesAtOnce() {
        var backs = 0
        rule.setContent { Host("nudges", state, onBack = { backs++ }) }
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertEquals(1, backs)
    }

    @Test fun saveConfirmsWithSnackbarAndHaptic() {
        val fb = Recorder()
        rule.setContent { Host("nudges", state, fb) }
        rule.onNodeWithTag("nudge_PEAK").performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(listOf("Saved"), fb.shown)
        assertEquals(1, fb.confirms)
        assertEquals(0, fb.rejects)
        rule.onNodeWithTag("draftBar").assertDoesNotExist() // the draft is now the saved profile
    }

    @Test fun saveFailureShowsErrorAndKeepsDraft() {
        val fb = Recorder()
        rule.setContent { Host("nudges", state, fb, onSave = { false }) }
        rule.onNodeWithTag("nudge_PEAK").performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(listOf("Couldn't save. Try again."), fb.shown)
        assertEquals(1, fb.rejects)
        assertEquals(0, fb.confirms)
        rule.onNodeWithTag("nudge_PEAK").assertIsOff()
        rule.onNodeWithTag("draftSave").assertIsEnabled() // can retry
    }

    @Test fun saveThrowingIsAFailureToo() {
        val fb = Recorder()
        rule.setContent { Host("nudges", state, fb, onSave = { throw IllegalStateException("disk full") }) }
        rule.onNodeWithTag("nudge_PEAK").performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(listOf("Couldn't save. Try again."), fb.shown)
    }

    @Test fun doubleTapSaveSavesOnce() {
        val fb = Recorder()
        var calls = 0
        // The saved profile never changes here, as when the store is still writing.
        rule.setContent {
            CompositionLocalProvider(LocalFeedback provides fb) {
                ElioTheme(false) { SettingsDetailScreen("nudges", state, { calls++; true }, {}) }
            }
        }
        rule.onNodeWithTag("nudge_PEAK").performClick()
        rule.onNodeWithTag("draftSave").performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(1, calls)
        assertEquals(listOf("Saved"), fb.shown)
    }

    @Test fun waterRowShowsGoalAndOpens() {
        val opened = mutableListOf<String>()
        val s = state.copy(waterLine = "Usual · 2,300 ml")
        rule.setContent { ElioTheme(false) { SettingsScreen(s, {}, { opened += it }, {}) } }
        rule.onNodeWithText("Usual · 2,300 ml").performScrollTo().assertExists()
        rule.onNodeWithTag("row_water").performScrollTo().performClick()
        assertEquals(listOf("water"), opened)
    }

    @Test fun waterGoalSaves() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("water", state, onSave = { saved += it; true }) }
        field("waterField").performTextReplacement("2800")
        assertTrue(saved.isEmpty())
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(2800, saved.single().waterGoalMl)
    }

    @Test fun waterGoalBlankGoesBackToUsual() {
        val saved = mutableListOf<Profile>()
        val s = state.copy(profile = profile.copy(waterGoalMl = 3000))
        rule.setContent { Host("water", s, onSave = { saved += it; true }) }
        field("waterField").performTextReplacement("")
        rule.onNodeWithTag("draftSave").performClick()
        assertNull(saved.single().waterGoalMl)
    }

    @Test fun waterGoalOutOfRangeBlocksSave() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("water", state, onSave = { saved += it; true }) }
        field("waterField").performTextReplacement("100")
        rule.onNodeWithText("Enter 500 to 6,000 ml.").assertExists()
        rule.onNodeWithTag("draftSave").assertIsNotEnabled()
        assertTrue(saved.isEmpty())
    }

    @Test fun waterNudgeToggle() {
        val saved = mutableListOf<Profile>()
        rule.setContent { Host("nudges", state, onSave = { saved += it; true }) }
        rule.onNodeWithTag("nudge_HYDRATE").performScrollTo().assertIsOn().performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertTrue("HYDRATE" in saved.single().nudgesOff)
    }
}
