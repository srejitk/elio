package io.github.srejitk.elio.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Line glyphs on a 24 grid, 1.6 stroke, round caps. Black stroke: tint at the use site. */
object Glyphs {
    private fun glyph(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in paths) {
            b.addPath(
                pathData = addPathNodes(p), stroke = SolidColor(Color.Black), strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    val moon = glyph("moon", "M20 14.6A8 8 0 1 1 9.4 4a6.5 6.5 0 0 0 10.6 10.6z")
    val bell = glyph("bell", "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15z", "M10 20.5a2 2 0 0 0 4 0")
    val cup = glyph(
        "cup", "M5.5 9.5h10v4.5a4 4 0 0 1-4 4h-2a4 4 0 0 1-4-4z",
        "M15.5 10.5h1.5a2 2 0 0 1 0 4h-1.5M8.5 4.5v2M12.5 4.5v2",
    )
    val sun = glyph(
        "sun", circle(12f, 12f, 4f), "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6L7 7M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4",
    )
    val check = glyph("check", "M5 12.5l4.5 4.5L19 7.5")
    val walk = glyph(
        "walk", circle(12.5f, 4.6f, 1.7f), "M12.4 8.2L11 14M11 14l-2.6 6M11 14l3.6 3 .2 3.6M12.3 9.2L9.4 12M12.3 9.2l3.2 2.4",
    )
    val paddle: ImageVector = ImageVector.Builder("paddle", 24.dp, 24.dp, 24f, 24f).apply {
        // blade: ellipse 13.2x10.8 centred (13.2, 9.8), rotated -40 degrees
        addPath(pathData = addPathNodes("M13.2 4.4a6.6 5.4 -40 1 0 0.01 0z"), fill = SolidColor(Color.Black))
        addPath(pathData = addPathNodes("M8.6 15.2L5 19.2"), stroke = SolidColor(Color.Black), strokeLineWidth = 4.4f, strokeLineCap = StrokeCap.Round)
        addPath(pathData = addPathNodes(circle(20.4f, 19f, 1.7f)), fill = SolidColor(Color.Black))
    }.build()
    val externalLink = glyph("externalLink", "M14 4h6v6M20 4l-9 9M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4")
    val checkCircle = glyph("checkCircle", circle(12f, 12f, 8.5f), "M8.5 12.3l2.5 2.5 4.5-5")
    val info = glyph("info", circle(12f, 12f, 8.5f), "M12 11v5M12 8v.01")

    /** Shuttlecock, cork down: feather skirt, its band and middle quill, then the cork. */
    val shuttle = glyph("shuttle", "M9.5 16.5L7 4.5h10l-2.5 12", "M8.1 9.8h7.8M12 4.5v12", "M9.5 16.5h5a2.5 2.5 0 0 1-5 0z")
    val dumbbell = glyph("dumbbell", "M6.5 7v10M17.5 7v10M3.5 9.5v5M20.5 9.5v5M6.5 12h11")
    val cloudOff = glyph("cloudOff", "M6.5 18.5h11a4 4 0 0 0 .9-7.9 6 6 0 0 0-10.4-1.6 4.7 4.7 0 0 0-1.5 9.5z", "M4 4l16 16")
    val back = glyph("back", "M15 5l-7 7 7 7")
    val chevron = glyph("chevron", "M9 6l6 6-6 6")
}
