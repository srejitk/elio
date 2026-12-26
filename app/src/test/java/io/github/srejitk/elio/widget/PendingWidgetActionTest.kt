package io.github.srejitk.elio.widget

import io.github.srejitk.elio.engine.Activity
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class PendingWidgetActionTest {
    @After fun reset() = PendingWidgetAction.clear()

    @Test fun takeReturnsOnceAndClears() {
        PendingWidgetAction.set(WidgetAction.Coffee, 1_000)
        assertEquals(WidgetAction.Coffee, PendingWidgetAction.take(2_000))
        assertNull(PendingWidgetAction.take(2_000))
        assertNull(PendingWidgetAction.pending.value)
    }

    @Test fun expiresAfterAMinute() {
        PendingWidgetAction.set(WidgetAction.Start(Activity.WALK), 1_000)
        assertNull(PendingWidgetAction.take(1_000 + PendingWidgetAction.MAX_AGE_MS + 1))
        PendingWidgetAction.set(WidgetAction.Start(Activity.WALK), 1_000)
        assertEquals(WidgetAction.Start(Activity.WALK), PendingWidgetAction.take(1_000 + PendingWidgetAction.MAX_AGE_MS))
    }

    @Test fun aSecondTapReplacesTheFirst() {
        PendingWidgetAction.set(WidgetAction.Coffee, 1_000)
        PendingWidgetAction.set(WidgetAction.Start(Activity.RUN), 1_500)
        assertEquals(WidgetAction.Start(Activity.RUN), PendingWidgetAction.take(2_000))
    }
}
