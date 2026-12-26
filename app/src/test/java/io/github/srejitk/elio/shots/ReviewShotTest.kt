package io.github.srejitk.elio.shots

import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.ui.screens.review.ReviewScreen
import io.github.srejitk.elio.ui.screens.review.reviewDefault
import io.github.srejitk.elio.ui.screens.review.reviewEmpty
import io.github.srejitk.elio.ui.screens.review.reviewLongDetail
import io.github.srejitk.elio.ui.screens.review.reviewNeedsSync
import io.github.srejitk.elio.ui.screens.review.toggled
import io.github.srejitk.elio.ui.state.ReviewState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReviewShotTest {
    private fun screen(s: ReviewState) = @androidx.compose.runtime.Composable { ReviewScreen(s, { _, _ -> }, {}, {}, {}) }

    @Test fun toggleClearsSelected() {
        assertNull(toggled(MomentLabel.WALK, MomentLabel.WALK))
        assertEquals(MomentLabel.WORKOUT, toggled(MomentLabel.WALK, MomentLabel.WORKOUT))
        assertEquals(MomentLabel.WALK, toggled(null, MomentLabel.WALK))
    }

    @Test fun shot_default() = shoot("review", "default", height = 851, content = screen(reviewDefault))

    @Test fun shot_needs_sync() = shoot("review", "needs-sync", height = 851, content = screen(reviewNeedsSync))

    @Test fun shot_needs_sync_font130() = shoot("review", "needs-sync-font130", fontScale = 1.3f, height = 851, content = screen(reviewNeedsSync))

    @Test fun shot_font130() = shoot("review", "font130", fontScale = 1.3f, height = 851, content = screen(reviewDefault))

    @Test fun shot_empty() = shoot("review", "empty", height = 851, content = screen(reviewEmpty))

    @Test fun shot_empty_font130() = shoot("review", "empty-font130", fontScale = 1.3f, height = 851, content = screen(reviewEmpty))

    @Test fun shot_long_detail() = shoot("review", "long-detail-font130", fontScale = 1.3f, height = 851, content = screen(reviewLongDetail))

    @Test fun shot_long_detail_largest_font() = shoot("review", "long-detail-2x", fontScale = 2f, height = 851, content = screen(reviewLongDetail))
}
