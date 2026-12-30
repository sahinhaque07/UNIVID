package com.univid.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// A grey shape that gently fades in and out while something loads
@Composable
fun Bone(modifier: Modifier, corner: Dp = 8.dp) {
    val alpha = rememberInfiniteTransition(label = "loading").animateFloat(
        0.08f, 0.2f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha"
    )
    // Read while drawing, so the screen isn't rebuilt on every frame
    Box(modifier.graphicsLayer { this.alpha = alpha.value }.background(Color.White, RoundedCornerShape(corner)))
}

@Composable
private fun Line(width: Float, height: Dp = 16.dp) = Bone(Modifier.fillMaxWidth(width).height(height))

// Thumbnail on the left, title and details on the right
@Composable
private fun MediaCard() {
    Row(Modifier.fillMaxWidth().height(128.dp).glassCard().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Bone(Modifier.size(140.dp, 80.dp), 10.dp)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Line(1f)
            Line(0.7f)
            Line(0.5f, 12.dp)
        }
    }
}

// Video and audio download pages
@Composable
fun QualitySkeleton(choices: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(15.dp))
        MediaCard()
        Spacer(Modifier.height(18.dp))
        Line(0.6f, 22.dp)
        Line(0.3f, 14.dp)
        Column(Modifier.fillMaxWidth().glassCard().padding(18.dp), verticalArrangement = Arrangement.spacedBy(26.dp)) {
            repeat(choices) { Line(0.75f, 18.dp) }
        }
    }
}

// Capture page: card, timestamp box and the three formats
@Composable
fun CaptureSkeleton() {
    Column {
        Spacer(Modifier.height(24.dp))
        MediaCard()
        Spacer(Modifier.height(30.dp))
        Line(0.45f, 20.dp)
        Spacer(Modifier.height(14.dp))
        Bone(Modifier.fillMaxWidth().height(96.dp), 15.dp)
        Spacer(Modifier.height(30.dp))
        Line(0.4f, 20.dp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) { Bone(Modifier.weight(1f).height(48.dp), 10.dp) }
        }
    }
}

// Playlist page: large thumbnail, title and the two counts
@Composable
fun PlaylistSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.fillMaxWidth().glassCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Bone(Modifier.fillMaxWidth().aspectRatio(16f / 9f), 10.dp)
            Line(0.8f, 18.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(2) { Bone(Modifier.weight(1f).height(96.dp), 15.dp) }
        }
    }
}