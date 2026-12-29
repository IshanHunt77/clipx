package com.clipsave.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.util.Size
import android.widget.Toast
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Downloads links one at a time in the background, showing progress in a notification. */
class DownloadService : Service() {
    private class Job(val id: Int, val url: String) {
        @Volatile var cancelled = false
        val processId get() = "job-$id"

        /** "@name’s video", or "your Instagram video" when the link doesn't say whose it is. */
        val what = Links.account(url)?.let { "@$it’s video" } ?: "your ${Links.site(url)} video"
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val jobs = LinkedHashMap<Int, Job>() // main thread only

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            // Silent, but not low priority: some phones hide low-priority notifications, and Cancel with them.
            NotificationChannel(PROGRESS, "Download progress", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { setSound(null, null) }
        )
        notifications.createNotificationChannel(
            NotificationChannel(RESULT, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT)
        )
        notifications.deleteNotificationChannel("progress") // the low-priority one used up to 1.0.2
        worker.execute { workDir().deleteRecursively() } // leftovers from an interrupted run
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) {
            jobs[intent.getIntExtra(EXTRA_ID, 0)]?.let { job ->
                job.cancelled = true
                Thread { YoutubeDL.destroyProcessById(job.processId) }.start()
            }
            if (jobs.isEmpty()) stopSelf()
            return START_NOT_STICKY
        }
        val url = intent?.getStringExtra(EXTRA_URL)
        if (url == null) {
            if (jobs.isEmpty()) stopSelf()
            return START_NOT_STICKY
        }
        val job = Job(nextId++, url)
        jobs[job.id] = job
        if (jobs.size == 1) {
            // Some phones fold two notifications from one app together, which buries Cancel.
            notifications.cancel(SAVED, 0)
            notifications.cancel(RESULT, 0)
            startForeground(FOREGROUND_ID, progress(job, "Starting…", -1), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }
        worker.execute { run(job) }
        return START_NOT_STICKY
    }

    /** Android 15+ limits how long background downloads may run. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        jobs.values.forEach { it.cancelled = true }
        val ids = jobs.values.map { it.processId }
        Thread { ids.forEach { YoutubeDL.destroyProcessById(it) } }.start()
        stopSelf()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun run(job: Job) {
        val dir = File(workDir(), job.id.toString())
        try {
            if (job.cancelled) return
            show(job, "Getting ready…", -1)
            YoutubeDL.init(applicationContext)
            updateEngine(maxAge = TimeUnit.DAYS.toMillis(7))
            try {
                download(job, dir)
            } catch (e: Exception) {
                // Sites change often; a newer engine is the usual fix.
                if (job.cancelled || !updateEngine(maxAge = TimeUnit.HOURS.toMillis(1))) throw e
                dir.deleteRecursively()
                download(job, dir)
            }
            if (job.cancelled) return
            val files = dir.listFiles().orEmpty().filter { it.isFile && it.extension != "part" }.sortedBy { it.name }
            check(files.isNotEmpty()) { "No video could be found" }
            show(job, "Saving to gallery…", -1)
            val saved = files.mapNotNull { Gallery.find(this, ContentUris.parseId(Gallery.save(this, it))) }
            finished(job, saved)
        } catch (e: Exception) {
            if (!job.cancelled) {
                Log.e(TAG, "Download failed: ${job.url}", e)
                failed(job, explain(e.message.orEmpty()))
            }
        } finally {
            dir.deleteRecursively()
            main.post {
                jobs.remove(job.id)
                // Keep an error on screen; clear everything else.
                if (Downloads.status?.jobId != null) Downloads.update(null)
                if (jobs.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private fun download(job: Job, dir: File) {
        if (job.cancelled) return
        dir.mkdirs()
        show(job, "Finding the video…", -1)
        val request = YoutubeDLRequest(job.url)
            // Prefer the best ready-made MP4, which needs no conversion on the phone.
            .addOption("-f", "best[ext=mp4][protocol^=http]/best")
            // Instagram puts the account name in "channel"; X has no channel and puts it in "uploader_id".
            .addOption("-o", "${dir.absolutePath}/%(channel,uploader_id,extractor)s_%(id)s.%(ext)s")
            // Clip.who splits the file name at the last "_", which Instagram ids can contain.
            .addCommands(listOf("--replace-in-metadata", "id", "_", "-"))
            .addOption("--no-mtime")
            .addOption("--restrict-filenames")
            .addOption("--socket-timeout", "20")
        var last = -1
        YoutubeDL.execute(request, job.processId) { percent, _, _ ->
            val p = percent.toInt()
            if (p != last && p in 0..100) {
                last = p
                show(job, "Saving… $p%", p)
            }
        }
    }

    /** Returns true if a newer engine was installed. Failing to update never blocks a download. */
    private fun updateEngine(maxAge: Long): Boolean {
        val prefs = Prefs(this)
        if (System.currentTimeMillis() - prefs.lastEngineUpdate < maxAge) return false
        return try {
            val status = YoutubeDL.updateYoutubeDL(applicationContext)
            prefs.lastEngineUpdate = System.currentTimeMillis()
            status == YoutubeDL.UpdateStatus.DONE
        } catch (e: Exception) {
            Log.w(TAG, "Engine update failed", e)
            false
        }
    }

    private fun explain(error: String) = when {
        error.contains("No video", ignoreCase = true) -> "There's no video in this post"
        listOf("NSFW", "log in", "login", "protected", "authenticat", "cookies").any { error.contains(it, ignoreCase = true) } ->
            "This post is private or needs a login"
        listOf("resolve host", "No address associated", "timed out", "unreachable", "Connection").any { error.contains(it, ignoreCase = true) } ->
            "Check your internet connection and try again"
        error.contains("ENOSPC") || error.contains("No space left") -> "Your phone is out of storage"
        else -> "Something went wrong. Try again later"
    }

    private fun show(job: Job, text: String, percent: Int) {
        if (job.cancelled) return
        notifications.notify(FOREGROUND_ID, progress(job, text, percent))
        main.post { if (!job.cancelled) Downloads.update(Downloads.Status(text, percent, job.id)) }
    }

    private fun progress(job: Job, text: String, percent: Int): Notification {
        val cancel = PendingIntent.getService(this, job.id, cancelIntent(this, job.id), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, PROGRESS)
            .setSmallIcon(R.drawable.ic_download)
            .setColor(getColor(R.color.brand))
            .setContentTitle("Saving ${job.what}")
            .setContentText(text)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Cancel", cancel).build())
            .apply {
                if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            }
            .build()
    }

    private fun finished(job: Job, saved: List<Clip>) {
        val first = saved.firstOrNull() ?: throw IllegalStateException("The saved video is missing from the gallery")
        val title = first.who
        val text = if (saved.size == 1) "Video saved · ${first.length}" else "${saved.size} videos saved"
        val thumbnail = runCatching { contentResolver.loadThumbnail(first.uri, Size(800, 800), null) }.getOrNull()
        val app = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // One video opens straight in the player, with the app behind it for Back.
        val open = if (saved.size == 1) arrayOf(app, PlayerActivity.intent(this, first)) else arrayOf(app)
        result(job, SAVED, title, text, *open, picture = thumbnail)
    }

    private fun failed(job: Job, reason: String) {
        main.post { Downloads.update(Downloads.Status(reason)) }
        result(job, RESULT, "Couldn't save ${job.what}", reason, Intent(Intent.ACTION_VIEW, Uri.parse(job.url)))
    }

    private fun result(
        job: Job, tag: String, title: String, text: String, vararg open: Intent, picture: Bitmap? = null
    ) {
        val notification = Notification.Builder(this, RESULT)
            .setSmallIcon(R.drawable.ic_download)
            .setColor(getColor(R.color.brand))
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivities(this, job.id, open, PendingIntent.FLAG_IMMUTABLE))
        if (picture != null) {
            notification.setLargeIcon(picture)
            notification.style = Notification.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?)
        }
        // Only the newest of each stays; Recent has the rest.
        notifications.notify(tag, 0, notification.build())
        // Without notification permission, a toast is the only feedback available.
        if (!notifications.areNotificationsEnabled()) {
            main.post { Toast.makeText(this, "$title. $text", Toast.LENGTH_LONG).show() }
        }
    }

    private fun workDir() = File(cacheDir, "downloads")

    companion object {
        private const val TAG = "clipX"
        private const val PROGRESS = "progress_visible"
        private const val RESULT = "result"
        private const val SAVED = "saved"
        private const val FOREGROUND_ID = 1
        private const val CANCEL = "cancel"
        private const val EXTRA_URL = "url"
        private const val EXTRA_ID = "id"
        private var nextId = (System.currentTimeMillis() / 1000).toInt()

        private fun cancelIntent(context: Context, id: Int) =
            Intent(context, DownloadService::class.java).setAction(CANCEL).putExtra(EXTRA_ID, id)

        fun cancel(context: Context, id: Int) {
            context.startService(cancelIntent(context, id))
        }

        fun start(context: Context, url: String) {
            Prefs(context).lastLink = url
            context.startForegroundService(Intent(context, DownloadService::class.java).putExtra(EXTRA_URL, url))
        }
    }
}
