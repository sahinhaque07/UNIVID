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
import java.io.File
import java.util.UUID

class DownloadRepositoryImpl(private val context: Context, private val dao: DownloadDao) : DownloadRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var currentId: String? = null

    private val ready = scope.async {
        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)
        runCatching { YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE) }
        Unit
    }

    override val history = dao.observeAll().map { list -> list.map { DownloadItem(it.title, it.path) } }

    override suspend fun fetchInfo(url: String): MediaInfo = withContext(Dispatchers.IO) {
        ready.await()
        val info = YoutubeDL.getInstance().getInfo(url)
        val formats = info.formats.orEmpty()
        fun size(exact: Long, approx: Long) = if (exact > 0) exact else approx
        val audio = formats.filter { it.vcodec == "none" }
            .maxOfOrNull { size(it.fileSize, it.fileSizeApproximate) } ?: 0L
        val qualities = formats.filter { it.height > 0 && it.vcodec != "none" }
            .groupBy { it.height }
            .map { (height, list) ->
                val video = list.maxOf { size(it.fileSize, it.fileSizeApproximate) }
                Quality(height, if (video > 0) video + audio else 0L)
            }
            .sortedByDescending { it.height }
        val length = "%d:%02d".format(info.duration / 60, info.duration % 60)
        MediaInfo(
            info.title ?: "Untitled",
            "${info.extractorKey ?: ""} - ${info.uploader ?: ""}\n$length",
            info.thumbnail,
            qualities
        )
    }

    override suspend fun download(request: DownloadRequest, onProgress: (Float) -> Unit): Unit = withContext(Dispatchers.IO) {
        ready.await()
        val id = UUID.randomUUID().toString()
        val temp = File(context.getExternalFilesDir(null) ?: context.filesDir, "tmp/$id").apply { mkdirs() }
        val command = YoutubeDLRequest(request.url).apply {
            addOption("--no-mtime")
            addOption("--no-playlist")
            addOption("-o", "${temp.absolutePath}/%(title).100B [%(id)s].%(ext)s")
            if (request.audioOnly) {
                addOption("-x")
                addOption("--audio-format", "mp3")
            } else {
                val limit = if (request.height > 0) "[height<=${request.height}]" else ""
                addOption("-f", "bv*$limit+ba/b$limit/b")
                addOption("-S", "res,vcodec:h264,acodec:m4a")
                addOption("--merge-output-format", "mp4")
            }
            if (request.start.isNotBlank() || request.end.isNotBlank()) {
                addOption("--download-sections", "*${request.start.ifBlank { "0" }}-${request.end.ifBlank { "inf" }}")
                addOption("--force-keyframes-at-cuts")
            }
        }
        try {
            currentId = id
            YoutubeDL.getInstance().execute(command, id) { progress, _, _ -> onProgress(progress) }
            val target = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "UNIVID")
            target.mkdirs()
            temp.listFiles()?.forEach { file ->
                var out = File(target, file.name)
                if (out.exists()) out = File(target, "${System.currentTimeMillis()}_${file.name}")
                file.copyTo(out)
                MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), null, null)
                dao.insert(DownloadEntity(title = file.name, path = out.absolutePath))
            }
        } finally {
            currentId = null
            temp.deleteRecursively()
        }
    }

    override fun cancel() {
        currentId?.let { YoutubeDL.getInstance().destroyProcessById(it) }
    }
}
