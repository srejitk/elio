package io.github.srejitk.elio.ui.screens.energy

import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.ui.components.Feedback
import io.github.srejitk.elio.ui.state.COFFEE_NOT_SYNCED
import io.github.srejitk.elio.ui.state.CoffeeLog
import io.github.srejitk.elio.ui.state.LoggedDoseUi
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class CoffeeFeedbackTest {
    private class Rec : Feedback {
        val events = mutableListOf<String>()
        var action: (() -> Unit)? = null
        override fun show(message: String, actionLabel: String?, onAction: (() -> Unit)?) { events += "show:$message|$actionLabel"; action = onAction }
        override fun confirm() { events += "confirm" }
        override fun reject() { events += "reject" }
    }

    private val dose = CaffeineDose(Instant.parse("2026-10-21T14:10:00Z"), 95.0)

    @Test fun loggedShowsMessageWithUndoThatRemovesTheDose() {
        val f = Rec(); var undone: CaffeineDose? = null
        f.coffeeLogged(CoffeeLog.Saved(dose, "Logged 95 mg at 14:10", true)) { undone = it }
        assertEquals(listOf("confirm", "show:Logged 95 mg at 14:10|Undo"), f.events)
        f.action!!.invoke()
        assertEquals(dose, undone)
    }

    @Test fun unsyncedSaysSavedOnThisPhone() {
        val f = Rec()
        f.coffeeLogged(CoffeeLog.Saved(dose, "Logged 95 mg at 14:10", false)) {}
        assertEquals("show:Logged 95 mg at 14:10. $COFFEE_NOT_SYNCED|Undo", f.events.last())
        assertEquals("Saved on this phone, couldn't sync to Health Connect.", COFFEE_NOT_SYNCED)
    }

    @Test fun failureRejectsAndExplains() {
        val f = Rec()
        f.coffeeLogged(CoffeeLog.Failed("Couldn't save that coffee. Try again.")) { error("no undo") }
        assertEquals(listOf("reject", "show:Couldn't save that coffee. Try again.|null"), f.events)
    }

    @Test fun repeatedTapSaysNothing() {
        val f = Rec()
        f.coffeeLogged(CoffeeLog.Ignored) {}
        assertEquals(emptyList<String>(), f.events)
    }

    @Test fun removedOffersUndoThatRestores() {
        val f = Rec(); var restored: LoggedDoseUi? = null
        val d = LoggedDoseUi(1L, 95, "14:10", "Coffee")
        f.coffeeRemoved(d) { restored = it }
        assertEquals(listOf("confirm", "show:Removed 95 mg from 14:10|Undo"), f.events)
        f.action!!.invoke()
        assertEquals(d, restored)
    }
}
