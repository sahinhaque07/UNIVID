package com.univid.app.ui

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.univid.app.domain.DownloadStatus
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.univid.app.R
import com.univid.app.data.DownloadDao
import com.univid.app.data.DownloadEntity
import com.univid.app.domain.MediaInfo
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.*
import org.json.JSONObject
import org.koin.core.context.GlobalContext
import java.io.File
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private val placeholders = setOf("", "null", "[private video]", "[deleted video]", "[unavailable video]")

// Lives outside the page, so switching pages doesn't stop the work
private object Playlist {
    var request: MediaInfo? = null
    var title by mutableStateOf("")
    var total by mutableStateOf<Int?>(null)
    var new by mutableStateOf<Int?>(null)
    var status by mutableStateOf("")
    var thumbnail by mutableStateOf<String?>(null)
    var videos by mutableStateOf<List<Video>?>(null)
    var writing by mutableStateOf(false)
    @Volatile private var held = false
    var paused by mutableStateOf(false)
        private set
    // Set when a PDF has just been saved, so the popup shows once
    var saved by mutableStateOf<File?>(null)
    private var key = ""
    var progress by mutableFloatStateOf(0f)
    var busy by mutableStateOf(false)
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val processes = ConcurrentHashMap.newKeySet<String>()

    private fun run(url: String, vararg options: String): String {
        val command = YoutubeDLRequest(url)
        options.forEach { command.addOption(it) }
        command.addOption("--no-warnings")
        val id = UUID.randomUUID().toString()
        processes.add(id)
        return try {
            YoutubeDL.getInstance().execute(command, id) { _, _, _ -> }.out
        } finally {
            processes.remove(id)
        }
    }

    // Only for videos the playlist listing gave no title for. Null means unavailable
    private suspend fun titleOf(id: String): String? {
        repeat(3) { attempt ->
            currentCoroutineContext().ensureActive()
            try {
                val found = run("https://www.youtube.com/watch?v=$id", "--print", "title", "--skip-download").trim()
                if (found.lowercase() !in placeholders) return found
            } catch (e: Exception) {
                if (attempt < 2) delay(2000L * (attempt + 1))
            }
        }
        return null
    }

    fun start(context: Context, url: String) {
        cancel()
        val previous = job
        busy = true
        title = ""; total = null; new = null
        thumbnail = null; videos = null; saved = null
        progress = 0.05f
        status = "Reading playlist..."
        job = scope.launch {
            previous?.join()
            try {
                YoutubeDL.getInstance().init(context)
                val info = JSONObject(run(url, "--flat-playlist", "--yes-playlist", "--dump-single-json", "--ignore-errors"))
                ensureActive()
                title = info.optString("title", "playlist")
                val entries = info.getJSONArray("entries")
                val listed = (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
                    .map { it.optString("id") to it.optString("title") }

                // Titles fetched on earlier runs, kept per playlist
                key = Regex("""[?&]list=([\w-]+)""").find(url)?.groupValues?.get(1) ?: url
                val store = File(context.filesDir, "playlist_cache.json")
                val cache = runCatching { JSONObject(store.readText()) }.getOrDefault(JSONObject())
                val saved = cache.optJSONObject(key) ?: JSONObject()

                val unknown = listed.filter { !saved.has(it.first) }
                    .filter { it.second.lowercase() !in listOf("[private video]", "[deleted video]", "[unavailable video]") }
                val fetched = mutableMapOf<String, String>()
                val dates = cache.optJSONObject("added:$key") ?: JSONObject()
                val now = System.currentTimeMillis()
                var done = 0
                unknown.chunked(4).forEach { group ->
                    group.map { (id, flat) ->
                        async { id to (flat.takeIf { it.lowercase() !in placeholders } ?: titleOf(id)) }
                    }.awaitAll().forEach { (id, found) -> found?.let { fetched[id] = it } }
                    done += group.size
                    progress = 0.05f + 0.8f * done / unknown.size
                    status = "Fetching titles $done of ${unknown.size}"
                }
                // Videos that have since become private or deleted are left out, even if remembered
                val gone = listOf("[private video]", "[deleted video]", "[unavailable video]")
                val found = listed.filter { it.second.lowercase() !in gone }.mapNotNull { (id, _) ->
                    val name = fetched[id] ?: saved.optString(id).takeIf { it.isNotEmpty() }
                    // On the very first run nothing counts as added later
                    val added = if (id in fetched && saved.length() > 0) now else dates.optLong(id)
                    name?.let { Video(id, it.replace(Regex("""\s+"""), " "), id in fetched, added) }
                }
                if (found.isEmpty()) error("No available videos were found")
                val pictures = info.optJSONArray("thumbnails")
                thumbnail = pictures?.optJSONObject(pictures.length() - 1)?.optString("url")?.takeIf { it.isNotEmpty() }
                    ?: "https://i.ytimg.com/vi/${found.first().id}/hqdefault.jpg"
                total = found.size
                new = found.count { it.isNew }
                videos = found
                status = ""
            } catch (e: Exception) {
                status = if (isActive) "Failed. ${e.message.orEmpty().takeLast(150)}" else "Cancelled"
            } finally {
                if (job === coroutineContext[Job]) busy = false
            }
        }
    }

    fun download(context: Context) {
        val list = videos ?: return
        busy = true; writing = true; held = false; paused = false
        progress = 0f; status = ""
        job = scope.launch {
            val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "UNIVID")
            val name = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim(' ', '.').take(60).ifEmpty { "playlist" }
            // One PDF per playlist, with the playlist's name. Each run replaces it
            var out = File(folder, "$name.pdf")
            try {
                folder.mkdirs()
                // Android may protect a file left by an earlier install of the app
                var copy = 2
                while (out.exists() && !out.canWrite()) out = File(folder, "$name (${copy++}).pdf")
                writePlaylistPdf(list, out) { done ->
                    while (held && isActive) Thread.sleep(100)
                    ensureActive()
                    progress = done
                }
                ensureActive()
                MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), null, null)
                GlobalContext.get().get<DownloadDao>().insert(DownloadEntity(title = out.name, path = out.absolutePath))
                // Remembered only once the PDF is safely saved
                val store = File(context.filesDir, "playlist_cache.json")
                val cache = runCatching { JSONObject(store.readText()) }.getOrDefault(JSONObject())
                cache.put(key, JSONObject().apply { list.forEach { put(it.id, it.title) } })
                cache.put("added:$key", JSONObject().apply { list.filter { it.added > 0 }.forEach { put(it.id, it.added) } })
                store.writeText(cache.toString())
                saved = out
            } catch (e: Exception) {
                status = if (isActive) "Failed. ${e.message.orEmpty().takeLast(150)}" else "Cancelled"
            } finally {
                if (job === coroutineContext[Job]) { busy = false; writing = false }
            }
        }
    }

    fun togglePause() {
        held = !held
        paused = held
    }

    fun cancel() {
        job?.cancel()
        processes.forEach { YoutubeDL.getInstance().destroyProcessById(it) }
        busy = false; writing = false; held = false; paused = false
    }
}

private fun openPdf(context: Context, file: File) {
    MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("application/pdf")) { _, uri ->
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        Handler(Looper.getMainLooper()).post {
            if (uri == null || runCatching { context.startActivity(view) }.isFailure)
                Toast.makeText(context, "No app can open this PDF", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun PlaylistScreen(info: MediaInfo, state: UiState, vm: HomeViewModel) {
    val context = LocalContext.current
    // A new search starts a new run. Coming back to the page doesn't
    LaunchedEffect(info) {
        if (Playlist.request !== info) {
            Playlist.request = info
            Playlist.start(context.applicationContext, state.url.trim())
        }
    }
    val picture by produceState<ImageBitmap?>(null, Playlist.thumbnail) {
        value = Playlist.thumbnail?.let { link ->
            withContext(Dispatchers.IO) {
                runCatching { URL(link).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
            }
        }
    }
    val videos = Playlist.videos
    // Also true for the first moment, before the search has started
    val loading = Playlist.request !== info || (Playlist.busy && videos == null)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TopBar("Playlist to PDF", R.drawable.ic_back, vm::back)
        Column(Modifier.weight(1f).elasticScroll().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(16.dp))
            if (loading) {
                PlaylistSkeleton()
            } else if (videos != null) {
                Column(Modifier.fillMaxWidth().glassCard().padding(16.dp)) {
                    picture?.let {
                        // Original shape, never cropped
                        Image(it, null, Modifier.fillMaxWidth().heightIn(max = 240.dp)
                            .aspectRatio(it.width.toFloat() / it.height).align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Fit)
                        Spacer(Modifier.height(12.dp))
                    }
                    Text(Playlist.title, color = Color.White, fontSize = 18.sp, maxLines = 3)
                }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Count("Total Videos", Playlist.total, Color.White)
                    Count("New Videos", Playlist.new, Color(0xFF1ED760))
                }
                if (Playlist.writing) DownloadCard(
                    DownloadStatus.Running(Playlist.progress, "${videos.size} videos"), Playlist.paused,
                    onPauseResume = Playlist::togglePause, onCancel = Playlist::cancel
                )
            }
            Text(Playlist.status, Modifier.padding(top = 16.dp), color = Color.White, fontSize = 14.sp)
        }
        Box(Modifier.padding(vertical = 12.dp)) {
            when {
                loading -> BusyButton("Searching...")
                Playlist.writing -> BusyButton(if (Playlist.paused) "Paused" else "Downloading")
                videos != null -> PrimaryButton("Download") { Playlist.download(context.applicationContext) }
                else -> PrimaryButton("Try Again") { Playlist.start(context.applicationContext, state.url.trim()) }
            }
        }
    }
    Playlist.saved?.let { file ->
        GlassDialog("Download complete", "${file.name} is saved in Download/UNIVID.", { Playlist.saved = null }) {
            TextButton({
                Playlist.saved = null
                openPdf(context, file)
            }) { Text("Open", color = Color(0xFFC9B8FF)) }
            TextButton({ Playlist.saved = null }) { Text("Okay", color = Color(0xFFC9B8FF)) }
        }
    }
}

@Composable
private fun RowScope.Count(label: String, value: Int?, color: Color) {
    Column(Modifier.weight(1f).glassCard().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value?.toString() ?: "–", color = color, fontSize = 32.sp)
        Text(label, color = color, fontSize = 14.sp)
    }
}