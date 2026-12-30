package com.univid.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.univid.app.R
import com.univid.app.data.AppSettings
import com.univid.app.domain.*
import com.univid.app.download.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.ui.geometry.Offset
import java.net.URL

@Composable
fun SplashScreen() {
    Column(
        Modifier.fillMaxSize().background(Background),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(R.drawable.univid_logo), "UNIVID", Modifier.size(84.dp))
        Spacer(Modifier.height(24.dp))
        Text("UNIVID", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun TopBar(title: String, left: Int, onLeft: () -> Unit, extra: (() -> Unit)? = null) {
    val openSettings = LocalOpenSettings.current
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onLeft) { Icon(painterResource(left), null, Modifier.size(24.dp), tint = Color.White) }
        Text(title, Modifier.weight(1f), color = Color.White, fontSize = 24.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        extra?.let {
            IconButton(onClick = it) { Icon(painterResource(R.drawable.ic_share), "Share", Modifier.size(23.dp), tint = Color.White) }
        }
        IconButton(onClick = openSettings) { Icon(painterResource(R.drawable.ic_settings), "Settings", Modifier.size(25.dp), tint = Color.White) }
    }
}

@Composable
fun HomeScreen(state: UiState, vm: HomeViewModel, onMenu: () -> Unit, onGuide: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    fun soon() = Toast.makeText(context, "Coming soon", Toast.LENGTH_SHORT).show()

    Column(
        Modifier.fillMaxSize()
            // Tapping an empty area leaves the link box
            .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TopBar("UNIVID", R.drawable.ic_menu, {
            focus.clearFocus()
            onMenu()
        })
        Column(
            Modifier.weight(1f).elasticScroll().verticalScroll(rememberScrollState()).padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LinkField(state.url, vm::onUrl, vm::reset)
            PrimaryButton(if (state.loading) "Searching..." else "Search", vm::search)
            Row(
                Modifier.fillMaxWidth().height(108.dp).glassCard().clickable(onClick = onGuide).padding(30.dp, 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("How to download ?", color = Color.White, fontSize = 20.sp)
                    Text("Read the quick guide", color = Color.White, fontSize = 18.sp)
                }
                Icon(painterResource(R.drawable.ic_arrow), null, Modifier.size(20.dp), tint = Color.White)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Tile("VIDEO", R.drawable.ic_video, state.mode == Mode.VIDEO) { vm.select(Mode.VIDEO) }
                Tile("AUDIO", R.drawable.ic_audio, state.mode == Mode.AUDIO) { vm.select(Mode.AUDIO) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Tile("Playlist to PDF", R.drawable.ic_playlist_pdf, state.mode == Mode.PLAYLIST) { vm.select(Mode.PLAYLIST) }
                Tile("CAPTURE", R.drawable.ic_capture, state.mode == Mode.CAPTURE) { vm.select(Mode.CAPTURE) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RowScope.Tile(label: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) Modifier.border(1.5.dp, SelectionBrush, RoundedCornerShape(15.dp)) else Modifier
    Box(Modifier.weight(1f).height(130.dp).glassCard().then(border).clickable(onClick = onClick)) {
        if (selected) SelectionDot(Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 17.dp))
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(painterResource(icon), null, Modifier.size(52.dp))
            Spacer(Modifier.height(8.dp))
            Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SelectionDot(modifier: Modifier) {
    Box(
        modifier.size(20.dp)
            .drawBehind {
                // Soft glow around the dot
                drawCircle(
                    Brush.radialGradient(listOf(Color(0x807C4DFF), Color.Transparent), radius = size.width),
                    radius = size.width
                )
            }
            .background(SelectionBrush, CircleShape)
    )
}

// Middle of the dot gradient
private val DotColor = Color(0xFFA04DFA)

private val SelectionBrush = Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFFC44DF5)))

private class Choice(val id: String, val text: String)

private fun megabytes(bytes: Long) = if (bytes > 0) " - %.1f MB".format(bytes / 1048576.0) else ""

@Composable
private fun ChoiceCard(choices: List<Choice>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(true) }
    val shown = if (expanded) choices else choices.filter { it.id == selected }
    Column(
        Modifier.fillMaxWidth().animateContentSize(tween(250)).glassCard().padding(horizontal = 17.dp, vertical = 4.dp)
    ) {
        shown.forEachIndexed { index, choice ->
            val on = choice.id == selected
            Row(
                Modifier.fillMaxWidth().height(62.dp)
                    .clickable { if (on) expanded = !expanded else onSelect(choice.id) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    if (on) {
                        SelectionDot(Modifier)
                        Tick()
                    }
                }
                Spacer(Modifier.width(9.dp))
                Text(choice.text, Modifier.weight(1f), color = Color.White, fontSize = 18.sp)
                if (on) Chevron(expanded)
            }
            if (index < shown.lastIndex) HorizontalDivider(color = Color(0xB3FFFFFF))
        }
    }
}

@Composable
private fun Tick() {
    Canvas(Modifier.size(11.dp, 8.dp)) {
        val path = Path().apply {
            moveTo(0f, size.height * 0.5f)
            lineTo(size.width * 0.36f, size.height)
            lineTo(size.width, 0f)
        }
        drawPath(path, Color.White, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun Chevron(up: Boolean) {
    Canvas(Modifier.size(15.dp, 9.dp)) {
        val tip = if (up) 0f else size.height
        val base = if (up) size.height else 0f
        val path = Path().apply {
            moveTo(0f, base)
            lineTo(size.width / 2, tip)
            lineTo(size.width, base)
        }
        drawPath(path, Color.White, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun toSeconds(time: String) = time.split(":").fold(0) { total, part -> total * 60 + (part.toIntOrNull() ?: 0) }

private fun clock(total: Int) =
    if (total >= 3600) "%d:%02d:%02d".format(total / 3600, total / 60 % 60, total % 60)
    else "%02d:%02d".format(total / 60, total % 60)

@Composable
private fun TimeWheels(
    name: String, initial: Int, length: Int,
    enabled: Boolean, modifier: Modifier, onChange: (Int) -> Unit
) {
    // The wheels stop at 0 and at the video's length (0 means unknown)
    val max = if (length > 0) length else 86_399
    val lastHour = max / 3600
    val hours = rememberPagerState(initialPage = initial / 3600) { lastHour + 1 }
    val minutes = rememberPagerState(initialPage = initial / 60 % 60) {
        if (hours.currentPage >= lastHour) max / 60 % 60 + 1 else 60
    }
    val seconds = rememberPagerState(initialPage = initial % 60) {
        if (hours.currentPage >= lastHour && minutes.currentPage >= max / 60 % 60) max % 60 + 1 else 60
    }

    val total = (hours.currentPage * 3600 + minutes.currentPage * 60 + seconds.currentPage).coerceAtMost(max)
    LaunchedEffect(total) { onChange(total) }

    Row(
        modifier.height(46.dp).border(1.dp, Color.White, RoundedCornerShape(10.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$name - ", color = Color.White, fontSize = 16.sp)
        if (lastHour > 0) {
            Wheel(hours, enabled)
            Text(":", color = Color.White, fontSize = 16.sp)
        }
        Wheel(minutes, enabled)
        Text(":", color = Color.White, fontSize = 16.sp)
        Wheel(seconds, enabled)
    }
}

// One number is visible at a time: swipe up or down on it to change it
@Composable
private fun Wheel(state: PagerState, enabled: Boolean) {
    VerticalPager(
        state = state,
        userScrollEnabled = enabled,
        modifier = Modifier.width(24.dp).height(44.dp),
        flingBehavior = PagerDefaults.flingBehavior(state, pagerSnapDistance = PagerSnapDistance.atMost(30))
    ) { page ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("%02d".format(page), color = Color.White, fontSize = 16.sp)
        }
    }
}

// The 36 x 20 switch: purple thumb when on (UNIVID 3), grey thumb when off (UNIVID 4)
@Composable
private fun RangeToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (on) 19.dp else 3.dp, label = "thumb")
    val thumb = if (on) SelectionBrush else Brush.linearGradient(listOf(Color(0xFF9D9DA3), Color(0xFF9D9DA3)))
    Box(
        Modifier.size(36.dp, 20.dp)
            .background(if (on) Color(0x1FFFFFFF) else Color(0x0DFFFFFF), CircleShape)
            .border(1.dp, if (on) Color(0x40B9A6FF) else Color(0x80FFFFFF), CircleShape)
            .clickable(interactionSource = null, indication = null) { onChange(!on) }
    ) {
        Box(Modifier.offset(x = x, y = 3.dp).size(14.dp).background(thumb, CircleShape))
    }
}

private fun label(height: Int) = when {
    height >= 2160 -> " (4K)"
    height >= 1440 -> " (2K)"
    height >= 1080 -> " (Full HD)"
    height >= 720 -> " (HD)"
    else -> ""
}

@Composable
private fun LinkField(url: String, onChange: (String) -> Unit, onClear: () -> Unit) {
    val focus = LocalFocusManager.current
    // The state-based text box scrolls by itself when the cursor handle is dragged to an edge
    val field = rememberTextFieldState(url)
    val scroll = rememberScrollState()
    var focused by remember { mutableStateOf(false) }
    val currentUrl by rememberUpdatedState(url)
    val send by rememberUpdatedState(onChange)
    val style = TextStyle(color = Color.White, fontSize = 16.sp)

    // Typing or pasting updates the link
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { if (it != currentUrl) send(it) }
    }
    // A link set from outside (shared to the app, or cleared) updates the box
    LaunchedEffect(url) {
        if ((!focused || url.isEmpty()) && url != field.text.toString()) {
            field.edit {
                replace(0, length, url)
                selection = TextRange(0)
            }
        }
    }
    // After editing, show the link from its beginning
    LaunchedEffect(focused) {
        if (!focused) {
            field.edit { selection = TextRange(0) }
            scroll.scrollTo(0)
        }
    }

    Row(
        Modifier.fillMaxWidth().height(77.dp)
            .then(if (focused) Modifier.selectedGlow() else Modifier)
            .glassCard()
            .then(if (focused) Modifier.border(1.5.dp, SelectionBrush, RoundedCornerShape(15.dp)) else Modifier)
            .padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (url.isEmpty()) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), tint = Color.White)
            Spacer(Modifier.width(15.dp))
        }
        // While not typing, the end of the link fades out
        val fade = if (!focused && url.isNotEmpty()) Modifier.fadeEnd() else Modifier
        Box(Modifier.weight(1f).then(fade), contentAlignment = Alignment.CenterStart) {
            // Cursor, drag handle and highlight use the color of the Video dot
            val selectionColors = TextSelectionColors(handleColor = DotColor, backgroundColor = DotColor.copy(alpha = 0.4f))
            CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                BasicTextField(
                    state = field,
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                    textStyle = style,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    scrollState = scroll,
                    cursorBrush = SolidColor(DotColor),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { focus.clearFocus() }
                )
            }
            if (url.isEmpty()) Text("Paste audio or video link here...", color = Color(0xB3FFFFFF), fontSize = 16.sp)
        }
        if (url.isNotEmpty()) IconButton(onClick = {
            focus.clearFocus()
            onClear()
        }) {
            Canvas(Modifier.size(14.dp)) {
                val line = 1.8.dp.toPx()
                drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), line, StrokeCap.Round)
                drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), line, StrokeCap.Round)
            }
        }
    }
}

// A soft purple halo just outside the box (UNIVID 2A)
private fun Modifier.selectedGlow() = drawBehind {
    for (ring in 1..6) {
        val out = ring.dp.toPx()
        drawRoundRect(
            color = Color(0x039B51F5),
            topLeft = Offset(-out, -out),
            size = Size(size.width + out * 2, size.height + out * 2),
            cornerRadius = CornerRadius(15.dp.toPx() + out),
            style = Stroke(2.dp.toPx())
        )
    }
}

private fun Modifier.fadeEnd() = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.horizontalGradient(0.75f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn
        )
    }

@Composable
fun DownloadScreen(info: MediaInfo, state: UiState, vm: HomeViewModel) {
    val context = LocalContext.current
    // Start on the quality chosen in Settings, or the closest one below it
    var height by remember(info) {
        val wanted = AppSettings.quality
        val match = info.qualities.firstOrNull { wanted == 0 || it.height <= wanted } ?: info.qualities.lastOrNull()
        mutableIntStateOf(match?.height ?: 0)
    }
    var audioFormat by remember(info) { mutableStateOf("mp3") }
    var start by remember(info) { mutableStateOf("") }
    var end by remember(info) { mutableStateOf("") }
    var useRange by remember(info) { mutableStateOf(false) }
    val thumbnail by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, info.thumbnail) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                URL(info.thumbnail).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TopBar(if (state.audioOnly) "Download Audio" else "Download Video", R.drawable.ic_back, vm::back) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, state.url)
            context.startActivity(Intent.createChooser(send, "Share link"))
        }
        val download = state.download
        val running = download as? DownloadStatus.Running ?: (download as? DownloadStatus.Paused)?.last
        val paused = download is DownloadStatus.Paused
        val scroll = rememberScrollState()
        // Bring the status card into view when a download starts
        LaunchedEffect(running != null) {
            if (running != null) {
                delay(150)
                scroll.animateScrollTo(scroll.maxValue)
            }
        }
        Column(Modifier.weight(1f).elasticScroll().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 15 + 12 spacing + 18 inside the top bar = 45 below the title
            Spacer(Modifier.height(15.dp))
            // Wide thumbnails follow UNIVID 4, square ones follow UNIVID 3
            val ratio = thumbnail?.let { it.width.toFloat() / it.height } ?: (16f / 9f)
            val wide = ratio > 1.2f
            val imageWidth = if (wide) 160.dp else (96.dp * ratio).coerceAtMost(96.dp)
            val imageHeight = if (wide) 160.dp / ratio else 96.dp
            Row(
                Modifier.fillMaxWidth().heightIn(min = 128.dp).glassCard()
                    .padding(horizontal = if (wide) 16.dp else 19.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(if (wide) 14.dp else 20.dp)
            ) {
                Box(Modifier.size(imageWidth, imageHeight).clip(RoundedCornerShape(10.dp)).background(BarColor)) {
                    thumbnail?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                }
                Column {
                    Text(info.title, color = Color.White, fontSize = 17.sp, maxLines = 3)
                    Text(info.details, color = Color.White, fontSize = 14.sp)
                }
            }
            Column(Modifier.padding(top = 18.dp)) {
                Text(if (state.audioOnly) "Select Audio Quality" else "Select Video Quality",
                    color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Text(if (state.audioOnly) "Format : MP3 / WAV" else "Format : MP4",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Light)
            }
            if (state.audioOnly) {
                val choices = listOf(
                    Choice("mp3", "MP3 - 320 kbps" + megabytes(info.seconds * 40_000L)),
                    Choice("wav", "WAV - 1411 kbps" + megabytes(info.seconds * 176_400L))
                )
                ChoiceCard(choices, audioFormat) { audioFormat = it }
            } else if (info.qualities.isNotEmpty()) {
                val choices = info.qualities.map {
                    Choice("${it.height}", "${it.height}p${label(it.height)}${megabytes(it.bytes)}")
                }
                ChoiceCard(choices, "$height") { height = it.toInt() }
            }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Time Range (Optional)", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Text("Leave empty for full video", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Light)
                }
                RangeToggle(useRange) { useRange = it }
            }
            Row(
                Modifier.fillMaxWidth()
                    .alpha(if (useRange) 1f else 0.5f)
                    .glassCard().padding(horizontal = 17.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                key(info) {
                    TimeWheels("Start", 0, info.seconds, useRange, Modifier.weight(1f)) {
                        start = if (it == 0) "" else clock(it)
                    }
                    TimeWheels("End", info.seconds, info.seconds, useRange, Modifier.weight(1f)) {
                        // The untouched end means "up to the end of the video"
                        end = if (it == info.seconds) "" else clock(it)
                    }
                }
            }
            if (running != null) DownloadCard(
                running, paused,
                onPauseResume = {
                    if (download is DownloadStatus.Paused) DownloadService.start(context, download.request)
                    else vm.pause()
                },
                onCancel = vm::cancel
            )
        }
        Box(Modifier.padding(vertical = 12.dp)) {
            if (running != null) BusyButton(if (paused) "Paused" else "Downloading")
            else PrimaryButton("Download") {
                val to = if (end.isEmpty()) info.seconds else toSeconds(end)
                val limited = end.isNotEmpty() || (start.isNotEmpty() && info.seconds > 0)
                if (useRange && limited && to <= toSeconds(start)) {
                    vm.showError(Messages.BAD_RANGE)
                } else {
                    DownloadService.start(context, DownloadRequest(state.url.trim(), state.audioOnly, height,
                        if (useRange) start else "", if (useRange) end else "", audioFormat))
                }
            }
        }
    }
}

// The status card from UNIVID 5
@Composable
internal fun DownloadCard(status: DownloadStatus.Running, paused: Boolean, onPauseResume: () -> Unit, onCancel: () -> Unit) {
    val percent = (status.progress * 100).toInt()
    // The bar glides to each new value instead of jumping
    val progress by animateFloatAsState(status.progress.coerceIn(0f, 1f), tween(400), label = "progress")
    val title = when {
        paused -> "Paused"
        percent >= 100 -> "Processing..."
        else -> "Downloading..."
    }
    Column(Modifier.padding(top = 13.dp).fillMaxWidth().glassCard().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$title  $percent%", Modifier.weight(1f), color = Color.White, fontSize = 18.sp)
            Canvas(Modifier.size(20.dp).clickable(interactionSource = null, indication = null, onClick = onCancel)) {
                val line = 1.8.dp.toPx()
                val a = size.width * 0.33f
                val b = size.width * 0.67f
                drawCircle(Color.White, radius = size.width / 2 - line / 2, style = Stroke(line))
                drawLine(Color.White, Offset(a, a), Offset(b, b), line, StrokeCap.Round)
                drawLine(Color.White, Offset(b, a), Offset(a, b), line, StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            Text(status.size, Modifier.weight(1f), color = Color.White, fontSize = 15.sp)
            if (!paused) Text(status.eta, color = Color.White, fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(15.dp).clip(CircleShape).background(Color(0x40623CEA))) {
                Box(
                    Modifier.fillMaxWidth(progress).fillMaxHeight()
                        .clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFF7C4DFF), Color(0xFFA855F7))))
                )
            }
            Spacer(Modifier.width(16.dp))
            // Pause bars, or a play triangle while paused
            Canvas(Modifier.size(14.dp, 16.dp).clickable(interactionSource = null, indication = null, onClick = onPauseResume)) {
                if (paused) {
                    val play = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, size.height / 2)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(play, Color.White)
                } else {
                    val bar = 3.5.dp.toPx()
                    drawLine(Color.White, Offset(bar, 0f), Offset(bar, size.height), bar)
                    drawLine(Color.White, Offset(size.width - bar, 0f), Offset(size.width - bar, size.height), bar)
                }
            }
        }
    }
}

// The dim button shown while a download is active
@Composable
internal fun BusyButton(text: String) {
    Box(Modifier.fillMaxWidth().height(55.dp).glassCard(), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 20.sp)
    }
}

@Composable
fun DownloadsScreen(items: List<DownloadItem>) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Downloads", color = Color.White, fontSize = 24.sp) }
        if (items.isEmpty()) item { Text("Nothing downloaded yet", color = Color.White) }
        items(items) { Text(it.title, Modifier.fillMaxWidth().glassCard().padding(16.dp), color = Color.White) }
    }
}