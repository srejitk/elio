package io.github.srejitk.elio.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.LogChip
import io.github.srejitk.elio.ui.components.LogSheetHeader
import io.github.srejitk.elio.ui.components.TodayChips
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LogSheetTopShotTest {
    private val drinks = listOf(
        LogChip(1L, "08:10 · 250", localOnly = false),
        LogChip(2L, "10:30 · 250", localOnly = false),
        LogChip(3L, "12:15 · 250", localOnly = false),
        LogChip(4L, "13:40 · 250", localOnly = true),
    )

    @Composable private fun Board(content: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxWidth().background(ElioTheme.colors.card).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }

    @Test fun header() = shoot("log-sheet-top", "header") {
        Board { LogSheetHeader("Water", "1,000 of 2,900 ml") }
    }

    @Test fun headerEditing() = shoot("log-sheet-top", "header-editing") {
        Board { LogSheetHeader("Water", "Editing 13:40 drink", rightAction = "Cancel", onRightAction = {}) }
    }

    @Test fun chips() = shoot("log-sheet-top", "chips") {
        Board { TodayChips(drinks, selectedKey = null, emptyText = "Nothing yet today", onTap = {}) }
    }

    @Test fun chipsSelected() = shoot("log-sheet-top", "chips-selected") {
        Board { TodayChips(drinks, selectedKey = 4L, emptyText = "Nothing yet today", onTap = {}) }
    }

    @Test fun chipsOverflow() = shoot("log-sheet-top", "chips-overflow") {
        val many = drinks + listOf(
            LogChip(5L, "14:40 · 500", localOnly = false),
            LogChip(6L, "16:10 · 250", localOnly = true),
            LogChip(7L, "18:30 · 250", localOnly = false),
        )
        Board { TodayChips(many, selectedKey = 7L, emptyText = "Nothing yet today", onTap = {}) }
    }

    @Test fun empty() = shoot("log-sheet-top", "empty") {
        Board { TodayChips(emptyList(), selectedKey = null, emptyText = "Nothing yet today", onTap = {}) }
    }

    @Test fun large() = shoot("log-sheet-top", "large", fontScale = 1.3f) {
        Board {
            LogSheetHeader("Water", "1,000 of 2,900 ml")
            LogSheetHeader("Water", "Editing 13:40 drink", rightAction = "Cancel", onRightAction = {})
            TodayChips(drinks, selectedKey = 4L, emptyText = "Nothing yet today", onTap = {})
            TodayChips(emptyList(), selectedKey = null, emptyText = "Nothing yet today", onTap = {})
        }
    }
}
