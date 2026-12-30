package com.univid.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

private val Panel = Color(0xFF1B1628)
private val Edge = Color(0x40FFFFFF)
private val Accent = Color(0xFF8F55F8)
private val ButtonColor = Color(0xFF6434E9)
private val Soft = Color(0xFFA8A2B8)

private fun short(total: Int) =
    if (total >= 3600) "%d:%02d:%02d".format(total / 3600, total / 60 % 60, total % 60)
    else "%d:%02d".format(total / 60, total % 60)

// The popup for choosing a start or end time. length is 0 when the site doesn't report it
@Composable
fun TimeDialog(title: String, initial: Int, length: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) {
    // Reset goes back to the original time: zero for Start, the full length for End
    val original = if ("End" in title) length.coerceAtLeast(0) else 0
    val max = if (length > 0) length else 86_399
    val hours = max >= 3600
    var time by remember { mutableIntStateOf(initial.coerceIn(0, max)) }

    // Changes one part (hours, minutes or seconds), wrapping around inside the video's length
    fun change(unit: Int, steps: Int) {
        val part = if (unit == 3600) time / 3600 else time / unit % 60
        val rest = time - part * unit
        val room = (max - rest) / unit
        val count = (if (unit == 3600) room else minOf(room, 59)) + 1
        time = rest + Math.floorMod(part + steps, count) * unit
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(272.dp).clip(RoundedCornerShape(16.dp)).background(Panel)
                .border(1.dp, Edge, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text(if (hours) "HH : MM : SS" else "MM : SS", color = Soft, fontSize = 16.sp)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hours) {
                    Part(time / 3600, "hr") { change(3600, it) }
                    Colon()
                }
                Part(time / 60 % 60, "min") { change(60, it) }
                Colon()
                Part(time % 60, "sec") { change(1, it) }
            }
            Spacer(Modifier.height(14.dp))
            TimeSlider(time.toFloat() / max) { time = (it * max).toInt() }
            Row(Modifier.fillMaxWidth()) {
                Text("0:00", Modifier.weight(1f), color = Soft, fontSize = 14.sp)
                Text(if (length > 0) short(length) else "", color = Soft, fontSize = 14.sp)
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("+10s") { time = (time + 10).coerceAtMost(max) }
                Chip("+30s") { time = (time + 30).coerceAtMost(max) }
                Chip("Reset") { time = original }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Button("Cancel", Color.Transparent, Edge, Modifier.weight(1f), onDismiss)
                Button("Set Time", ButtonColor, ButtonColor, Modifier.weight(1.2f)) { onSet(time) }
            }
        }
    }
}

@Composable
private fun Colon() = Text(":", Modifier.padding(horizontal = 8.dp), color = Color.White, fontSize = 32.sp)

// Tap an arrow to add or take away one, or swipe the number up and down
@Composable
private fun Part(value: Int, label: String, onStep: (Int) -> Unit) {
    val step by rememberUpdatedState(onStep)
    Column(
        Modifier.width(56.dp).pointerInput(Unit) {
            var moved = 0f
            val size = 18.dp.toPx()
            detectVerticalDragGestures(onDragStart = { moved = 0f }) { change, amount ->
                change.consume()
                moved -= amount
                val steps = (moved / size).toInt()
                if (steps != 0) {
                    moved -= steps * size
                    step(steps)
                }
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Arrow(up = true, "Add one $label") { step(1) }
        Text("%02d".format(value), color = Color.White, fontSize = 34.sp)
        Arrow(up = false, "Take away one $label") { step(-1) }
        Text(label, color = Soft, fontSize = 14.sp)
    }
}

@Composable
private fun Arrow(up: Boolean, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp, 28.dp).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(14.dp, 7.dp)) {
            val line = 2.dp.toPx()
            val tip = Offset(size.width / 2, if (up) 0f else size.height)
            val base = if (up) size.height else 0f
            drawLine(Soft, Offset(0f, base), tip, line, StrokeCap.Round)
            drawLine(Soft, tip, Offset(size.width, base), line, StrokeCap.Round)
        }
    }
}

@Composable
private fun TimeSlider(fraction: Float, onChange: (Float) -> Unit) {
    val move by rememberUpdatedState(onChange)
    Canvas(
        Modifier.fillMaxWidth().height(32.dp)
            .pointerInput(Unit) {
                detectTapGestures { move((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    move((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        val radius = 11.dp.toPx()
        val y = size.height / 2
        val x = radius + (size.width - radius * 2) * fraction
        val line = 9.dp.toPx()
        drawLine(Color(0x26FFFFFF), Offset(line / 2, y), Offset(size.width - line / 2, y), line, StrokeCap.Round)
        drawLine(Accent, Offset(line / 2, y), Offset(x, y), line, StrokeCap.Round)
        drawCircle(Color(0x408F55F8), radius * 1.4f, Offset(x, y))
        drawCircle(Accent, radius, Offset(x, y))
    }
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.height(32.dp).clip(CircleShape).border(1.dp, Edge, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 15.sp) }
}

@Composable
private fun Button(text: String, fill: Color, edge: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(10.dp)).background(fill)
            .border(1.dp, edge, RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
}