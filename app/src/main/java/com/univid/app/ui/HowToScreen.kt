package com.univid.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.univid.app.R

private val steps = listOf(
    "Copy Link" to "Copy a video, audio or playlist URL from your browser or app.",
    "Paste & Search" to "Paste the link into the UNIVID home search bar and tap search.",
    "Choose Format" to "Pick video resolution, audio bitrate or optional time range trim.",
    "Save & Track" to "Tap Download and monitor progress in the Downloads tab."
)

// UNIVID 2B, shown at full size even though the rest of the app is scaled down
@Composable
fun HowToScreen(onBack: () -> Unit) {
    val normal = Density(
        LocalContext.current.resources.displayMetrics.density,
        LocalDensity.current.fontScale
    )
    CompositionLocalProvider(LocalDensity provides normal) {
        HowToContent(onBack)
    }
}

@Composable
private fun HowToContent(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TopBar("How to Download", R.drawable.ic_back, onBack)
        Column(
            Modifier.fillMaxSize().elasticScroll().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(13.dp))
            steps.forEachIndexed { index, (title, body) -> StepCard(index + 1, title, body) }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun StepCard(number: Int, title: String, body: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 93.dp).glassCard().padding(start = 13.dp, top = 14.dp, end = 14.dp, bottom = 12.dp)) {
        Box(
            Modifier.size(35.dp)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0x667C4DFF), Color.Transparent), radius = size.width * 0.8f),
                        radius = size.width * 0.8f
                    )
                }
                .background(Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFFC44DF5))), CircleShape),
            contentAlignment = Alignment.Center
        ) { Text("$number", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.padding(top = 2.dp)) {
            Text(title, color = Color.White, fontSize = 18.sp)
            Spacer(Modifier.height(4.dp))
            Text(body, color = Color.White, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Light)
        }
    }
}