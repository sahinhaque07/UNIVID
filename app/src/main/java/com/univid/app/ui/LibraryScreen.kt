package com.univid.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.univid.app.R
import com.univid.app.domain.*
import com.univid.app.download.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

private val Accent = Color(0xFF6C4DE6)
private val Muted = Color(0xFFB8B5C4)
private val Danger = Color(0xFFE5484D)
// Glass look for every popup. The first two characters after 0x set the opacity
private val GlassBrush = Brush.linearGradient(listOf(Color(0xB32C2B36), Color(0xB33D2A6E)))
private val GlassEdge = Color(0x40FFFFFF)
private val GlassShape = RoundedCornerShape(16.dp)

@Composable
private fun GlassMenu(open: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = open,
        onDismissRequest = onClose,
        modifier = Modifier.background(GlassBrush),
        shape = GlassShape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, GlassEdge),
        content = content
    )
}

@Composable
fun GlassDialog(
    title: String, text: String, onClose: () -> Unit,
    buttons: @Composable RowScope.() -> Unit
) {
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(GlassShape).background(GlassBrush)
                .border(1.dp, GlassEdge, GlassShape).padding(22.dp)
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(12.dp))
            Text(text, color = Color(0xFFE4E1EE), fontSize = 15.sp)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = buttons)
        }
    }
}

private val tabs = listOf("All", "Videos", "Audio", "Image")
private val dates = listOf("Any date" to 0, "Today" to 1, "Last 7 days" to 7, "Last 30 days" to 30)

private fun kind(path: String) = when (path.substringAfterLast('.').lowercase()) {
    "mp3", "m4a", "wav" -> "AUDIO"
    "jpg", "jpeg", "png", "webp", "pdf" -> "IMAGE"
    else -> "VIDEO"
}

// Entries removed from the list are remembered here. The files stay on the phone
private fun hiddenKey(path: String) = "$path|${File(path).lastModified()}"

private fun sizeText(bytes: Long) = "%.1f MB".format(bytes / 1048576.0)

private class Details(val picture: ImageBitmap?, val length: String, val quality: String)

// Cover, length and quality are read from the file itself
private fun readDetails(path: String): Details {
    if (kind(path) == "IMAGE") {
        // Pictures are read directly, at a quarter size. A PDF has no preview
        val small = BitmapFactory.Options().apply { inSampleSize = 4 }
        val picture = BitmapFactory.decodeFile(path, small)?.asImageBitmap()
        return Details(picture, "", path.substringAfterLast('.').uppercase())
    }
    val reader = MediaMetadataRetriever()
    return try {
        reader.setDataSource(path)
        fun number(key: Int) = reader.extractMetadata(key)?.toLongOrNull() ?: 0L
        val seconds = number(MediaMetadataRetriever.METADATA_KEY_DURATION) / 1000
        val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        val rate = number(MediaMetadataRetriever.METADATA_KEY_BITRATE) / 1000
        val cover = reader.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            ?: if (height > 0) reader.getFrameAtTime(1_000_000) else null
        val format = path.substringAfterLast('.').uppercase()
        Details(
            cover?.asImageBitmap(),
            "%02d:%02d".format(seconds / 60, seconds % 60),
            if (height > 0) "${height}p" else "${rate}kbps ($format)"
        )
    } catch (e: Exception) {
        Details(null, "", "")
    } finally {
        reader.release()
    }
}

// Other apps need a media-store address, which the scanner provides
private fun withUris(context: Context, paths: List<String>, use: (ArrayList<Uri>) -> Unit) {
    val found = ArrayList<Uri>()
    var left = paths.size
    MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { _, uri ->
        synchronized(found) {
            if (uri != null) found.add(uri)
            if (--left == 0 && found.isNotEmpty()) use(found)
        }
    }
}

private fun play(context: Context, path: String) = withUris(context, listOf(path)) {
    val type = if (path.endsWith(".pdf")) "application/pdf" else kind(path).lowercase() + "/*"
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(it[0], type)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(view) }
}

private fun share(context: Context, paths: List<String>) = withUris(context, paths) {
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, it)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun LibraryScreen(
    history: List<DownloadItem>,
    status: DownloadStatus,
    active: MediaInfo?,
    activeAudio: Boolean,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onMenu: () -> Unit
) {
    val context = LocalContext.current
    // All, Videos, Audio and Image are pages that can be swiped or tapped
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var days by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var removed by remember { mutableStateOf(setOf<String>()) }
    var info by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(setOf<String>()) }
    var menuOpen by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val prefs = remember { context.getSharedPreferences("library", Context.MODE_PRIVATE) }
    var hidden by remember { mutableStateOf(prefs.getStringSet("hidden", emptySet())!!.toSet()) }

    fun removeFromList(paths: Collection<String>) {
        hidden = hidden + paths.map { hiddenKey(it) }
        prefs.edit().putStringSet("hidden", hidden).apply()
        selected = emptySet()
        Toast.makeText(context, "Removed from list. Files are still on your phone.", Toast.LENGTH_SHORT).show()
    }

    fun soon() = Toast.makeText(context, "Coming soon", Toast.LENGTH_SHORT).show()
    val openSettings = LocalOpenSettings.current
    fun matches(tab: Int, title: String, type: String) =
        (tab == 0 || tabs[tab].uppercase().startsWith(type)) && title.contains(query.trim(), ignoreCase = true)

    val now = System.currentTimeMillis()
    fun filesFor(tab: Int) = history.distinctBy { it.path }.filter {
        val file = File(it.path)
        it.path !in removed && file.exists() && hiddenKey(it.path) !in hidden && matches(tab, file.name, kind(it.path)) &&
                (days == 0 || now - file.lastModified() < days * 86_400_000L)
    }
    // The open page's files, used by Select All and Clear
    val shown = filesFor(pager.currentPage)
    val selecting = selected.isNotEmpty()

    BackHandler(selecting || searching) {
        if (selecting) selected = emptySet() else { searching = false; query = ""; days = 0 }
    }

    val popup = menuOpen || confirm.isNotEmpty() || info != null || clearing
    Column(Modifier.fillMaxSize()) {
        // Header: title, search, or selection
        Row(
            Modifier.fillMaxWidth().background(if (selecting) Color(0xFF3B2468) else Color.Transparent)
                .height(72.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                selecting -> {
                    IconButton({ selected = emptySet() }) { Glyph("close") }
                    Text("${selected.size} Selected", Modifier.weight(1f), color = Color.White,
                        fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    TextButton({ selected = shown.map { it.path }.toSet() }) { Text("Select All", color = Color(0xFFC9B8FF)) }
                    IconButton({ confirm = selected }) { Glyph("trash", Color(0xFFC9B8FF)) }
                }
                searching -> {
                    IconButton({ searching = false; query = ""; days = 0 }) { Picture(R.drawable.ic_back) }
                    Row(
                        Modifier.weight(1f).height(40.dp).border(1.dp, Accent, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Picture(R.drawable.ic_search, 15)
                        BasicTextField(query, { query = it }, Modifier.weight(1f).padding(horizontal = 8.dp),
                            singleLine = true, textStyle = TextStyle(Color.White, 15.sp),
                            cursorBrush = SolidColor(Color.White))
                        if (query.isNotEmpty()) Box(Modifier.clickable { query = "" }) { Glyph("close", Muted, 12) }
                        var menu by remember { mutableStateOf(false) }
                        LaunchedEffect(menu) { menuOpen = menu }
                        Box {
                            Text(" |  ${dates.first { it.second == days }.first.let { if (days == 0) "Date" else it }} ▾",
                                Modifier.clickable { menu = true }, color = Color.White, fontSize = 14.sp)
                            GlassMenu(menu, { menu = false }) {
                                dates.forEach { (name, value) ->
                                    DropdownMenuItem({ Text(name, color = Color.White) }, { days = value; menu = false })
                                }
                            }
                        }
                    }
                    TextButton({ searching = false; query = ""; days = 0 }) { Text("Cancel", color = Color(0xFFC9B8FF)) }
                }
                else -> {
                    IconButton(onMenu) { Picture(R.drawable.ic_menu) }
                    Spacer(Modifier.width(48.dp))
                    Text("Downloads", Modifier.weight(1f), color = Color.White, fontSize = 24.sp,
                        fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton({ searching = true }) { Picture(R.drawable.ic_search, 22) }
                    IconButton(openSettings) { Picture(R.drawable.ic_settings) }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { index, name ->
                Box(
                    Modifier.weight(1f).clickable { scope.launch { pager.animateScrollToPage(index) } },
                    contentAlignment = Alignment.Center
                ) {
                    Text(name, Modifier.padding(vertical = 10.dp),
                        color = if (pager.currentPage == index) Color.White else Muted, fontSize = 16.sp)
                }
            }
        }
        // One underline that slides along with the finger
        Box(
            Modifier.fillMaxWidth(1f / tabs.size).height(3.dp)
                .graphicsLayer { translationX = (pager.currentPage + pager.currentPageOffsetFraction) * size.width }
                .background(Accent)
        )
        HorizontalDivider(color = Color(0x22FFFFFF))

        // The next page is prepared ahead, so swiping stays smooth
        HorizontalPager(pager, Modifier.weight(1f).elasticScroll(), beyondViewportPageCount = 1) { page ->
            val files = filesFor(page)
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val running = status as? DownloadStatus.Running ?: (status as? DownloadStatus.Paused)?.last
                val activeType = if (activeAudio) "AUDIO" else "VIDEO"
                if (running != null && !selecting && matches(page, active?.title ?: "", activeType)) item(key = "active") {
                    ActiveCard(running, status, active, activeType, onCancel) {
                        if (status is DownloadStatus.Paused) DownloadService.start(context, status.request) else onPause()
                    }
                }
                items(files, key = { it.path }) { item ->
                    val path = item.path
                    val picked = path in selected
                    fun toggle() { selected = if (picked) selected - path else selected + path }
                    // A removed card fades out, then the ones below slide up
                    Box(Modifier.animateItem()) {
                        FileCard(
                            path, selecting, picked,
                            onClick = { if (selecting) toggle() else play(context, path) },
                            onLongClick = { toggle() },
                            onMenu = { menuOpen = it },
                            onAction = {
                                when (it) {
                                    "Play" -> play(context, path)
                                    "Share" -> share(context, listOf(path))
                                    "File Info" -> info = path
                                    "Remove from list" -> removeFromList(listOf(path))
                                    else -> confirm = setOf(path)
                                }
                            }
                        )
                    }
                }
                if (files.isEmpty() && running == null) item { Text("Nothing here yet", color = Muted) }
            }
        }

        if (selecting) Row(
            Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp).glassCard().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Action("Share", Color.White, { Picture(R.drawable.ic_share, 22) }) { share(context, selected.toList()) }
            Action("Move to...", Color.White, { Glyph("folder", size = 22) }) { soon() }
            Action("Remove", Color.White, { Glyph("close", size = 22) }) { removeFromList(selected) }
            Action("Delete (${selected.size})", Danger, { Glyph("trash", Danger, 22) }) { confirm = selected }
        }
    }

    if (confirm.isNotEmpty()) GlassDialog(
        "Delete ${confirm.size} file(s)?", "They will be removed from your phone.", { confirm = emptySet() }
    ) {
        TextButton({ confirm = emptySet() }) { Text("Cancel", color = Color.White) }
        TextButton({
            val gone = confirm.filter { File(it).delete() }
            if (gone.size < confirm.size) Toast.makeText(context, "Some files couldn't be deleted", Toast.LENGTH_SHORT).show()
            MediaScannerConnection.scanFile(context, confirm.toTypedArray(), null, null)
            removed = removed + gone
            selected = emptySet()
            confirm = emptySet()
        }) { Text("Delete", color = Danger) }
    }
    if (clearing) GlassDialog(
        "Clear list?",
        "${shown.size} item(s) will be removed from this list. The files stay on your phone.",
        { clearing = false }
    ) {
        TextButton({ clearing = false }) { Text("Cancel", color = Color.White) }
        TextButton({
            removeFromList(shown.map { it.path })
            clearing = false
        }) { Text("Clear", color = Color(0xFFC9B8FF)) }
    }
    info?.let { path ->
        val file = File(path)
        GlassDialog(
            "File Info",
            "Name: ${file.name}\n\nSize: ${sizeText(file.length())}\n\nDate: " +
                    "${DateFormat.getDateTimeInstance().format(Date(file.lastModified()))}\n\nLocation: $path",
            { info = null }
        ) {
            TextButton({ info = null }) { Text("OK", color = Color(0xFFC9B8FF)) }
        }
    }
}

@Composable
private fun FileCard(
    path: String, selecting: Boolean, picked: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, onMenu: (Boolean) -> Unit, onAction: (String) -> Unit
) {
    val details by produceState<Details?>(null, path) { value = withContext(Dispatchers.IO) { readDetails(path) } }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(menu) { if (menu) onMenu(true) }
    fun close() {
        menu = false
        onMenu(false)
    }
    val border = if (picked) Modifier.border(1.dp, Accent, RoundedCornerShape(15.dp)) else Modifier
    Row(
        Modifier.fillMaxWidth().glassCard().then(border)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selecting) {
            Box(
                Modifier.size(22.dp).background(if (picked) Accent else Color.Transparent, CircleShape)
                    .border(1.5.dp, Accent, CircleShape),
                contentAlignment = Alignment.Center
            ) { if (picked) Text("✓", color = Color.White, fontSize = 13.sp) }
            Spacer(Modifier.width(14.dp))
        }
        Thumb(details?.picture, details?.length.orEmpty())
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Badge(kind(path))
            Text(File(path).nameWithoutExtension, color = Color.White, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val quality = details?.quality.orEmpty().let { if (it.isEmpty()) "" else " · $it" }
            Text("${sizeText(File(path).length())}$quality · Completed", color = Muted, fontSize = 12.sp)
        }
        if (!selecting) Box(Modifier.align(Alignment.Top)) {
            Text("⋮", Modifier.clickable { menu = true }.padding(horizontal = 6.dp), color = Color.White, fontSize = 22.sp)
            GlassMenu(menu, ::close) {
                listOf("Play" to "play", "Share" to "share",
                    "File Info" to "info", "Remove from list" to "close", "Delete" to "trash").forEach { (name, icon) ->
                    val color = if (name == "Delete") Danger else Color.White
                    DropdownMenuItem(
                        text = { Text(if (name == "Play") "Play ${kind(path).lowercase().replaceFirstChar { it.uppercase() }}" else name, color = color) },
                        leadingIcon = { if (icon == "share") Picture(R.drawable.ic_share, 18) else Glyph(icon, color, 18) },
                        onClick = { close(); onAction(name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveCard(
    running: DownloadStatus.Running, status: DownloadStatus, media: MediaInfo?, type: String,
    onCancel: () -> Unit, onPauseResume: () -> Unit
) {
    val paused = status is DownloadStatus.Paused
    val picture by produceState<ImageBitmap?>(null, media?.thumbnail) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                java.net.URL(media?.thumbnail).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    val length = media?.seconds?.let { "%02d:%02d".format(it / 60, it % 60) }.orEmpty()
    // The bar glides to each new value instead of jumping
    val progress by animateFloatAsState(running.progress, tween(400), label = "progress")
    Column(Modifier.fillMaxWidth().glassCard().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(picture, length)
            Spacer(Modifier.width(14.dp))
            Column {
                Badge(type)
                Text(media?.title ?: "Downloading file", color = Color.White, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator({ progress }, Modifier.weight(1f).height(4.dp), color = Accent)
            IconButton(onPauseResume) { Glyph(if (paused) "play" else "pause", size = 16) }
            IconButton(onCancel) { Glyph("close", size = 13) }
        }
        val parts = running.size.split(" - ")
        val amount = if (parts[0].isEmpty()) "" else " (${parts[0]})"
        Text("${if (paused) "Paused" else "Downloading..."} ${(running.progress * 100).toInt()}%$amount", color = Muted, fontSize = 13.sp)
        if (!paused && parts.size > 1) Text(parts[1], color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun Thumb(picture: ImageBitmap?, length: String) {
    Box(Modifier.size(84.dp, 80.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2B2450))) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (length.isNotEmpty()) Text(
            length, Modifier.align(Alignment.BottomEnd).padding(4.dp)
                .background(Color(0xB3000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
            color = Color.White, fontSize = 11.sp
        )
    }
}

@Composable
private fun Badge(type: String) {
    val symbol = when (type) { "AUDIO" -> "♫"; "IMAGE" -> "▣"; else -> "▶" }
    Text("$symbol $type", Modifier.background(Accent, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp),
        color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun Action(label: String, color: Color, icon: @Composable () -> Unit, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        icon()
        Text(label, color = color, fontSize = 13.sp)
    }
}

@Composable
private fun Picture(id: Int, size: Int = 24) =
    Icon(painterResource(id), null, Modifier.size(size.dp), tint = Color.White)

@Composable
private fun Glyph(name: String, color: Color = Color.White, size: Int = 18) {
    Canvas(Modifier.size(size.dp)) {
        val w = this.size.width
        val line = 1.6.dp.toPx()
        fun stroke(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1 * w, y1 * w), Offset(x2 * w, y2 * w), line, StrokeCap.Round)
        fun box(x: Float, y: Float, width: Float, height: Float) =
            drawRect(color, Offset(x * w, y * w), Size(width * w, height * w), style = Stroke(line))
        when (name) {
            "close" -> { stroke(0.1f, 0.1f, 0.9f, 0.9f); stroke(0.9f, 0.1f, 0.1f, 0.9f) }
            "trash" -> { box(0.22f, 0.28f, 0.56f, 0.66f); stroke(0.08f, 0.25f, 0.92f, 0.25f); stroke(0.36f, 0.08f, 0.64f, 0.08f) }
            "folder" -> { box(0.08f, 0.28f, 0.84f, 0.56f); stroke(0.08f, 0.16f, 0.4f, 0.16f); stroke(0.4f, 0.16f, 0.52f, 0.28f) }
            "info" -> { drawCircle(color, w * 0.45f, style = Stroke(line)); stroke(0.5f, 0.46f, 0.5f, 0.72f); stroke(0.5f, 0.3f, 0.5f, 0.3f) }
            "pause" -> { stroke(0.3f, 0.1f, 0.3f, 0.9f); stroke(0.7f, 0.1f, 0.7f, 0.9f) }
            else -> drawPath(Path().apply { moveTo(w * 0.2f, w * 0.1f); lineTo(w * 0.9f, w * 0.5f); lineTo(w * 0.2f, w * 0.9f); close() }, color)
        }
    }
}