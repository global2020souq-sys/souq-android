package com.globalsouq.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private val DEG = (PI / 180.0).toFloat()

private class P3(val x: Float, val y: Float, val z: Float)

/** A point of the unit sphere seen by a camera slightly above the equator (z > 0 faces the viewer). */
private fun spherePoint(latDeg: Float, lonDeg: Float, tilt: Float): P3 {
    val lat = latDeg * DEG
    val lon = lonDeg * DEG
    val x = cos(lat) * sin(lon)
    val y = sin(lat)
    val z = cos(lat) * cos(lon)
    return P3(x, y * cos(tilt) - z * sin(tilt), y * sin(tilt) + z * cos(tilt))
}

private val continentShapes: List<List<Pair<Float, Float>>> = listOf(
    listOf(70f to -160f, 72f to -95f, 60f to -65f, 45f to -60f, 30f to -82f, 18f to -90f, 8f to -80f, 18f to -105f, 32f to -117f, 48f to -125f, 60f to -145f),
    listOf(10f to -75f, 8f to -60f, -5f to -35f, -23f to -42f, -40f to -62f, -55f to -70f, -40f to -74f, -18f to -70f, -5f to -81f),
    listOf(60f to -10f, 70f to 25f, 60f to 40f, 40f to 40f, 30f to 32f, 12f to 43f, -5f to 40f, -25f to 33f, -35f to 20f, -20f to 12f, 5f to 8f, 5f to -10f, 20f to -17f, 35f to -8f, 45f to -5f),
    listOf(70f to 70f, 72f to 130f, 60f to 160f, 45f to 140f, 35f to 125f, 22f to 115f, 8f to 105f, 10f to 78f, 25f to 62f, 38f to 48f, 50f to 55f, 60f to 60f),
    listOf(-12f to 130f, -12f to 142f, -25f to 153f, -38f to 146f, -35f to 117f, -22f to 114f)
)

/**
 * GLOBAL SOUQ 3D logo: a lit, rotating globe with a golden orbit ring that passes in front of
 * and behind the sphere. Drawn with Canvas only (no image assets), so it stays sharp at any size.
 */
@Composable
internal fun SouqLogo3D(modifier: Modifier = Modifier, animated: Boolean = true, showTile: Boolean = false) {
    val rotation: Float = if (animated) {
        val transition = rememberInfiniteTransition(label = "souq-logo-3d")
        val spin by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(animation = tween(durationMillis = 24000, easing = LinearEasing)),
            label = "souq-logo-spin"
        )
        spin
    } else 24f

    Canvas(modifier) {
        val s = min(size.width, size.height)
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = s * 0.31f
        val tilt = 0.38f
        val goldLight = Color(0xFFFFD98A)
        val gold = Color(0xFFE3A63A)
        val goldDark = Color(0xFF9A6A1F)

        if (showTile) {
            val corner = s * 0.22f
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFF1D4A40), Color(0xFF071D18)), start = Offset(0f, 0f), end = Offset(size.width, size.height)),
                cornerRadius = CornerRadius(corner, corner)
            )
            drawRoundRect(color = Color.White.copy(alpha = 0.10f), cornerRadius = CornerRadius(corner, corner), style = Stroke(width = s * 0.012f))
        }

        // ground shadow
        drawOval(
            brush = Brush.radialGradient(listOf(Color(0x66000000), Color.Transparent), center = Offset(cx, cy + r * 1.38f), radius = r * 1.1f),
            topLeft = Offset(cx - r * 1.1f, cy + r * 1.2f),
            size = Size(r * 2.2f, r * 0.38f)
        )

        fun ringPoint(t: Float): P3 {
            val rr = r * 1.34f
            val x0 = rr * cos(t)
            val z0 = rr * sin(t)
            val beta = -0.40f
            val x1 = x0 * cos(beta)
            val y1 = x0 * sin(beta)
            return P3(x1, y1 * cos(tilt) - z0 * sin(tilt), y1 * sin(tilt) + z0 * cos(tilt))
        }

        fun ringPath(front: Boolean): Path {
            val path = Path()
            var started = false
            for (i in 0..140) {
                val p = ringPoint(2f * PI.toFloat() * i / 140f)
                if ((p.z >= 0f) == front) {
                    val px = cx + p.x
                    val py = cy - p.y
                    if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py)
                } else started = false
            }
            return path
        }

        fun visiblePath(points: List<P3>): Path {
            val path = Path()
            var started = false
            for (p in points) {
                if (p.z > 0f) {
                    val px = cx + p.x * r
                    val py = cy - p.y * r
                    if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py)
                } else started = false
            }
            return path
        }

        val ringStroke = Stroke(width = s * 0.036f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val ringUnder = Stroke(width = s * 0.052f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // back half of the ring (sphere will cover part of it)
        drawPath(ringPath(false), color = goldDark.copy(alpha = 0.75f), style = ringStroke)

        // sphere body, lit from the top-left
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color(0xFFFFF0C2), 0.28f to Color(0xFFF2C14E), 0.62f to Color(0xFFD9A441), 1f to Color(0xFF6E4A0E),
                center = Offset(cx - r * 0.35f, cy - r * 0.40f),
                radius = r * 1.55f
            ),
            radius = r,
            center = Offset(cx, cy)
        )

        val spherePath = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
        clipPath(spherePath) {
            // continents (rotate with the globe)
            for (shape in continentShapes) {
                val pts = shape.map { (lat, lon) -> spherePoint(lat, lon + rotation, tilt) }
                if (pts.none { it.z > 0f }) continue
                val path = Path()
                var first = true
                for (p in pts) {
                    var px = p.x
                    var py = p.y
                    if (p.z < 0f) {
                        val h = hypot(px, py).coerceAtLeast(0.0001f)
                        px /= h
                        py /= h
                    }
                    val sx = cx + px * r
                    val sy = cy - py * r
                    if (first) { path.moveTo(sx, sy); first = false } else path.lineTo(sx, sy)
                }
                path.close()
                drawPath(path, color = Color(0xFFF7E6C8).copy(alpha = 0.82f))
            }
            // meridians and parallels
            val gridColor = Color.White.copy(alpha = 0.16f)
            val gridStroke = Stroke(width = s * 0.006f, cap = StrokeCap.Round)
            for (i in 0 until 6) {
                val lon = rotation + i * 30f
                drawPath(visiblePath((-90..90 step 6).map { spherePoint(it.toFloat(), lon, tilt) }), color = gridColor, style = gridStroke)
            }
            for (lat in listOf(-60f, -30f, 0f, 30f, 60f)) {
                drawPath(visiblePath((0..360 step 6).map { spherePoint(lat, it.toFloat() + rotation, tilt) }), color = gridColor, style = gridStroke)
            }
            // limb darkening toward the bottom-right
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.Transparent, 0.7f to Color.Transparent, 1f to Color(0x66000000),
                    center = Offset(cx - r * 0.25f, cy - r * 0.30f),
                    radius = r * 1.4f
                ),
                radius = r,
                center = Offset(cx, cy)
            )
        }

        // specular highlight + rim light
        drawCircle(
            brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.75f), Color.Transparent), center = Offset(cx - r * 0.38f, cy - r * 0.45f), radius = r * 0.42f),
            radius = r * 0.42f,
            center = Offset(cx - r * 0.38f, cy - r * 0.45f)
        )
        drawCircle(color = Color.White.copy(alpha = 0.10f), radius = r, center = Offset(cx, cy), style = Stroke(width = s * 0.008f))

        // front half of the ring: dark under-stroke for thickness, bright gold on top
        val front = ringPath(true)
        drawPath(front, color = goldDark, style = ringUnder)
        drawPath(front, brush = Brush.linearGradient(listOf(goldLight, gold, goldDark), start = Offset(cx - r * 1.3f, cy), end = Offset(cx + r * 1.3f, cy + r * 0.6f)), style = ringStroke)

        // small spark travelling along the orbit
        val spark = ringPoint(rotation * 2f * DEG)
        if (spark.z >= 0f) {
            val sc = Offset(cx + spark.x, cy - spark.y)
            drawCircle(brush = Brush.radialGradient(listOf(Color.White, goldLight.copy(alpha = 0.6f), Color.Transparent), center = sc, radius = s * 0.06f), radius = s * 0.06f, center = sc)
        }
    }
}
