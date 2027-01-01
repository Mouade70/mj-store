package mj.store.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Original geometric line icons drawn for MJ Store (24dp grid, 1.8 stroke). No emoji, no copied assets. */
object MjIcons {
    private fun icon(name: String, filled: Boolean = false, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = if (filled) null else SolidColor(Color.Black),
                strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    val Today = icon("today") {
        moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
        moveTo(4f, 9.5f); lineTo(20f, 9.5f)
        moveTo(8f, 3f); lineTo(8f, 6.5f); moveTo(16f, 3f); lineTo(16f, 6.5f)
        moveTo(7.5f, 13f); lineTo(12f, 13f); moveTo(7.5f, 16f); lineTo(15f, 16f)
    }
    val Apps = icon("apps") {
        moveTo(4.5f, 4.5f); lineTo(10.5f, 4.5f); lineTo(10.5f, 10.5f); lineTo(4.5f, 10.5f); close()
        moveTo(13.5f, 4.5f); lineTo(19.5f, 4.5f); lineTo(19.5f, 10.5f); lineTo(13.5f, 10.5f); close()
        moveTo(4.5f, 13.5f); lineTo(10.5f, 13.5f); lineTo(10.5f, 19.5f); lineTo(4.5f, 19.5f); close()
        moveTo(13.5f, 13.5f); lineTo(19.5f, 13.5f); lineTo(19.5f, 19.5f); lineTo(13.5f, 19.5f); close()
    }
    val Games = icon("games") {
        moveTo(7f, 8f); lineTo(17f, 8f)
        curveTo(19.5f, 8f, 21f, 10.5f, 20.4f, 14f)
        curveTo(19.9f, 16.8f, 16.8f, 17.4f, 15.2f, 15.4f)
        lineTo(14.2f, 14.2f); lineTo(9.8f, 14.2f); lineTo(8.8f, 15.4f)
        curveTo(7.2f, 17.4f, 4.1f, 16.8f, 3.6f, 14f)
        curveTo(3f, 10.5f, 4.5f, 8f, 7f, 8f); close()
        moveTo(8f, 10.8f); lineTo(8f, 13.2f); moveTo(6.8f, 12f); lineTo(9.2f, 12f)
        moveTo(15.6f, 11f); lineTo(15.61f, 11f); moveTo(17.4f, 12.8f); lineTo(17.41f, 12.8f)
    }
    val Search = icon("search") {
        moveTo(11f, 4.5f)
        curveTo(14.6f, 4.5f, 17.5f, 7.4f, 17.5f, 11f)
        curveTo(17.5f, 14.6f, 14.6f, 17.5f, 11f, 17.5f)
        curveTo(7.4f, 17.5f, 4.5f, 14.6f, 4.5f, 11f)
        curveTo(4.5f, 7.4f, 7.4f, 4.5f, 11f, 4.5f); close()
        moveTo(16f, 16f); lineTo(20.5f, 20.5f)
    }
    val Library = icon("library") {
        moveTo(5f, 4f); lineTo(19f, 4f); lineTo(19f, 20f); lineTo(5f, 20f); close()
        moveTo(9f, 4f); lineTo(9f, 20f)
        moveTo(13f, 8f); lineTo(16.5f, 8f); moveTo(13f, 12f); lineTo(16.5f, 12f)
    }
    val Tv = icon("tv") {
        moveTo(3.5f, 6.5f); lineTo(20.5f, 6.5f); lineTo(20.5f, 17f); lineTo(3.5f, 17f); close()
        moveTo(9f, 20.5f); lineTo(15f, 20.5f); moveTo(12f, 17f); lineTo(12f, 20.5f)
        moveTo(10.2f, 9.8f); lineTo(15f, 11.75f); lineTo(10.2f, 13.7f); close()
    }
    val Film = icon("film") {
        moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
        moveTo(8f, 5f); lineTo(8f, 19f); moveTo(16f, 5f); lineTo(16f, 19f)
        moveTo(4f, 9.5f); lineTo(8f, 9.5f); moveTo(4f, 14.5f); lineTo(8f, 14.5f)
        moveTo(16f, 9.5f); lineTo(20f, 9.5f); moveTo(16f, 14.5f); lineTo(20f, 14.5f)
    }
    val Music = icon("music") {
        moveTo(9f, 18.5f); lineTo(9f, 6f); lineTo(19f, 4f); lineTo(19f, 16.5f)
        moveTo(9f, 9f); lineTo(19f, 7f)
        moveTo(6.2f, 18.5f)
        curveTo(6.2f, 17.1f, 7.5f, 16f, 9f, 16f)
        curveTo(10.5f, 16f, 11.8f, 17.1f, 11.8f, 18.5f)
        curveTo(11.8f, 19.9f, 10.5f, 21f, 9f, 21f)
        curveTo(7.5f, 21f, 6.2f, 19.9f, 6.2f, 18.5f); close()
    }
    val Code = icon("code") {
        moveTo(8.5f, 7f); lineTo(4f, 12f); lineTo(8.5f, 17f)
        moveTo(15.5f, 7f); lineTo(20f, 12f); lineTo(15.5f, 17f)
        moveTo(13.5f, 4.5f); lineTo(10.5f, 19.5f)
    }
    val Wand = icon("wand") {
        moveTo(5f, 19f); lineTo(15.5f, 8.5f)
        moveTo(17.5f, 3.5f); lineTo(17.5f, 6.5f); moveTo(16f, 5f); lineTo(19f, 5f)
        moveTo(20.5f, 9f); lineTo(20.5f, 11.5f); moveTo(19.25f, 10.25f); lineTo(21.75f, 10.25f)
    }
    val ChevronBack = icon("back") { moveTo(14.5f, 5f); lineTo(8f, 12f); lineTo(14.5f, 19f) }
    val ChevronNext = icon("next") { moveTo(9.5f, 5f); lineTo(16f, 12f); lineTo(9.5f, 19f) }
    val Star = icon("star", filled = true) {
        moveTo(12f, 3.2f); lineTo(14.5f, 8.6f); lineTo(20.3f, 9.3f); lineTo(16f, 13.2f)
        lineTo(17.2f, 18.9f); lineTo(12f, 16.1f); lineTo(6.8f, 18.9f); lineTo(8f, 13.2f)
        lineTo(3.7f, 9.3f); lineTo(9.5f, 8.6f); close()
    }
    val Download = icon("download") {
        moveTo(12f, 4f); lineTo(12f, 15f); moveTo(7f, 10.5f); lineTo(12f, 15.5f); lineTo(17f, 10.5f)
        moveTo(4.5f, 19.5f); lineTo(19.5f, 19.5f)
    }
    val Heart = icon("heart") {
        moveTo(12f, 20f)
        curveTo(5f, 15.5f, 3.5f, 11.5f, 5.2f, 8.2f)
        curveTo(6.8f, 5.2f, 10.8f, 5.4f, 12f, 8f)
        curveTo(13.2f, 5.4f, 17.2f, 5.2f, 18.8f, 8.2f)
        curveTo(20.5f, 11.5f, 19f, 15.5f, 12f, 20f); close()
    }
    val HeartFilled = icon("heart-filled", filled = true) {
        moveTo(12f, 20f)
        curveTo(5f, 15.5f, 3.5f, 11.5f, 5.2f, 8.2f)
        curveTo(6.8f, 5.2f, 10.8f, 5.4f, 12f, 8f)
        curveTo(13.2f, 5.4f, 17.2f, 5.2f, 18.8f, 8.2f)
        curveTo(20.5f, 11.5f, 19f, 15.5f, 12f, 20f); close()
    }
    val Share = icon("share") {
        moveTo(12f, 15f); lineTo(12f, 4f); moveTo(7.5f, 8f); lineTo(12f, 3.5f); lineTo(16.5f, 8f)
        moveTo(6f, 12f); lineTo(5f, 12f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 12f); lineTo(18f, 12f)
    }
    val Refresh = icon("refresh") {
        moveTo(19.5f, 12f)
        curveTo(19.5f, 16.1f, 16.1f, 19.5f, 12f, 19.5f)
        curveTo(7.9f, 19.5f, 4.5f, 16.1f, 4.5f, 12f)
        curveTo(4.5f, 7.9f, 7.9f, 4.5f, 12f, 4.5f)
        curveTo(14.6f, 4.5f, 16.8f, 5.8f, 18.2f, 7.8f)
        moveTo(18.6f, 3.8f); lineTo(18.4f, 8.2f); lineTo(14.2f, 7.6f)
    }
    val Close = icon("close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Check = icon("check") { moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f) }
    val Trash = icon("trash") {
        moveTo(4.5f, 6.5f); lineTo(19.5f, 6.5f); moveTo(9.5f, 6.5f); lineTo(9.5f, 4f); lineTo(14.5f, 4f); lineTo(14.5f, 6.5f)
        moveTo(6.5f, 6.5f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 6.5f)
    }
    val External = icon("external") {
        moveTo(10f, 5f); lineTo(5f, 5f); lineTo(5f, 19f); lineTo(19f, 19f); lineTo(19f, 14f)
        moveTo(14f, 5f); lineTo(19f, 5f); lineTo(19f, 10f); moveTo(19f, 5f); lineTo(12f, 12f)
    }
    val Bag = icon("bag") {
        moveTo(5.5f, 8f); lineTo(18.5f, 8f); lineTo(17.4f, 20f); lineTo(6.6f, 20f); close()
        moveTo(9f, 10.5f); lineTo(9f, 7f)
        curveTo(9f, 5f, 10.3f, 3.8f, 12f, 3.8f)
        curveTo(13.7f, 3.8f, 15f, 5f, 15f, 7f); lineTo(15f, 10.5f)
    }
}
