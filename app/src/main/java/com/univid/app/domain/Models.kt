package com.univid.app.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

data class Quality(val height: Int, val bytes: Long)
data class MediaInfo(val title: String, val details: String, val thumbnail: String?, val qualities: List<Quality>, val seconds: Int = 0)
data class DownloadItem(val title: String, val path: String)
data class DownloadRequest(val url: String, val audioOnly: Boolean, val height: Int, val start: String, val end: String, val audioFormat: String = "mp3")

sealed interface DownloadStatus {
    data object Idle : DownloadStatus
    data class Running(val progress: Float) : DownloadStatus
    data object Done : DownloadStatus
    data class Failed(val message: String) : DownloadStatus
}

class DownloadTracker {
    val status = MutableStateFlow<DownloadStatus>(DownloadStatus.Idle)
}

interface DownloadRepository {
    val history: Flow<List<DownloadItem>>
    suspend fun fetchInfo(url: String): MediaInfo
    suspend fun download(request: DownloadRequest, onProgress: (Float) -> Unit)
    fun cancel()
}