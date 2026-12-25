package com.univid.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.univid.app.domain.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class UiState(
    val url: String = "",
    val audioOnly: Boolean = false,
    val info: MediaInfo? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val download: DownloadStatus = DownloadStatus.Idle,
    val history: List<DownloadItem> = emptyList()
)

class HomeViewModel(private val repository: DownloadRepository, tracker: DownloadTracker) : ViewModel() {
    private val form = MutableStateFlow(UiState())
    val state = combine(form, tracker.status, repository.history) { f, d, h -> f.copy(download = d, history = h) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    fun onUrl(url: String) = form.update { it.copy(url = url, error = null) }
    fun setAudio(audio: Boolean) = form.update { it.copy(audioOnly = audio) }
    fun back() = form.update { it.copy(info = null) }
    fun cancel() = repository.cancel()

    fun search() {
        val url = form.value.url.trim()
        if (url.isEmpty()) {
            form.update { it.copy(error = "Paste a link first") }
            return
        }
        if (form.value.loading) return
        viewModelScope.launch {
            form.update { it.copy(loading = true, error = null) }
            try {
                val info = repository.fetchInfo(url)
                form.update { it.copy(info = info, loading = false) }
            } catch (e: Exception) {
                form.update { it.copy(error = e.message, loading = false) }
            }
        }
    }
}
