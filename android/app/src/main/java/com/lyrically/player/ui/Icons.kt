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
        fill {
            moveTo(8f, 5.2f); lineTo(19f, 12f); lineTo(8f, 18.8f); close()
        }
    }

    val Pause: ImageVector = icon("Pause") {
        fill {
            moveTo(6.8f, 5f); lineTo(10.4f, 5f); lineTo(10.4f, 19f); lineTo(6.8f, 19f); close()
        }
        fill {
            moveTo(13.6f, 5f); lineTo(17.2f, 5f); lineTo(17.2f, 19f); lineTo(13.6f, 19f); close()
        }
    }

    val Next: ImageVector = icon("Next") {
        fill {
            moveTo(5.6f, 5f); lineTo(8.2f, 5f); lineTo(8.2f, 19f); lineTo(5.6f, 19f); close()
        }
        fill {
            moveTo(9.8f, 5f); lineTo(19f, 12f); lineTo(9.8f, 19f); close()
        }
    }

    val Prev: ImageVector = icon("Prev") {
        fill {
            moveTo(15.8f, 5f); lineTo(18.4f, 5f); lineTo(18.4f, 19f); lineTo(15.8f, 19f); close()
        }
        fill {
            moveTo(14.2f, 5f); lineTo(5f, 12f); lineTo(14.2f, 19f); close()
        }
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
        stroke {
            moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f)
        }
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
        fill {
            moveTo(10.4f, 5f); lineTo(18f, 6.8f); lineTo(18f, 9.4f); lineTo(10.4f, 7.6f); close()
        }
        fill {
            moveTo(10.4f, 5f); lineTo(12f, 5f); lineTo(12f, 17.2f); lineTo(10.4f, 17.2f); close()
        }
    }

    val ArrowUp: ImageVector = icon("ArrowUp") {
        stroke {
            moveTo(12f, 19.5f); lineTo(12f, 5f)
            moveTo(5.2f, 11.8f); lineTo(12f, 5f); lineTo(18.8f, 11.8f)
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
        stroke {
            moveTo(3.5f, 6.5f); lineTo(3.5f, 17.5f); lineTo(20.5f, 17.5f); lineTo(20.5f, 6.5f); close()
        }
        fill {
            moveTo(10.3f, 9.2f); lineTo(15.5f, 12f); lineTo(10.3f, 14.8f); close()
        }
    }
}
