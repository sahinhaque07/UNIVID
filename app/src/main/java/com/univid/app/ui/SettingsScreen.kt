package com.univid.app.ui

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.univid.app.R
import com.univid.app.data.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URL

// Lets the gear button on any page open Settings
val LocalOpenSettings = staticCompositionLocalOf<() -> Unit> { {} }

private const val REPO = "sahinhaque07/UNIVID"
private val Muted = Color(0xFFB8B5C4)
private val Accent = Color(0xFFA040F5)

private fun qualityName(height: Int) = if (height == 0) "Best" else "${height}p"

@Composable
fun SettingsScreen(busy: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<String?>(null) }
    var cache by remember { mutableLongStateOf(0L) }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf("") }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    LaunchedEffect(busy) { cache = withContext(Dispatchers.IO) { cacheSize(context) } }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun open(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure { toast("No app can open this") }
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0x333D2A8C), Color.Transparent), Offset(150f, 250f), 800f))
            .pointerInput(Unit) { detectTapGestures { } }
            // After the background, so the color also fills behind the system bars
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
            IconButton(onBack, Modifier.align(Alignment.CenterStart)) {
                Icon(painterResource(R.drawable.ic_back), "Back", Modifier.size(24.dp), tint = Color.White)
            }
            Text("Settings", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
        }
        Column(Modifier.weight(1f).elasticScroll().verticalScroll(rememberScrollState())) {
            Group("PREFERENCES") {
                SettingRow("video", "Download Quality", value = qualityName(AppSettings.quality)) { dialog = "quality" }
                Separator()
                WifiRow()
                Separator()
                SettingRow("palette", "Appearance", value = if (AppSettings.trueBlack) "Black" else "Dark") { dialog = "look" }
            }
            Group("STORAGE") {
                SettingRow("folder", "Storage Location") { dialog = "storage" }
                Separator()
                SettingRow("trash", "Clear Cache", value = sizeText(cache)) {
                    if (busy) toast("Wait for the download to finish")
                    else scope.launch {
                        cache = withContext(Dispatchers.IO) {
                            cacheFolders(context).forEach { folder -> folder.listFiles()?.forEach { it.deleteRecursively() } }
                            cacheSize(context)
                        }
                        toast("Cache cleared")
                    }
                }
            }
            Group("ABOUT & SUPPORT") {
                SettingRow("help", "Help & Feedback") {
                    open(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$REPO/issues")))
                }
                Separator()
                SettingRow("shield", "Privacy Policy") { dialog = "privacy" }
                Separator()
                SettingRow("file", "Terms of Service") { dialog = "terms" }
                Separator()
                SettingRow("update", "Check for Updates", value = if (checking) "Checking..." else "", spinning = checking) {
                    if (!checking) scope.launch {
                        checking = true
                        update = withContext(Dispatchers.IO) { checkUpdate(version) }
                        checking = false
                        dialog = "update"
                    }
                }
            }
            Text(
                "Version $version", Modifier.fillMaxWidth().padding(vertical = 24.dp),
                color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center
            )
        }
    }

    val close = { dialog = null }
    when (dialog) {
        "quality" -> Popup("Download Quality", close) {
            listOf(0, 2160, 1440, 1080, 720, 480, 360).forEach { height ->
                Option(qualityName(height), AppSettings.quality == height) {
                    AppSettings.chooseQuality(height)
                    close()
                }
            }
        }
        "look" -> Popup("Appearance", close) {
            listOf(false to "Dark", true to "Black").forEach { (black, name) ->
                Option(name, AppSettings.trueBlack == black) {
                    AppSettings.chooseTrueBlack(black)
                    close()
                }
            }
        }
        "storage" -> Popup("Storage Location", close) {
            Body("Your downloads are saved in Download/UNIVID on this phone.")
            TextButton({
                close()
                open(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            }) { Text("Open Downloads", color = Color(0xFFC9B8FF)) }
        }
        "privacy" -> Popup("Privacy Policy", close) {
            Body("UNIVID has no account. Your name, photo, settings and download history are saved on this phone.\n\n" +
                    "The app connects to the sites of the links you paste, and to GitHub for engine and update checks. " +
                    "Those services have their own privacy policies.")
        }
        "terms" -> Popup("Terms of Service", close) {
            Body("Download only content that you own or have permission to download, and follow the terms of the website you use.")
        }
        "update" -> Popup("Check for Updates", close) {
            Body(update)
            if ("available" in update) TextButton({
                close()
                open(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$REPO/releases/latest")))
            }) { Text("Get update", color = Color(0xFFC9B8FF)) }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(start = 17.dp, top = 26.dp, bottom = 12.dp), color = Muted, fontSize = 15.sp)
    Column(Modifier.fillMaxWidth().glassCard(), content = content)
}

@Composable
private fun Separator() = HorizontalDivider(color = Color(0x26FFFFFF))

// Slides in from the right, like the menu does from the left. Swipe right to close
@Composable
fun SlidingPanel(open: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    // 0 is off screen, 1 is fully open
    var progress by remember { mutableFloatStateOf(if (open) 1f else 0f) }
    var dragging by remember { mutableStateOf(false) }
    // Speed of the finger when it lets go, so the animation carries on from it
    var fling by remember { mutableFloatStateOf(0f) }
    val visible by remember { derivedStateOf { progress > 0f } }

    // The only place that animates. While no finger is dragging, the panel
    // always travels to fully open or fully closed, so it can't stop halfway
    LaunchedEffect(open, dragging) {
        if (dragging) return@LaunchedEffect
        val speed = fling
        fling = 0f
        animate(
            initialValue = progress,
            targetValue = if (open) 1f else 0f,
            initialVelocity = speed,
            animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, 0.001f)
        ) { value, _ -> progress = value.coerceIn(0f, 1f) }
    }
    if (!open && !visible) return
    BackHandler(open, onClose)
    // If the panel is removed in the middle of a drag, forget the drag
    DisposableEffect(Unit) { onDispose { dragging = false } }
    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = 0.5f * progress)) }
    ) {
        val width = constraints.maxWidth.toFloat()
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationX = (1f - progress) * width }
                .background(Background)
                // The panel follows the finger
                .draggable(
                    // Moves at once, with no coroutine that could run late
                    rememberDraggableState { delta ->
                        progress = (progress - delta / width).coerceIn(0f, 1f)
                    },
                    Orientation.Horizontal,
                    onDragStarted = { dragging = true },
                    onDragStopped = { velocity ->
                        // A quick flick decides, otherwise the halfway point does
                        val close = velocity > 1000f || (progress < 0.5f && velocity > -1000f)
                        fling = -velocity / width
                        if (close) onClose()
                        dragging = false
                    }
                )
                .pointerInput(Unit) { detectTapGestures { } }
        ) { content() }
    }
}

// Rows shrink a little while pressed
@Composable
private fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
private fun SettingRow(icon: String, label: String, value: String = "", spinning: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val turn = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (spinning) turn.animateTo(360f, infiniteRepeatable(tween(900, easing = LinearEasing)))
        else turn.snapTo(0f)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .clickable(source, LocalIndication.current, onClick = onClick)
            .pressScale(source).padding(horizontal = 19.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Glyph(icon, Modifier.graphicsLayer { rotationZ = turn.value })
        Spacer(Modifier.width(16.dp))
        Text(label, Modifier.weight(1f), color = Color.White, fontSize = 20.sp)
        AnimatedContent(value, transitionSpec = {
            (fadeIn() + slideInVertically { it / 2 }) togetherWith (fadeOut() + slideOutVertically { -it / 2 })
        }, label = "value") { Text(it, color = Muted, fontSize = 17.sp) }
        Spacer(Modifier.width(16.dp))
        Canvas(Modifier.size(8.dp, 14.dp)) {
            val line = 2.dp.toPx()
            drawLine(Muted, Offset.Zero, Offset(size.width, size.height / 2), line, StrokeCap.Round)
            drawLine(Muted, Offset(size.width, size.height / 2), Offset(0f, size.height), line, StrokeCap.Round)
        }
    }
}

@Composable
private fun WifiRow() {
    val on = AppSettings.wifiOnly
    val source = remember { MutableInteractionSource() }
    val track by animateColorAsState(if (on) Accent else Color(0xFF45464C), tween(250), label = "track")
    val shift by animateDpAsState(if (on) 24.dp else 0.dp, spring(0.65f, Spring.StiffnessMediumLow), label = "thumb")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 74.dp)
            .toggleable(on, source, LocalIndication.current, role = Role.Switch) { AppSettings.chooseWifiOnly(it) }
            .pressScale(source).padding(horizontal = 19.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Glyph("wifi")
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("Wi-Fi Only", color = Color.White, fontSize = 20.sp)
            Text("Download only on Wi-Fi", color = Muted, fontSize = 14.sp)
        }
        Box(Modifier.size(54.dp, 30.dp).clip(CircleShape).background(track).padding(3.dp)) {
            Box(Modifier.offset(x = shift).size(24.dp).background(Color.White, CircleShape))
        }
    }
}

@Composable
private fun Popup(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose) {
        val shown = remember { Animatable(0f) }
        LaunchedEffect(Unit) { shown.animateTo(1f, spring(0.75f, Spring.StiffnessMediumLow)) }
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    alpha = shown.value.coerceIn(0f, 1f)
                    scaleX = 0.9f + 0.1f * shown.value
                    scaleY = scaleX
                }
                .clip(shape).background(Color(0xFF26252F)).border(1.dp, Color(0x40FFFFFF), shape)
                .verticalScroll(rememberScrollState()).padding(22.dp)
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(12.dp))
            content()
            TextButton(onClose, Modifier.align(Alignment.End)) { Text("Close", color = Color.White) }
        }
    }
}

@Composable
private fun Body(text: String) = Text(text, color = Muted, fontSize = 15.sp)

@Composable
private fun Option(name: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected, null, colors = RadioButtonDefaults.colors(selectedColor = Accent))
        Spacer(Modifier.width(12.dp))
        Text(name, color = Color.White, fontSize = 17.sp)
    }
}

// Small white icons, drawn the same way as the ones on the menu page
@Composable
private fun Glyph(name: String, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val w = size.width
        val line = 2.dp.toPx()
        val cut = Color(0xFF1D1C24)
        fun at(x: Float, y: Float) = Offset(x * w, y * w)
        fun box(x: Float, y: Float, width: Float, height: Float, color: Color = Color.White) =
            drawRoundRect(color, at(x, y), Size(width * w, height * w), CornerRadius(w * 0.08f))
        fun stroke(x1: Float, y1: Float, x2: Float, y2: Float, color: Color = Color.White) =
            drawLine(color, at(x1, y1), at(x2, y2), line, StrokeCap.Round)
        fun shape(vararg p: Float, color: Color = Color.White) = drawPath(Path().apply {
            moveTo(p[0] * w, p[1] * w)
            for (i in 2 until p.size step 2) lineTo(p[i] * w, p[i + 1] * w)
            close()
        }, color)
        when (name) {
            "video" -> {
                box(0.22f, 0.05f, 0.73f, 0.73f)
                shape(0.48f, 0.23f, 0.76f, 0.41f, 0.48f, 0.6f, color = cut)
                stroke(0.07f, 0.24f, 0.07f, 0.93f)
                stroke(0.07f, 0.93f, 0.76f, 0.93f)
            }
            "wifi" -> {
                listOf(0.62f, 0.38f).forEach { r ->
                    drawArc(Color.White, 225f, 90f, false, at(0.5f - r, 0.82f - r), Size(2 * r * w, 2 * r * w),
                        style = Stroke(line, cap = StrokeCap.Round))
                }
                drawCircle(Color.White, w * 0.09f, at(0.5f, 0.8f))
            }
            "palette" -> {
                drawCircle(Color.White, w * 0.48f)
                listOf(0.27f to 0.5f, 0.38f to 0.27f, 0.63f to 0.27f, 0.75f to 0.48f).forEach { (x, y) ->
                    drawCircle(cut, w * 0.075f, at(x, y))
                }
                drawCircle(cut, w * 0.16f, at(0.72f, 0.77f))
            }
            "folder" -> {
                box(0.05f, 0.14f, 0.45f, 0.3f)
                box(0.05f, 0.27f, 0.9f, 0.6f)
            }
            "trash" -> {
                box(0.2f, 0.3f, 0.6f, 0.66f)
                box(0.08f, 0.13f, 0.84f, 0.12f)
                box(0.33f, 0.03f, 0.34f, 0.14f)
                stroke(0.39f, 0.44f, 0.39f, 0.8f, cut)
                stroke(0.61f, 0.44f, 0.61f, 0.8f, cut)
            }
            "help" -> {
                drawCircle(Color.White, w * 0.49f)
                drawArc(cut, 180f, 270f, false, at(0.35f, 0.22f), Size(w * 0.3f, w * 0.3f), style = Stroke(line))
                stroke(0.5f, 0.52f, 0.5f, 0.6f, cut)
                drawCircle(cut, w * 0.065f, at(0.5f, 0.76f))
            }
            "shield" -> shape(0.5f, 0.02f, 0.9f, 0.18f, 0.87f, 0.6f, 0.72f, 0.82f, 0.5f, 0.98f,
                0.28f, 0.82f, 0.13f, 0.6f, 0.1f, 0.18f)
            "file" -> {
                shape(0.15f, 0.03f, 0.6f, 0.03f, 0.85f, 0.28f, 0.85f, 0.97f, 0.15f, 0.97f)
                stroke(0.32f, 0.52f, 0.68f, 0.52f, cut)
                stroke(0.32f, 0.73f, 0.68f, 0.73f, cut)
            }
            else -> {
                listOf(20f, 200f).forEach { start ->
                    drawArc(Color.White, start, 130f, false, at(0.13f, 0.13f), Size(w * 0.74f, w * 0.74f),
                        style = Stroke(line, cap = StrokeCap.Round))
                }
                shape(0.98f, 0.12f, 0.95f, 0.45f, 0.66f, 0.34f)
                shape(0.02f, 0.88f, 0.05f, 0.55f, 0.34f, 0.66f)
            }
        }
    }
}

private fun cacheFolders(context: Context): List<File> = listOfNotNull(context.cacheDir, context.externalCacheDir)

private fun cacheSize(context: Context) =
    cacheFolders(context).sumOf { folder -> folder.walkBottomUp().filter { it.isFile }.sumOf { it.length() } }

private fun sizeText(bytes: Long) =
    if (bytes < 1_048_576) "${bytes / 1024} KB" else "${bytes / 1_048_576} MB"

private fun checkUpdate(current: String): String = try {
    val link = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
    link.connectTimeout = 8000
    link.readTimeout = 8000
    val latest = JSONObject(link.inputStream.bufferedReader().use { it.readText() })
        .getString("tag_name").removePrefix("v")
    fun parts(v: String) = v.split(".").map { it.toIntOrNull() ?: 0 }
    val new = parts(latest)
    val old = parts(current)
    val difference = (0 until maxOf(new.size, old.size))
        .map { (new.getOrNull(it) ?: 0) - (old.getOrNull(it) ?: 0) }
        .firstOrNull { it != 0 } ?: 0
    if (difference > 0) "Version $latest is available." else "You have the latest version."
} catch (e: FileNotFoundException) {
    "No releases have been published yet."
} catch (e: Exception) {
    "Couldn't check. Look at your connection and try again."
}