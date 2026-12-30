package com.univid.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// ---- Change these to control the effect ----
// How far the page follows your finger: 0f = not at all, 1f = fully
private const val STRENGTH = 0.2f
// The farthest the page can stretch, in dp
private const val MAX_PULL = 45
// Bounce after a fast swipe reaches the end: 0f = no bounce
private const val BOUNCE = 0.06f
// How quickly it springs back: a bigger number is faster
private const val RETURN_SPEED = Spring.StiffnessMediumLow

// Swiping up or down past the end pulls the page a little, then it springs back.
// Works on short pages too. Put it BEFORE verticalScroll in the modifier chain
@Composable
fun Modifier.elasticScroll(): Modifier {
    val limit = with(LocalDensity.current) { MAX_PULL.dp.toPx() }
    var pull by remember { mutableFloatStateOf(0f) }
    val connection = remember(limit) {
        object : NestedScrollConnection {
            // Swiping back first returns the page to its place, then scrolls
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || pull * available.y >= 0f) return Offset.Zero
                val before = pull
                pull = if (abs(available.y) >= abs(before)) 0f else before + available.y
                return Offset(0f, pull - before)
            }

            // Whatever the list could not scroll becomes the pull, harder the further it goes
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                val resistance = STRENGTH * (1f - abs(pull) / limit)
                pull = (pull + available.y * resistance).coerceIn(-limit, limit)
                return Offset(0f, available.y)
            }

            private suspend fun settle(speed: Float) = animate(
                initialValue = pull,
                targetValue = 0f,
                initialVelocity = speed,
                animationSpec = spring(Spring.DampingRatioNoBouncy, RETURN_SPEED)
            ) { value, _ -> pull = value.coerceIn(-limit, limit) }

            // The finger lifted while the page was pulled
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull == 0f) return Velocity.Zero
                settle(available.y * BOUNCE)
                return available
            }

            // A fast scroll reached the end: give a small bounce
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y != 0f || pull != 0f) settle(available.y * BOUNCE)
                return available
            }
        }
    }
    return nestedScroll(connection)
        // Catches swipes on pages that have nothing to scroll
        .scrollable(rememberScrollableState { 0f }, Orientation.Vertical)
        // Clip top and bottom only, so glows at the sides are not cut off
        .drawWithContent {
            clipRect(left = -size.width, right = size.width * 2) { this@drawWithContent.drawContent() }
        }
        .graphicsLayer { translationY = pull }
}