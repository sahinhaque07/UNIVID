package com.univid.app.download

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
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
                tracker.status.value = DownloadStatus.Running(0f)
                tracker.status.value = try {
                    var last = -1
                    repository.download(request) {
                        val percent = it.toInt().coerceIn(0, 100)
                        if (percent != last) {
                            last = percent
                            tracker.status.value = DownloadStatus.Running(percent / 100f)
                            getSystemService(NotificationManager::class.java).notify(1, notification(percent))
                        }
                    }
                    DownloadStatus.Done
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
        fun start(context: Context, r: DownloadRequest) = ContextCompat.startForegroundService(
            context,
            Intent(context, DownloadService::class.java).putExtra("url", r.url).putExtra("audio", r.audioOnly)
                .putExtra("height", r.height).putExtra("start", r.start).putExtra("end", r.end)
                .putExtra("format", r.audioFormat)
        )
    }
}