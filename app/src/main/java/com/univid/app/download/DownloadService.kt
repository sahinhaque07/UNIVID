package com.univid.app.download

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.univid.app.data.AppSettings
import com.univid.app.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.android.ext.android.inject

class DownloadService : Service() {
    private val repository: DownloadRepository by inject()
    private val tracker: DownloadTracker by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = Mutex()
    private var pending = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("downloads", "Downloads", NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, 1, notification(0), type)

        val url = intent?.getStringExtra("url")
        if (url == null) {
            if (pending == 0) stopSelf()
            return START_NOT_STICKY
        }
        val request = DownloadRequest(
            url, intent.getBooleanExtra("audio", false), intent.getIntExtra("height", 0),
            intent.getStringExtra("start").orEmpty(), intent.getStringExtra("end").orEmpty(),
            intent.getStringExtra("format") ?: "mp3"
        )
        pending++
        scope.launch {
            queue.withLock {
                var current = DownloadStatus.Running(0f)
                tracker.status.value = current
                tracker.status.value = try {
                    var last = -1
                    repository.download(request) { progress, line ->
                        val percent = progress.toInt().coerceIn(0, 100)
                        current = read(line, percent, current)
                        tracker.status.value = current
                        if (percent != last) {
                            last = percent
                            getSystemService(NotificationManager::class.java).notify(1, notification(percent))
                        }
                    }
                    DownloadStatus.Done
                } catch (e: StoppedException) {
                    if (e.paused) DownloadStatus.Paused(current, request) else DownloadStatus.Idle
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    DownloadStatus.Failed(e.message ?: "Download failed")
                }
            }
            if (--pending == 0) {
                ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    // Turns a yt-dlp line such as "45.0% of ~9.80MiB at 1.20MiB/s ETA 00:05" into card text
    private fun read(line: String, percent: Int, old: DownloadStatus.Running): DownloadStatus.Running {
        val match = PROGRESS.find(line) ?: return old.copy(progress = percent / 100f)
        val (number, unit, speed, eta) = match.destructured
        val total = (number.toDoubleOrNull() ?: 0.0) * when (unit) {
            "GiB" -> 1024.0
            "KiB" -> 1.0 / 1024
            else -> 1.0
        }
        var size = "%.1f MB / %.1f MB".format(total * percent / 100, total)
        if (speed.isNotEmpty()) size += " - " + speed.replace("iB", "B")
        return DownloadStatus.Running(percent / 100f, size, if (eta.isEmpty()) "" else "$eta remaining")
    }

    private fun notification(percent: Int): Notification = NotificationCompat.Builder(this, "downloads")
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle("UNIVID is downloading")
        .setProgress(100, percent, percent == 0)
        .setOnlyAlertOnce(true)
        .build()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private val PROGRESS =
            Regex("""of\s+~?\s*([\d.]+)(KiB|MiB|GiB)(?:\s+at\s+([\d.]+[KMG]?i?B/s))?(?:.*?ETA\s+([\d:]+))?""")

        fun start(context: Context, r: DownloadRequest) {
            // A paused download stays paused, so it can be resumed later on Wi-Fi
            if (AppSettings.blocksDownload(context)) {
                Toast.makeText(context, "Wi-Fi Only is on. Connect to Wi-Fi or change it in Settings", Toast.LENGTH_LONG).show()
                return
            }
            ContextCompat.startForegroundService(
                context,
                Intent(context, DownloadService::class.java).putExtra("url", r.url).putExtra("audio", r.audioOnly)
                    .putExtra("height", r.height).putExtra("start", r.start).putExtra("end", r.end)
                    .putExtra("format", r.audioFormat)
            )
        }
    }
}