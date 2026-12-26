package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.AmountStepper
import io.github.srejitk.elio.ui.components.ChoiceChips
import io.github.srejitk.elio.ui.components.LogSheetButtons
import io.github.srejitk.elio.ui.components.TimeRow
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LogSheetControlsShotTest {
    private val presets = listOf("150", "250", "500", "750")

    @Composable
    private fun Board(amount: Int = 250, chip: Int? = 1, edit: Boolean = false) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AmountStepper(null, amount, "ml", 50, 50..2000, {})
            ChoiceChips(presets, chip, {})
            TimeRow("Now · 14:10", {})
            if (edit) LogSheetButtons("Save", {}, deleteLabel = "Delete") else LogSheetButtons("Add $amount ml", {})
        }
    }

    @Test fun stepper() = shoot("logsheet-controls", "stepper") { Board() }

    @Test fun stepperLarge() = shoot("logsheet-controls", "stepper-large", fontScale = 1.3f) { Board() }

    @Test fun chips() = shoot("logsheet-controls", "chips") { Board(chip = 2) }

    @Test fun chipsLarge() = shoot("logsheet-controls", "chips-large", fontScale = 1.3f) {
        Board(chip = 2)
    }

    @Test fun buttonsAdd() = shoot("logsheet-controls", "buttons-add") { Board() }

    @Test fun buttonsAddLarge() = shoot("logsheet-controls", "buttons-add-large", fontScale = 1.3f) { Board() }

    @Test fun buttonsEdit() = shoot("logsheet-controls", "buttons-edit") { Board(edit = true) }

    @Test fun buttonsEditLarge() = shoot("logsheet-controls", "buttons-edit-large", fontScale = 1.3f) { Board(edit = true) }
}
