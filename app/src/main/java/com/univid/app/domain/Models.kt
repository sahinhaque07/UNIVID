package com.univid.app.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

data class Quality(val height: Int, val bytes: Long)
data class MediaInfo(val title: String, val details: String, val thumbnail: String?, val qualities: List<Quality>, val seconds: Int = 0)
data class DownloadItem(val title: String, val path: String)
data class DownloadRequest(val url: String, val audioOnly: Boolean, val height: Int, val start: String, val end: String, val audioFormat: String = "mp3")

sealed interface DownloadStatus {
    data object Idle : DownloadStatus
    data class Running(val progress: Float, val size: String = "", val eta: String = "") : DownloadStatus
    data class Paused(val last: Running, val request: DownloadRequest) : DownloadStatus
    data object Done : DownloadStatus
    data class Failed(val message: String) : DownloadStatus
}

// Thrown when the person pauses or cancels, so it isn't shown as an error
class StoppedException(val paused: Boolean) : Exception()

class DownloadTracker {
    val status = MutableStateFlow<DownloadStatus>(DownloadStatus.Idle)
}

interface DownloadRepository {
    val history: Flow<List<DownloadItem>>
    suspend fun fetchInfo(url: String): MediaInfo
    suspend fun download(request: DownloadRequest, onProgress: (Float, String) -> Unit)
    fun cancel()
    fun pause()
    fun discard(request: DownloadRequest)
}