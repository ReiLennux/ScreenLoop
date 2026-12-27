package org.screenloop.controller.upload

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import org.screenloop.controller.R
import org.screenloop.controller.data.ApiException
import org.screenloop.controller.data.ScreenRepository
import org.screenloop.controller.data.TvApiClient
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * WorkManager worker running in the foreground to stream selected videos to an Android TV
 * in resumable 4 MiB chunks with SHA-256 verification.
 *
 * Hilt crea la instancia con el repositorio de pantallas y el cliente de la API
 * inyectados desde `di/AppModule`.
 */
@HiltWorker
class VideoUploadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val screenRepository: ScreenRepository,
    private val apiClient: TvApiClient,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val screenId = inputData.getString(KEY_SCREEN_ID) ?: return Result.failure()
        val uriString = inputData.getString(KEY_VIDEO_URI) ?: return Result.failure()
        val customTitle = inputData.getString(KEY_VIDEO_TITLE).orEmpty()
        val videoId = inputData.getString(KEY_VIDEO_ID)
            ?: UUID.randomUUID().toString().replace("-", "").take(12)

        val screen = screenRepository.getScreen(screenId)
            ?: return Result.failure(
                workDataOf(KEY_ERROR to applicationContext.getString(R.string.upload_error_screen_not_found)),
            )

        val uri = Uri.parse(uriString)
        val (fileName, fileSize) = queryFileMeta(uri)
        if (fileSize <= 0L) {
            return Result.failure(
                workDataOf(KEY_ERROR to applicationContext.getString(R.string.upload_error_read_size)),
            )
        }

        val title = customTitle.ifBlank { fileName.substringBeforeLast('.') }
        Log.i(TAG, "Starting upload videoId=$videoId screen=$screenId file='$fileName' size=$fileSize")

        return try {
            ensureChannel()
            setForeground(createForegroundInfo(title, 0))
            val sha256 = computeSha256(uri)
            val result = apiClient.uploadVideoChunked(
                screen = screen,
                videoId = videoId,
                fileName = fileName,
                title = title,
                totalSize = fileSize,
                sha256 = sha256,
                openStreamAtOffset = { offset -> openStreamAt(uri, offset) },
                onProgress = { sent, total ->
                    val pct = ((sent * 100L) / total).toInt().coerceIn(0, 100)
                    setProgressAsync(
                        workDataOf(
                            KEY_PROGRESS to pct,
                            KEY_VIDEO_TITLE to title,
                        ),
                    )
                    setForegroundAsync(createForegroundInfo(title, pct))
                },
            )
            if (result.completed) {
                Log.i(TAG, "Upload completed videoId=$videoId title='$title'")
                releaseUriPermission(uri)
                Result.success(
                    workDataOf(
                        KEY_VIDEO_ID to videoId,
                        KEY_VIDEO_TITLE to title,
                    ),
                )
            } else {
                Log.w(TAG, "Upload not completed videoId=$videoId; scheduling retry")
                Result.retry()
            }
        } catch (e: ApiException) {
            val detail = buildString {
                if (e.errorCode != null) append("[${e.errorCode}] ")
                append(e.message ?: applicationContext.getString(R.string.upload_error_server))
            }
            Log.e(TAG, "Upload failed videoId=$videoId http=${e.httpCode} detail=$detail", e)
            if (e.httpCode in 500..599 && e.httpCode != 507 && runAttemptCount < 3) {
                Result.retry()
            } else {
                releaseUriPermission(uri)
                Result.failure(workDataOf(KEY_ERROR to detail))
            }
        } catch (e: IOException) {
            Log.e(TAG, "Upload network error videoId=$videoId", e)
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                releaseUriPermission(uri)
                Result.failure(
                    workDataOf(
                        KEY_ERROR to (e.message
                            ?: applicationContext.getString(R.string.upload_error_network)),
                    ),
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Upload unexpected error videoId=$videoId", e)
            releaseUriPermission(uri)
            Result.failure(
                workDataOf(
                    KEY_ERROR to (e.message ?: applicationContext.getString(
                        R.string.upload_error_unexpected,
                        e.javaClass.simpleName,
                    )),
                ),
            )
        }
    }

    private fun releaseUriPermission(uri: Uri) {
        runCatching {
            applicationContext.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun queryFileMeta(uri: Uri): Pair<String, Long> {
        var name = "video.mp4"
        var size = -1L
        applicationContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        if (size <= 0L) {
            applicationContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length > 0L) size = afd.length
            }
        }
        return name to size
    }

    private fun computeSha256(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        applicationContext.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        } ?: throw IOException(applicationContext.getString(R.string.upload_error_open_video))
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun openStreamAt(uri: Uri, offset: Long): InputStream {
        val stream = applicationContext.contentResolver.openInputStream(uri)
            ?: throw IOException(applicationContext.getString(R.string.upload_error_read_video))
        var remaining = offset
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped <= 0L) {
                if (stream.read() < 0) break
                remaining -= 1L
            } else {
                remaining -= skipped
            }
        }
        return stream
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.upload_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun createForegroundInfo(title: String, percent: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(applicationContext.getString(R.string.upload_notification_title, title))
            .setContentText(applicationContext.getString(R.string.upload_notification_progress, percent))
            .setProgress(100, percent, false)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val KEY_SCREEN_ID = "screen_id"
        const val KEY_VIDEO_URI = "video_uri"
        const val KEY_VIDEO_TITLE = "video_title"
        const val KEY_VIDEO_ID = "video_id"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"

        private const val TAG = "ScreenLoopUpload"
        private const val CHANNEL_ID = "screenloop_upload"
        private const val NOTIFICATION_ID = 2001

        fun buildInputData(
            screenId: String,
            videoUri: Uri,
            title: String,
            videoId: String = UUID.randomUUID().toString().replace("-", "").take(12),
        ): Data = workDataOf(
            KEY_SCREEN_ID to screenId,
            KEY_VIDEO_URI to videoUri.toString(),
            KEY_VIDEO_TITLE to title,
            KEY_VIDEO_ID to videoId,
        )
    }
}
