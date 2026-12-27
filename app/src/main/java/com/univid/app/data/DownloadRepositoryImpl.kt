package com.univid.app.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import com.univid.app.domain.*
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.io.File
import java.util.UUID

class DownloadRepositoryImpl(private val context: Context, private val dao: DownloadDao) : DownloadRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var currentId: String? = null
    @Volatile private var cancelled = false
    @Volatile private var pausing = false

    // The same request always uses the same folder, so a paused download can continue
    private fun tempFolder(request: DownloadRequest) =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "tmp/${request.hashCode()}")

    private class Details(val media: MediaInfo, val json: String)
    private val cache = ConcurrentHashMap<String, Deferred<Details>>()

    private val ready = scope.async {
        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)
        // First launch waits for the update; later ones update in the background, once a day
        val prefs = context.getSharedPreferences("engine", Context.MODE_PRIVATE)
        val last = prefs.getLong("updated", 0L)
        val update = {
            runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
                prefs.edit().putLong("updated", System.currentTimeMillis()).apply()
            }
        }
        if (last == 0L) update()
        else if (System.currentTimeMillis() - last > 86_400_000L) scope.launch { update() }
        Unit
    }

    override val history = dao.observeAll().map { list -> list.map { DownloadItem(it.title, it.path) } }

    override suspend fun fetchInfo(url: String): MediaInfo {
        val task = cache.computeIfAbsent(url) { scope.async { extract(url) } }
        return try {
            task.await().media
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cache.remove(url)
            throw e
        }
    }

    private suspend fun extract(url: String): Details {
        ready.await()
        val command = YoutubeDLRequest(url).apply {
            addOption("--dump-single-json")
            addOption("--no-playlist")
            addOption("--no-warnings")
        }
        val json = YoutubeDL.getInstance().execute(command).out
        val info = JSONObject(json)
        fun text(o: JSONObject, key: String) = if (o.isNull(key)) "" else o.optString(key)
        fun size(o: JSONObject) = o.optLong("filesize").takeIf { it > 0 } ?: o.optLong("filesize_approx")

        val list = info.optJSONArray("formats")
        val formats = (0 until (list?.length() ?: 0)).map { list!!.getJSONObject(it) }
        val audio = formats.filter { text(it, "vcodec") == "none" }.maxOfOrNull { size(it) } ?: 0L
        val qualities = formats.filter { it.optInt("height") > 0 && text(it, "vcodec") != "none" }
            .groupBy { it.optInt("height") }
            .map { (height, same) ->
                val video = same.maxOf { size(it) }
                Quality(height, if (video > 0) video + audio else 0L)
            }
            .sortedByDescending { it.height }
        val seconds = info.optDouble("duration", 0.0).toInt()
        val length = "%d:%02d".format(seconds / 60, seconds % 60)
        val media = MediaInfo(
            text(info, "title").ifEmpty { "Untitled" },
            "${text(info, "extractor_key")} - ${text(info, "uploader")}\n$length",
            text(info, "thumbnail").ifEmpty { null },
            qualities,
            seconds
        )
        return Details(media, json)
    }

    override suspend fun download(request: DownloadRequest, onProgress: (Float, String) -> Unit): Unit = withContext(Dispatchers.IO) {
        cancelled = false
        pausing = false
        ready.await()
        if (cancelled) throw StoppedException(pausing)
        val id = UUID.randomUUID().toString()
        val temp = tempFolder(request).apply { mkdirs() }
        val saved = cache[request.url]?.takeIf { it.isCompleted }?.let { runCatching { it.await() }.getOrNull() }
        val infoFile = File(context.cacheDir, "$id.info.json")
        saved?.let { infoFile.writeText(it.json) }
        fun build(reuse: Boolean) = (if (reuse) YoutubeDLRequest(emptyList<String>()) else YoutubeDLRequest(request.url)).apply {
            if (reuse) addOption("--load-info-json", infoFile.absolutePath)
            addOption("--no-mtime")
            addOption("--concurrent-fragments", "4")
            addOption("--no-playlist")
            addOption("-o", "${temp.absolutePath}/%(title).100B.%(ext)s")
            // Title, artist, date and so on, saved inside the file
            addOption("--embed-metadata")
            // WAV files can't hold a cover picture
            if (!(request.audioOnly && request.audioFormat == "wav")) {
                addOption("--embed-thumbnail")
                addOption("--convert-thumbnails", "jpg")
            }
            if (request.audioOnly) {
                addOption("-x")
                addOption("--audio-format", request.audioFormat)
                if (request.audioFormat == "mp3") addOption("--audio-quality", "320K")
            } else {
                val limit = if (request.height > 0) "[height<=${request.height}]" else ""
                addOption("-f", "bv*$limit+ba/b$limit/b")
                addOption("-S", "res,vcodec:h264,acodec:m4a")
                addOption("--merge-output-format", "mp4")
            }
            if (request.start.isNotBlank() || request.end.isNotBlank()) {
                addOption("--download-sections", "*${request.start.ifBlank { "0" }}-${request.end.ifBlank { "inf" }}")
            }
        }
        try {
            currentId = id
            fun run(reuse: Boolean) =
                YoutubeDL.getInstance().execute(build(reuse), id) { progress, _, line -> onProgress(progress, line) }
            try {
                run(saved != null)
            } catch (e: Exception) {
                if (saved == null || cancelled) throw e
                // Saved links can expire, so read the page again
                cache.remove(request.url)
                run(false)
            }
            val target = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "UNIVID")
            target.mkdirs()
            val media = setOf("mp4", "mkv", "webm", "mov", "mp3", "m4a", "wav")
            temp.listFiles()?.filter { it.extension.lowercase() in media }?.forEach { file ->
                var out = File(target, file.name)
                if (out.exists()) out = File(target, "${System.currentTimeMillis()}_${file.name}")
                file.copyTo(out)
                MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), null, null)
                dao.insert(DownloadEntity(title = file.name, path = out.absolutePath))
            }
        } catch (e: Exception) {
            if (cancelled) throw StoppedException(pausing)
            throw e
        } finally {
            currentId = null
            if (!pausing) temp.deleteRecursively()
            infoFile.delete()
        }
    }

    override fun pause() {
        pausing = true
        stop()
    }

    override fun cancel() {
        pausing = false
        stop()
    }

    override fun discard(request: DownloadRequest) {
        tempFolder(request).deleteRecursively()
    }

    private fun stop() {
        cancelled = true
        currentId?.let { YoutubeDL.getInstance().destroyProcessById(it) }
    }
}