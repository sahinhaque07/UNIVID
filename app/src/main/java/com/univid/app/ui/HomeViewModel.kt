package com.univid.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.univid.app.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class Mode { VIDEO, AUDIO, PLAYLIST, CAPTURE }

data class UiState(
    val url: String = "",
    val mode: Mode? = null,
    val info: MediaInfo? = null,
    val open: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val download: DownloadStatus = DownloadStatus.Idle,
    val history: List<DownloadItem> = emptyList()
) {
    val audioOnly get() = mode == Mode.AUDIO
}

class HomeViewModel(
    private val repository: DownloadRepository,
    private val tracker: DownloadTracker
) : ViewModel() {
    private val form = MutableStateFlow(UiState())
    val state = combine(form, tracker.status, repository.history) { f, d, h -> f.copy(download = d, history = h) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    private var prefetch: Job? = null
    private var searching: Job? = null

    // Start reading the link as soon as it is pasted, before Search is tapped
    fun onUrl(url: String) {
        form.update { it.copy(url = url, error = null) }
        prefetch?.cancel()
        if (!url.trim().startsWith("http")) return
        prefetch = viewModelScope.launch {
            delay(600)
            try {
                repository.fetchInfo(url.trim())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Search will show the error
            }
        }
    }
    // The close button in the link box: back to a fresh home page
    fun reset() {
        prefetch?.cancel()
        searching?.cancel()
        form.value = UiState()
    }

    fun select(mode: Mode) = form.update { it.copy(mode = mode, error = null) }
    fun back() {
        searching?.cancel()
        form.update { it.copy(open = false, info = null, loading = false) }
    }
    fun pause() = repository.pause()

    fun cancel() {
        val status = tracker.status.value
        if (status is DownloadStatus.Paused) {
            repository.discard(status.request)
            tracker.status.value = DownloadStatus.Idle
        } else {
            repository.cancel()
        }
    }

    fun search() {
        val url = form.value.url.trim()
        if (url.isEmpty()) {
            form.update { it.copy(error = "Paste a link first") }
            return
        }
        val mode = form.value.mode
        if (mode == null || mode == Mode.PLAYLIST || mode == Mode.CAPTURE) {
            val message = if (mode == null) "Select one of the four options first" else "Coming soon"
            form.update { it.copy(error = message) }
            return
        }
        if (form.value.loading) return
        form.update { it.copy(open = true, info = null, loading = true, error = null) }
        searching = viewModelScope.launch {
            try {
                val info = repository.fetchInfo(url)
                form.update { it.copy(info = info, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                form.update { it.copy(open = false, error = e.message, loading = false) }
            }
        }
    }
}