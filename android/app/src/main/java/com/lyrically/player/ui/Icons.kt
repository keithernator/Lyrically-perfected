package com.lyrically.player.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Self-contained icon set (no icon-library dependency — deterministic builds).
 * All icons use a 24×24 viewport and are tinted by the `Icon` composable.
 */
object AppIcons {

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.fill(block: PathBuilder.() -> Unit) {
        path(fill = SolidColor(Color.Black)) { block() }
    }

    private fun ImageVector.Builder.stroke(block: PathBuilder.() -> Unit) {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) { block() }
    }

    val Play: ImageVector = icon("Play") {
        fill { moveTo(8f, 5.2f); lineTo(19f, 12f); lineTo(8f, 18.8f); close() }
    }

    val Pause: ImageVector = icon("Pause") {
        fill { moveTo(6.8f, 5f); lineTo(10.4f, 5f); lineTo(10.4f, 19f); lineTo(6.8f, 19f); close() }
        fill { moveTo(13.6f, 5f); lineTo(17.2f, 5f); lineTo(17.2f, 19f); lineTo(13.6f, 19f); close() }
    }

    val Next: ImageVector = icon("Next") {
        fill { moveTo(5.6f, 5f); lineTo(8.2f, 5f); lineTo(8.2f, 19f); lineTo(5.6f, 19f); close() }
        fill { moveTo(9.8f, 5f); lineTo(19f, 12f); lineTo(9.8f, 19f); close() }
    }

    val Prev: ImageVector = icon("Prev") {
        fill { moveTo(15.8f, 5f); lineTo(18.4f, 5f); lineTo(18.4f, 19f); lineTo(15.8f, 19f); close() }
        fill { moveTo(14.2f, 5f); lineTo(5f, 12f); lineTo(14.2f, 19f); close() }
    }

    val Shuffle: ImageVector = icon("Shuffle") {
        stroke {
            moveTo(16f, 3f); lineTo(21f, 3f); lineTo(21f, 8f)
            moveTo(4f, 20f); lineTo(21f, 3f)
            moveTo(21f, 16f); lineTo(21f, 21f); lineTo(16f, 21f)
            moveTo(15f, 15f); lineTo(21f, 21f)
            moveTo(4f, 4f); lineTo(9f, 9f)
        }
    }

    val Repeat: ImageVector = icon("Repeat") {
        stroke {
            moveTo(17f, 2.5f); lineTo(20.5f, 6f); lineTo(17f, 9.5f)
            moveTo(3f, 11f); lineTo(3f, 10f)
            curveTo(3f, 7.8f, 4.8f, 6f, 7f, 6f); lineTo(20.5f, 6f)
            moveTo(7f, 21.5f); lineTo(3.5f, 18f); lineTo(7f, 14.5f)
            moveTo(21f, 13f); lineTo(21f, 14f)
            curveTo(21f, 16.2f, 19.2f, 18f, 17f, 18f); lineTo(3.5f, 18f)
        }
    }

    val RepeatOne: ImageVector = icon("RepeatOne") {
        stroke {
            moveTo(17f, 2.5f); lineTo(20.5f, 6f); lineTo(17f, 9.5f)
            moveTo(3f, 11f); lineTo(3f, 10f)
            curveTo(3f, 7.8f, 4.8f, 6f, 7f, 6f); lineTo(20.5f, 6f)
            moveTo(7f, 21.5f); lineTo(3.5f, 18f); lineTo(7f, 14.5f)
            moveTo(21f, 13f); lineTo(21f, 14f)
            curveTo(21f, 16.2f, 19.2f, 18f, 17f, 18f); lineTo(3.5f, 18f)
            moveTo(11.2f, 11f); lineTo(12.7f, 9.7f); lineTo(12.7f, 15f)
        }
    }

    val Search: ImageVector = icon("Search") {
        stroke {
            moveTo(5f, 10.5f)
            curveTo(5f, 7.46f, 7.46f, 5f, 10.5f, 5f)
            curveTo(13.54f, 5f, 16f, 7.46f, 16f, 10.5f)
            curveTo(16f, 13.54f, 13.54f, 16f, 10.5f, 16f)
            curveTo(7.46f, 16f, 5f, 13.54f, 5f, 10.5f)
            moveTo(14.7f, 14.7f); lineTo(20f, 20f)
        }
    }

    val Download: ImageVector = icon("Download") {
        stroke {
            moveTo(12f, 3.5f); lineTo(12f, 15f)
            moveTo(7f, 11f); lineTo(12f, 16f); lineTo(17f, 11f)
            moveTo(5f, 19.5f); lineTo(19f, 19.5f)
        }
    }

    val Check: ImageVector = icon("Check") {
        stroke { moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f) }
    }

    val MusicNote: ImageVector = icon("MusicNote") {
        fill {
            moveTo(6f, 17f)
            curveTo(6f, 15.34f, 7.34f, 14f, 9f, 14f)
            curveTo(10.66f, 14f, 12f, 15.34f, 12f, 17f)
            curveTo(12f, 18.66f, 10.66f, 20f, 9f, 20f)
            curveTo(7.34f, 20f, 6f, 18.66f, 6f, 17f)
            close()
        }
        fill { moveTo(10.4f, 5f); lineTo(18f, 6.8f); lineTo(18f, 9.4f); lineTo(10.4f, 7.6f); close() }
        fill { moveTo(10.4f, 5f); lineTo(12f, 5f); lineTo(12f, 17.2f); lineTo(10.4f, 17.2f); close() }
    }

    val ArrowUp: ImageVector = icon("ArrowUp") {
        stroke {
            moveTo(12f, 19.5f); lineTo(12f, 5f)
            moveTo(5.2f, 11.8f); lineTo(12f, 5f); lineTo(18.8f, 11.8f)
        }
    }

    val ArrowLeft: ImageVector = icon("ArrowLeft") {
        stroke {
            moveTo(19f, 12f); lineTo(5f, 12f)
            moveTo(11.8f, 5.2f); lineTo(5f, 12f); lineTo(11.8f, 18.8f)
        }
    }

    val Close: ImageVector = icon("Close") {
        stroke {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val Sort: ImageVector = icon("Sort") {
        stroke {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(6f, 12f); lineTo(18f, 12f)
            moveTo(9f, 17f); lineTo(15f, 17f)
        }
    }

    val Video: ImageVector = icon("Video") {
        stroke { moveTo(3.5f, 6.5f); lineTo(3.5f, 17.5f); lineTo(20.5f, 17.5f); lineTo(20.5f, 6.5f); close() }
        fill { moveTo(10.3f, 9.2f); lineTo(15.5f, 12f); lineTo(10.3f, 14.8f); close() }
    }

    /* ------------------------- v0.2.0 additions ------------------------- */

    val Home: ImageVector = icon("Home") {
        stroke {
            moveTo(4f, 10.5f); lineTo(12f, 3.5f); lineTo(20f, 10.5f)
            moveTo(6f, 9.5f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 9.5f)
            moveTo(10f, 20f); lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 20f)
        }
    }

    val Grid: ImageVector = icon("Grid") {
        fill { moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close() }
        fill { moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close() }
        fill { moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close() }
        fill { moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close() }
    }

    val User: ImageVector = icon("User") {
        stroke {
            moveTo(12f, 11.5f)
            curveTo(14.2f, 11.5f, 16f, 9.7f, 16f, 7.5f)
            curveTo(16f, 5.3f, 14.2f, 3.5f, 12f, 3.5f)
            curveTo(9.8f, 3.5f, 8f, 5.3f, 8f, 7.5f)
            curveTo(8f, 9.7f, 9.8f, 11.5f, 12f, 11.5f)
            close()
            moveTo(4.5f, 20.5f)
            curveTo(4.5f, 16.4f, 7.9f, 14f, 12f, 14f)
            curveTo(16.1f, 14f, 19.5f, 16.4f, 19.5f, 20.5f)
        }
    }

    val Clock: ImageVector = icon("Clock") {
        stroke {
            moveTo(12f, 3.5f)
            curveTo(7.3f, 3.5f, 3.5f, 7.3f, 3.5f, 12f)
            curveTo(3.5f, 16.7f, 7.3f, 20.5f, 12f, 20.5f)
            curveTo(16.7f, 20.5f, 20.5f, 16.7f, 20.5f, 12f)
            curveTo(20.5f, 7.3f, 16.7f, 3.5f, 12f, 3.5f)
            close()
            moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f)
        }
    }

    val Plus: ImageVector = icon("Plus") {
        stroke {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val Star: ImageVector = icon("Star") {
        fill {
            moveTo(12f, 3f); lineTo(14.6f, 8.6f); lineTo(20.5f, 9.2f)
            lineTo(16.2f, 13.3f); lineTo(17.4f, 19.2f); lineTo(12f, 16.2f)
            lineTo(6.6f, 19.2f); lineTo(7.8f, 13.3f); lineTo(3.5f, 9.2f)
            lineTo(9.4f, 8.6f); close()
        }
    }

    val External: ImageVector = icon("External") {
        stroke {
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f)
            moveTo(20f, 4f); lineTo(11f, 13f)
            moveTo(18f, 14f); lineTo(18f, 20f); lineTo(4f, 20f); lineTo(4f, 6f); lineTo(10f, 6f)
        }
    }

    val Trash: ImageVector = icon("Trash") {
        stroke {
            moveTo(4.5f, 6.5f); lineTo(19.5f, 6.5f)
            moveTo(9f, 6f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 6f)
            moveTo(6.5f, 6.5f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 6.5f)
            moveTo(10f, 10f); lineTo(10f, 16.5f)
            moveTo(14f, 10f); lineTo(14f, 16.5f)
        }
    }

    val Photo: ImageVector = icon("Photo") {
        stroke {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(4f, 16f); lineTo(9f, 11f); lineTo(13f, 15f); lineTo(16f, 12f); lineTo(20f, 16f)
        }
        fill {
            moveTo(15.2f, 8.2f)
            curveTo(15.2f, 7.26f, 15.96f, 6.5f, 16.9f, 6.5f)
            curveTo(17.84f, 6.5f, 18.6f, 7.26f, 18.6f, 8.2f)
            curveTo(18.6f, 9.14f, 17.84f, 9.9f, 16.9f, 9.9f)
            curveTo(15.96f, 9.9f, 15.2f, 9.14f, 15.2f, 8.2f)
            close()
        }
    }

    val Lines: ImageVector = icon("Lines") {
        stroke {
            moveTo(6f, 6f); lineTo(18f, 6f)
            moveTo(6f, 10f); lineTo(18f, 10f)
            moveTo(6f, 14f); lineTo(14f, 14f)
            moveTo(6f, 18f); lineTo(11f, 18f)
        }
    }

    val ChevronRight: ImageVector = icon("ChevronRight") {
        stroke { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }
    }

    val Enter: ImageVector = icon("Enter") {
        stroke {
            moveTo(4f, 4f); lineTo(4f, 20f)
            moveTo(9f, 12f); lineTo(19f, 12f)
            moveTo(14f, 7f); lineTo(19f, 12f); lineTo(14f, 17f)
        }
    }

    val Power: ImageVector = icon("Power") {
        stroke {
            moveTo(12f, 3.5f); lineTo(12f, 11f)
            moveTo(7.2f, 6.2f)
            curveTo(4.9f, 7.8f, 3.5f, 10.3f, 3.5f, 13f)
            curveTo(3.5f, 18.2f, 7.8f, 22f, 12f, 22f)
            curveTo(16.2f, 22f, 20.5f, 18.2f, 20.5f, 13f)
            curveTo(20.5f, 10.3f, 19.1f, 7.8f, 16.8f, 6.2f)
        }
    }

    val Sparkle: ImageVector = icon("Sparkle") {
        fill {
            moveTo(12f, 2.5f); lineTo(13.7f, 8.3f); lineTo(19.5f, 10f)
            lineTo(13.7f, 11.7f); lineTo(12f, 17.5f); lineTo(10.3f, 11.7f)
            lineTo(4.5f, 10f); lineTo(10.3f, 8.3f); close()
        }
        fill {
            moveTo(18.6f, 15.2f); lineTo(19.3f, 17.4f); lineTo(21.5f, 18.1f)
            lineTo(19.3f, 18.8f); lineTo(18.6f, 21f); lineTo(17.9f, 18.8f)
            lineTo(15.7f, 18.1f); lineTo(17.9f, 17.4f); close()
        }
    }

    val Gear: ImageVector = icon("Gear") {
        stroke {
            moveTo(8.8f, 12f)
            curveTo(8.8f, 10.22f, 10.22f, 8.8f, 12f, 8.8f)
            curveTo(13.78f, 8.8f, 15.2f, 10.22f, 15.2f, 12f)
            curveTo(15.2f, 13.78f, 13.78f, 15.2f, 12f, 15.2f)
            curveTo(10.22f, 15.2f, 8.8f, 13.78f, 8.8f, 12f)
            close()
            moveTo(17.4f, 12f); lineTo(20.6f, 12f)
            moveTo(15.82f, 15.82f); lineTo(18.08f, 18.08f)
            moveTo(12f, 17.4f); lineTo(12f, 20.6f)
            moveTo(8.18f, 15.82f); lineTo(5.92f, 18.08f)
            moveTo(6.6f, 12f); lineTo(3.4f, 12f)
            moveTo(8.18f, 8.18f); lineTo(5.92f, 5.92f)
            moveTo(12f, 6.6f); lineTo(12f, 3.4f)
            moveTo(15.82f, 8.18f); lineTo(18.08f, 5.92f)
        }
    }
}
