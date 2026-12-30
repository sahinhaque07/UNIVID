package com.univid.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.univid.app.R
import com.univid.app.data.DownloadDao
import com.univid.app.data.DownloadEntity
import com.univid.app.domain.MediaInfo
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.*
import org.koin.core.context.GlobalContext
import java.io.File
import java.net.URL
import java.util.Locale
import java.util.UUID

// "01:24.05" or "00:01:24" into seconds. Null if it is not a valid time
private fun seconds(text: String): Double? {
    if (!Regex("""(\d+:)?\d{1,2}:\d{1,2}(\.\d{1,3})?""").matches(text)) return null
    val parts = text.split(":").map { it.toDouble() }
    if (parts.drop(1).any { it >= 60 }) return null
    return parts.fold(0.0) { total, part -> total * 60 + part }
}

// Lives outside the page, so leaving the page doesn't stop a capture
private object Capture {
    var message by mutableStateOf("")
    var busy by mutableStateOf(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var process = ""

    fun start(context: Context, url: String, title: String, stamps: List<Pair<String, Double>>, format: String) {
        if (busy) return
        busy = true
        job = scope.launch {
            val folder = File(context.cacheDir, "capture-${UUID.randomUUID()}")
            val pdf = PdfDocument()
            val dao = GlobalContext.get().get<DownloadDao>()
            val name = title.replace(Regex("""[\\/:*?"<>|\n]"""), "_").take(50)
            val target = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "UNIVID")

            suspend fun save(label: String, write: (File) -> Unit) {
                target.mkdirs()
                var out = File(target, "${name}_$label.${format.lowercase()}")
                if (out.exists()) out = File(target, "${System.currentTimeMillis()}_${out.name}")
                write(out)
                MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), null, null)
                dao.insert(DownloadEntity(title = out.name, path = out.absolutePath))
            }

            try {
                stamps.forEachIndexed { index, (label, time) ->
                    message = "Capturing ${index + 1} of ${stamps.size}..."
                    val frame = frame(url, time, File(folder, "$index"))
                    ensureActive()
                    if (format == "PDF") {
                        // All the frames go into one PDF, a page each
                        val page = pdf.startPage(PdfDocument.PageInfo.Builder(frame.width, frame.height, index + 1).create())
                        page.canvas.drawBitmap(frame, 0f, 0f, null)
                        pdf.finishPage(page)
                    } else save(label.replace(':', '-')) { file ->
                        val type = if (format == "PNG") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                        file.outputStream().use { frame.compress(type, 95, it) }
                    }
                }
                if (format == "PDF") save("frames") { file -> file.outputStream().use { pdf.writeTo(it) } }
                message = "Saved to Download/UNIVID"
            } catch (e: Exception) {
                message = if (isActive) "Capture failed. ${e.message.orEmpty().takeLast(150)}" else "Cancelled"
            } finally {
                pdf.close()
                folder.deleteRecursively()
                busy = false
            }
        }
    }

    // Downloads one second of video starting exactly at the time, then takes its first picture
    private fun frame(url: String, time: Double, folder: File): Bitmap {
        folder.mkdirs()
        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("-f", "bv*[vcodec^=avc1][height<=1080]/bv*[height<=1080]/b")
            addOption("--download-sections", String.format(Locale.US, "*%.3f-%.3f", time, time + 1))
            // Cuts at the exact time, not at the nearest keyframe
            addOption("--force-keyframes-at-cuts")
            addOption("--downloader-args", "ffmpeg_o:-crf 12 -preset ultrafast")
            addOption("-o", "${folder.absolutePath}/clip.%(ext)s")
        }
        process = UUID.randomUUID().toString()
        YoutubeDL.getInstance().execute(request, process) { _, _, _ -> }
        val clip = folder.listFiles()?.firstOrNull { it.length() > 0 } ?: error("Nothing was downloaded")
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(clip.absolutePath)
            reader.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST) ?: error("No picture at that time")
        } finally {
            reader.release()
        }
    }

    fun cancel() {
        job?.cancel()
        YoutubeDL.getInstance().destroyProcessById(process)
    }
}

@Composable
fun CaptureScreen(info: MediaInfo, state: UiState, vm: HomeViewModel) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var times by remember(info) { mutableStateOf("") }
    var format by remember(info) { mutableStateOf("PNG") }
    val thumbnail by produceState<ImageBitmap?>(null, info.thumbnail) {
        value = withContext(Dispatchers.IO) {
            runCatching { URL(info.thumbnail).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
        }
    }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun download() {
        focus.clearFocus()
        val stamps = times.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (stamps.isEmpty()) return toast("Enter a timestamp first")
        val parsed = stamps.map { stamp ->
            val time = seconds(stamp) ?: return toast("\"$stamp\" is not a valid time")
            if (info.seconds > 0 && time >= info.seconds) return toast("\"$stamp\" is past the end of the video")
            stamp to time
        }
        Capture.start(context.applicationContext, state.url.trim(), info.title, parsed, format)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TopBar("Capture", R.drawable.ic_back, vm::back)
        Column(Modifier.weight(1f).elasticScroll().verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth().heightIn(min = 116.dp).glassCard().padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                val length = info.details.substringAfterLast('\n')
                // The picture keeps its own shape: wide, square or tall
                val ratio = thumbnail?.let { it.width.toFloat() / it.height } ?: (16f / 9f)
                val width = if (ratio >= 1f) 130.dp else 120.dp * ratio
                val height = if (ratio >= 1f) 130.dp / ratio else 120.dp
                Box(Modifier.size(width, height).clip(RoundedCornerShape(10.dp)).background(BarColor), Alignment.Center) {
                    thumbnail?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    Box(Modifier.size(36.dp).background(Color(0x99000000), RoundedCornerShape(18.dp)), Alignment.Center) {
                        Text("▶", color = Color.White, fontSize = 15.sp)
                    }
                    Text(length, Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Color(0x99000000)),
                        color = Color.White, fontSize = 12.sp)
                }
                Column {
                    Text(info.title, color = Color.White, fontSize = 17.sp, maxLines = 3)
                    Spacer(Modifier.height(8.dp))
                    Text("$length · ${info.details.substringBefore(" - ")}", color = Color(0xFFB8B5C4), fontSize = 14.sp)
                }
            }
            Heading("Exact Timestamp")
            Row(Modifier.fillMaxWidth().glassCard().padding(20.dp)) {
                Canvas(Modifier.size(22.dp)) {
                    drawCircle(Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    drawLine(Color.White, center, Offset(center.x, size.height * 0.22f), 2.dp.toPx())
                    drawLine(Color.White, center, Offset(size.width * 0.72f, size.height * 0.62f), 2.dp.toPx())
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    BasicTextField(times, { times = it }, Modifier.fillMaxWidth(),
                        textStyle = TextStyle(Color.White, 18.sp), cursorBrush = SolidColor(Purple),
                        decorationBox = { field ->
                            if (times.isEmpty()) Text("01:24.05, 02:10", color = Color(0x66FFFFFF), fontSize = 18.sp)
                            field()
                        })
                    Spacer(Modifier.height(10.dp))
                    Text("Enter timestamp (MM:SS or HH:MM:SS). Separate several with commas",
                        color = Color(0xFFB8B5C4), fontSize = 13.sp)
                }
            }
            Heading("Select Format")
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf("PNG", "JPG", "PDF").forEach { name ->
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(shape)
                            .background(if (format == name) Purple else Color(0x0DFFFFFF))
                            .border(1.dp, Color(0x26FFFFFF), shape)
                            .clickable { format = name },
                        Alignment.Center
                    ) { Text(name, color = Color.White, fontSize = 18.sp) }
                }
            }
            Text(Capture.message, Modifier.padding(top = 20.dp), color = Color(0xFFE4E1EE), fontSize = 14.sp)
            if (Capture.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Purple)
                TextButton({ Capture.cancel() }) { Text("Cancel") }
            }
        }
        PrimaryButton(if (Capture.busy) "Capturing..." else "Download") { download() }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(top = 30.dp, bottom = 14.dp), color = Color.White, fontSize = 20.sp)