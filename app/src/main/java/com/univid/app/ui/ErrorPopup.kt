package com.univid.app.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

private class FriendlyError(val title: String, val text: String)

// Turns a raw error (usually a long yt-dlp message) into plain words.
// Order matters: the specific reasons come before the general network ones
private fun friendly(raw: String): FriendlyError {
    fun has(vararg parts: String) = parts.any { raw.contains(it, ignoreCase = true) }
    return when {
        // The app's own messages
        raw == Messages.NO_LINK -> FriendlyError("No link yet", "Paste a video or audio link, then tap Search.")
        raw == Messages.NO_MODE -> FriendlyError("Pick an option", "Choose Video or Audio, then tap Search.")
        raw == Messages.SOON -> FriendlyError("Coming soon", "This feature isn't ready yet. Video and Audio work now.")
        raw == Messages.BAD_RANGE -> FriendlyError("Check the time range", "The end time must be after the start time.")

        has("Unsupported URL", "is not a valid URL") ->
            FriendlyError("This link won't work", "Check that you copied the full link to a video or audio page.")
        has("Private video", "video is private") ->
            FriendlyError("This video is private", "Only people the owner allows can open it. Try another link.")
        has("Sign in", "log in", "login required") ->
            FriendlyError("Sign-in needed", "The website wants you to sign in, which UNIVID can't do. Try another link.")
        has("in your country", "geo restrict", "geo-restrict") ->
            FriendlyError("Not available here", "This video is blocked in your region.")
        has("HTTP Error 429", "Too Many Requests") ->
            FriendlyError("Too many requests", "The website asked us to slow down. Wait a few minutes and try again.")
        has("Video unavailable", "HTTP Error 404", "has been removed") ->
            FriendlyError("Video not found", "It may have been deleted, or the link is wrong.")
        has("HTTP Error 403") ->
            FriendlyError("The website said no", "It refused this request. Wait a moment and try again.")
        has("Requested format is not available") ->
            FriendlyError("Quality not available", "Pick a different quality and try again.")
        has("No space left", "ENOSPC") ->
            FriendlyError("Phone storage is full", "Free up some space, then try again.")
        has("Permission denied", "EACCES", "EPERM") ->
            FriendlyError("Can't save the file", "Allow storage access for UNIVID in your phone's settings.")
        has("Unable to resolve host", "Failed to resolve", "getaddrinfo", "Network is unreachable",
            "timed out", "Connection refused", "Connection reset", "Unable to download") ->
            FriendlyError("Connection problem", "Check your internet connection and try again.")
        else -> FriendlyError("Something went wrong", "Please try again. If it keeps happening, try another link.")
    }
}

@Composable
fun ErrorPopup(raw: String, onClose: () -> Unit, onRetry: (() -> Unit)? = null) {
    val error = remember(raw) { friendly(raw) }
    var details by remember(raw) { mutableStateOf(false) }
    // The app's own messages have no technical details to show
    val technical = raw !in Messages.all
    val text = if (details) "${error.text}\n\n${raw.trim().takeLast(300)}" else error.text

    GlassDialog(error.title, text, onClose) {
        if (technical) TextButton({ details = !details }) {
            Text(if (details) "Hide details" else "Details", color = Color(0xFFB8B5C4))
        }
        TextButton(onClose) { Text(if (onRetry == null) "OK" else "Close", color = Color.White) }
        onRetry?.let { TextButton(it) { Text("Try again", color = Color(0xFFC9B8FF)) } }
    }
}