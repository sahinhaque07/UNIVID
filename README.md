# UNIVID

An Android app to download video and audio from a link, built with Kotlin and Jetpack Compose.

## Features

- Download video as MP4 and choose the quality
- Download audio as MP3 (320 kbps) or WAV
- Download only a part of a video using a start and end time
- Pause, resume or cancel a download
- Share a link from another app straight into UNIVID
- See your download history

Files are saved to `Download/UNIVID` on your phone.

**Coming soon:** Playlist to PDF, Capture, Settings

## Tech Stack

- Kotlin, Jetpack Compose (Material 3)
- [youtubedl-android](https://github.com/yausername/youtubedl-android) (yt-dlp + FFmpeg)
- Room for download history
- Koin for dependency injection

## Getting Started

**Requirements:** a recent version of Android Studio, and a device or emulator running Android 7.0 (API 24) or higher.

1. Clone the repository
   ```bash
   git clone https://github.com/sahinhaque07/UNIVID.git
   ```
2. Open the `UNIVID` folder in Android Studio
3. Wait for Gradle sync to finish
4. Click **Run**

An internet connection is needed. The first launch may take longer while the download engine updates.

## How to Use

1. Copy a link and paste it into the app
2. Select **Video** or **Audio**
3. Tap **Search**
4. Pick a quality and tap **Download**

## Disclaimer

Download only content that you own or have permission to download, and follow the terms of the website you use.