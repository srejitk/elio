package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.ui.components.SheetBody
import io.github.srejitk.elio.ui.screens.today.WaterSheetContent
import io.github.srejitk.elio.ui.state.WaterEntryUi
import io.github.srejitk.elio.ui.state.WaterUi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WaterSheetShotTest {
    private val now = Instant.parse("2026-12-14T14:10:00Z").toEpochMilli()
    private val e1 = Instant.parse("2026-12-14T08:10:00Z").toEpochMilli()
    private val e2 = Instant.parse("2026-12-14T10:30:00Z").toEpochMilli()
    private val e3 = Instant.parse("2026-12-14T12:15:00Z").toEpochMilli()
    private val e4 = Instant.parse("2026-12-14T13:40:00Z").toEpochMilli()
    private val water = WaterUi(
        1000, 2900, "1,000 of 2,900 ml", "300 ml behind pace", 1000f / 2900f,
        listOf(
            WaterEntryUi(e4, 250, "13:40"),
            WaterEntryUi(e3, 250, "12:15"),
            WaterEntryUi(e2, 250, "10:30"),
            WaterEntryUi(e1, 250, "08:10"),
        ),
    )
    private val empty = WaterUi(0, 2900, "0 of 2,900 ml", "2,900 ml to go", 0f, emptyList())

    @Composable
    private fun Host(w: WaterUi, unsynced: Set<Long> = emptySet()) {
        Box(Modifier.fillMaxSize()) {
            SheetBody({}) {
                WaterSheetContent(w, { _, _ -> }, { _, _, _ -> }, {}, {}, unsynced, { now }, ZoneOffset.UTC)
            }
        }
    }

    @Test fun default() = shoot("water-sheet", "default") { Host(water, unsynced = setOf(e4)) }

    @OptIn(ExperimentalTestApi::class)
    @Test fun amount400() = shootAfter("water-sheet", "amount-400", 1f, 844, {
        repeat(3) { onNodeWithContentDescription("Increase").performClick() }
    }) { Host(water, unsynced = setOf(e4)) }

    @OptIn(ExperimentalTestApi::class)
    @Test fun editing() = shootAfter("water-sheet", "editing", 1f, 844, {
        onNodeWithText("13:40 \u00b7 250").performClick()
    }) { Host(water, unsynced = setOf(e4)) }

    @Test fun empty() = shoot("water-sheet", "empty") { Host(empty) }

    @Test fun defaultLarge() = shoot("water-sheet", "default-large", fontScale = 1.3f) {
        Host(water, unsynced = setOf(e4))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun amount400Large() = shootAfter("water-sheet", "amount-400-large", 1.3f, 844, {
        repeat(3) { onNodeWithContentDescription("Increase").performClick() }
    }) { Host(water, unsynced = setOf(e4)) }

    @OptIn(ExperimentalTestApi::class)
    @Test fun editingLarge() = shootAfter("water-sheet", "editing-large", 1.3f, 844, {
        onNodeWithText("13:40 \u00b7 250").performClick()
    }) { Host(water, unsynced = setOf(e4)) }

    @Test fun emptyLarge() = shoot("water-sheet", "empty-large", fontScale = 1.3f) { Host(empty) }
}
