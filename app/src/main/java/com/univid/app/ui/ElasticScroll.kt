package com.univid.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// Swiping up or down past the end pulls the page a little, then it springs back.
// Works on short pages too. Put it BEFORE verticalScroll in the modifier chain
@Composable
fun Modifier.elasticScroll(): Modifier {
    val limit = with(LocalDensity.current) { 120.dp.toPx() }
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
                val resistance = 0.45f * (1f - abs(pull) / limit)
                pull = (pull + available.y * resistance).coerceIn(-limit, limit)
                return Offset(0f, available.y)
            }

            private suspend fun settle(speed: Float) = animate(
                initialValue = pull,
                targetValue = 0f,
                initialVelocity = speed,
                animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
            ) { value, _ -> pull = value.coerceIn(-limit, limit) }

            // The finger lifted while the page was pulled
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull == 0f) return Velocity.Zero
                settle(available.y * 0.3f)
                return available
            }

            // A fast scroll reached the end: give a small bounce
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y != 0f || pull != 0f) settle(available.y * 0.15f)
                return available
            }
        }
    }
    return nestedScroll(connection)
        // Catches swipes on pages that have nothing to scroll
        .scrollable(rememberScrollableState { 0f }, Orientation.Vertical)
        .clipToBounds()
        .graphicsLayer { translationY = pull }
}