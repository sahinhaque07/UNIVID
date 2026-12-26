package com.univid.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.univid.app.R
import com.univid.app.domain.*
import com.univid.app.download.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
private fun TopBar(title: String, left: Int, onLeft: () -> Unit, extra: (() -> Unit)? = null) {
    val context = LocalContext.current
    fun soon() = Toast.makeText(context, "Coming soon", Toast.LENGTH_SHORT).show()
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onLeft) { Icon(painterResource(left), null, Modifier.size(24.dp), tint = Color.White) }
        Text(title, Modifier.weight(1f), color = Color.White, fontSize = 24.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        extra?.let {
            IconButton(onClick = it) { Icon(painterResource(R.drawable.ic_share), "Share", Modifier.size(23.dp), tint = Color.White) }
        }
        IconButton(onClick = { soon() }) { Icon(painterResource(R.drawable.ic_settings), "Settings", Modifier.size(25.dp), tint = Color.White) }
    }
}

@Composable
fun HomeScreen(state: UiState, vm: HomeViewModel) {
    val context = LocalContext.current
    var guide by remember { mutableStateOf(false) }
    fun soon() = Toast.makeText(context, "Coming soon", Toast.LENGTH_SHORT).show()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TopBar("UNIVID", R.drawable.ic_menu, { soon() })
        TextField(
            value = state.url,
            onValueChange = vm::onUrl,
            modifier = Modifier.fillMaxWidth().height(77.dp).glassCard(),
            singleLine = true,
            placeholder = { Text("Paste audio or video link here...") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp)) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
            )
        )
        PrimaryButton(if (state.loading) "Searching..." else "Search", vm::search)
        state.error?.let { Text(it, color = Color(0xFFFF8A80), maxLines = 4) }
        Row(
            Modifier.fillMaxWidth().height(108.dp).glassCard().clickable { guide = true }.padding(30.dp, 0.dp),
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
    if (guide) AlertDialog(
        onDismissRequest = { guide = false },
        confirmButton = { TextButton(onClick = { guide = false }) { Text("OK") } },
        title = { Text("How to download") },
        text = { Text("1. Copy a link.\n2. Paste it and tap Search.\n3. Pick a quality.\n4. Tap Download.") }
    )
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

private val SelectionBrush = Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFFC44DF5)))

private class Choice(val id: String, val text: String)

private fun megabytes(bytes: Long) = if (bytes > 0) " - %.1f MB".format(bytes / 1048576.0) else ""

@Composable
private fun ChoiceCard(choices: List<Choice>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(true) }
    val shown = if (expanded) choices else choices.filter { it.id == selected }
    Column(Modifier.fillMaxWidth().glassCard().padding(horizontal = 17.dp, vertical = 4.dp)) {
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

@Composable
private fun TimeBox(name: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val style = TextStyle(color = Color.White, fontSize = 16.sp)
    BasicTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter { it.isDigit() || it == ':' }) },
        modifier = modifier.height(46.dp).border(1.dp, Color.White, RoundedCornerShape(10.dp)),
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Color.White),
        decorationBox = { field ->
            Row(Modifier.padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (value.isEmpty()) "$name - 00:00" else "$name - ", style = style)
                Box(Modifier.weight(1f)) { field() }
            }
        }
    )
}

private fun label(height: Int) = when {
    height >= 2160 -> " (4K)"
    height >= 1440 -> " (2K)"
    height >= 1080 -> " (Full HD)"
    height >= 720 -> " (HD)"
    else -> ""
}

@Composable
fun DownloadScreen(info: MediaInfo, state: UiState, vm: HomeViewModel) {
    val context = LocalContext.current
    var height by remember(info) { mutableIntStateOf(info.qualities.firstOrNull()?.height ?: 0) }
    var audioFormat by remember(info) { mutableStateOf("mp3") }
    var start by remember(info) { mutableStateOf("") }
    var end by remember(info) { mutableStateOf("") }
    var timeFocused by remember(info) { mutableStateOf(false) }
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
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().glassCard().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(Modifier.size(96.dp, 89.dp).clip(RoundedCornerShape(10.dp)).background(BarColor)) {
                    thumbnail?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                Column {
                    Text(info.title, color = Color.White, fontSize = 17.sp, maxLines = 3)
                    Text(info.details, color = Color.White, fontSize = 14.sp)
                }
            }
            Column {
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
            Column {
                Text("Time Range (Optional)", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Text("Leave empty for full video", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Light)
            }
            Row(
                Modifier.fillMaxWidth()
                    .onFocusChanged { timeFocused = it.hasFocus }
                    .alpha(if (timeFocused || start.isNotEmpty() || end.isNotEmpty()) 1f else 0.5f)
                    .glassCard().padding(horizontal = 17.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TimeBox("Start", start, { start = it }, Modifier.weight(1f))
                TimeBox("End", end, { end = it }, Modifier.weight(1f))
            }
        }
        Box(Modifier.padding(vertical = 12.dp)) {
            PrimaryButton("Download") {
                DownloadService.start(context, DownloadRequest(state.url.trim(), state.audioOnly, height, start, end, audioFormat))
            }
        }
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