package com.globalsouq.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * GLOBAL SOUQ's own line-icon family: 24dp grid, 1.8 round stroke, one visual language.
 * Tint them with Icon(tint = ...); the black used here is only a placeholder.
 */
private fun lineIcon(name: String, filled: Boolean = false, build: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .path(
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = build
        )
        .build()

private fun PathBuilder.heartShape() {
    moveTo(12f, 20.5f)
    curveTo(5f, 15.5f, 3f, 12f, 3f, 8.8f)
    curveTo(3f, 6.3f, 5f, 4.5f, 7.3f, 4.5f)
    curveTo(9.2f, 4.5f, 10.9f, 5.5f, 12f, 7.2f)
    curveTo(13.1f, 5.5f, 14.8f, 4.5f, 16.7f, 4.5f)
    curveTo(19f, 4.5f, 21f, 6.3f, 21f, 8.8f)
    curveTo(21f, 12f, 19f, 15.5f, 12f, 20.5f)
    close()
}

private fun PathBuilder.bookmarkShape() {
    moveTo(7f, 3.5f)
    lineTo(17f, 3.5f)
    lineTo(17f, 20.5f)
    lineTo(12f, 16.2f)
    lineTo(7f, 20.5f)
    close()
}

internal object SouqIcons {
    val Home: ImageVector by lazy {
        lineIcon("souq_home") {
            moveTo(4f, 10.5f); lineTo(12f, 3.8f); lineTo(20f, 10.5f)
            lineTo(20f, 19f); lineTo(15f, 19f); lineTo(15f, 13.5f)
            lineTo(9f, 13.5f); lineTo(9f, 19f); lineTo(4f, 19f); close()
        }
    }
    val Store: ImageVector by lazy {
        lineIcon("souq_store") {
            moveTo(4f, 9f); lineTo(5.6f, 4f); lineTo(18.4f, 4f); lineTo(20f, 9f)
            moveTo(4f, 9f); lineTo(20f, 9f)
            moveTo(5.5f, 9f); lineTo(5.5f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9f)
            moveTo(10f, 20f); lineTo(10f, 14.5f); lineTo(14f, 14.5f); lineTo(14f, 20f)
        }
    }
    val Reels: ImageVector by lazy {
        lineIcon("souq_reels") {
            moveTo(7f, 3.5f); lineTo(17f, 3.5f)
            quadTo(20.5f, 3.5f, 20.5f, 7f); lineTo(20.5f, 17f)
            quadTo(20.5f, 20.5f, 17f, 20.5f); lineTo(7f, 20.5f)
            quadTo(3.5f, 20.5f, 3.5f, 17f); lineTo(3.5f, 7f)
            quadTo(3.5f, 3.5f, 7f, 3.5f); close()
            moveTo(10f, 8.4f); lineTo(15.6f, 12f); lineTo(10f, 15.6f); close()
        }
    }
    val Chat: ImageVector by lazy {
        lineIcon("souq_chat") {
            moveTo(5f, 4.8f); lineTo(19f, 4.8f)
            quadTo(20.5f, 4.8f, 20.5f, 6.3f); lineTo(20.5f, 14.5f)
            quadTo(20.5f, 16f, 19f, 16f); lineTo(11f, 16f)
            lineTo(7f, 19.6f); lineTo(7f, 16f); lineTo(5f, 16f)
            quadTo(3.5f, 16f, 3.5f, 14.5f); lineTo(3.5f, 6.3f)
            quadTo(3.5f, 4.8f, 5f, 4.8f); close()
        }
    }
    val Profile: ImageVector by lazy {
        lineIcon("souq_profile") {
            moveTo(8.5f, 8.5f)
            arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 8.5f)
            arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 8.5f)
            moveTo(5f, 20f); quadTo(5f, 14.6f, 12f, 14.6f); quadTo(19f, 14.6f, 19f, 20f)
        }
    }
    val Search: ImageVector by lazy {
        lineIcon("souq_search") {
            moveTo(4.5f, 10.5f)
            arcTo(6f, 6f, 0f, true, true, 16.5f, 10.5f)
            arcTo(6f, 6f, 0f, true, true, 4.5f, 10.5f)
            moveTo(15f, 15f); lineTo(20f, 20f)
        }
    }
    val Bag: ImageVector by lazy {
        lineIcon("souq_bag") {
            moveTo(5.5f, 8f); lineTo(18.5f, 8f); lineTo(19.5f, 20f); lineTo(4.5f, 20f); close()
            moveTo(9f, 8f); lineTo(9f, 6.5f)
            arcTo(3f, 3f, 0f, false, true, 15f, 6.5f)
            lineTo(15f, 8f)
        }
    }
    val Heart: ImageVector by lazy { lineIcon("souq_heart") { heartShape() } }
    val HeartFilled: ImageVector by lazy { lineIcon("souq_heart_filled", filled = true) { heartShape() } }
    val Bookmark: ImageVector by lazy { lineIcon("souq_bookmark") { bookmarkShape() } }
    val BookmarkFilled: ImageVector by lazy { lineIcon("souq_bookmark_filled", filled = true) { bookmarkShape() } }
    val Share: ImageVector by lazy {
        lineIcon("souq_share") {
            moveTo(20.5f, 3.5f); lineTo(10.5f, 13.8f)
            moveTo(20.5f, 3.5f); lineTo(14.3f, 20.5f); lineTo(10.5f, 13.8f); lineTo(3.5f, 10f); close()
        }
    }
    val Flag: ImageVector by lazy {
        lineIcon("souq_flag") {
            moveTo(5.5f, 21f); lineTo(5.5f, 4f)
            moveTo(5.5f, 4.5f); lineTo(18.5f, 4.5f); lineTo(16f, 8.5f); lineTo(18.5f, 12.5f); lineTo(5.5f, 12.5f)
        }
    }
    val Plus: ImageVector by lazy {
        lineIcon("souq_plus") {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }
}
