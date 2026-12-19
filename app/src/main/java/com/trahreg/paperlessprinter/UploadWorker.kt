package com.trahreg.paperlessprinter

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.Constraints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

class UploadWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val path = inputData.getString(KEY_FILE)
            ?: return@withContext Result.failure(errorData("Upload file is missing."))
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { File(path).name }
        val file = File(path)
        if (!file.isFile) return@withContext Result.failure(errorData("Upload file is no longer available."))

        try {
            val settings = SettingsRepository(applicationContext).load()
            PaperlessUploader().upload(settings, file, title) { percent ->
                setProgressAsync(
                    Data.Builder()
                        .putInt(KEY_PROGRESS, percent)
                        .putString(KEY_TITLE, title)
                        .build(),
                )
            }
            file.delete()
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(
                    applicationContext,
                    "\"$title\" uploaded to Paperless",
                    Toast.LENGTH_LONG,
                ).show()
            }
            Result.success(Data.Builder().putString(KEY_TITLE, title).build())
        } catch (error: PaperlessApiException) {
            if (error.retryable && runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                Result.failure(
                    errorData(
                        if (error.retryable) "Paperless is temporarily unavailable. Check the server and retry."
                        else error.message.orEmpty(),
                    ),
                )
            }
        } catch (error: IOException) {
            if (runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                Result.failure(errorData("Could not reach Paperless. Check the server and network, then retry."))
            }
        } catch (error: Exception) {
            Result.failure(errorData(error.message ?: "Unexpected upload error."))
        }
    }

    private fun errorData(message: String) =
        Data.Builder()
            .putString(KEY_ERROR, message)
            .putString(KEY_TITLE, inputData.getString(KEY_TITLE))
            .putString(KEY_FILE, inputData.getString(KEY_FILE))
            .build()

    companion object {
        const val TAG = "paperless_upload"
        const val KEY_FILE = "file_path"
        const val KEY_TITLE = "title"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        const val FILE_TAG_PREFIX = "paperless-upload-file:"
        const val MAX_RETRIES = 9

        fun enqueueUri(context: Context, uri: android.net.Uri, title: String): UUID {
            val directory = File(context.filesDir, "pending-uploads").apply { mkdirs() }
            val extension = title.substringAfterLast('.', "").lowercase()
                .filter(Char::isLetterOrDigit).take(12).ifBlank { "bin" }
            val stagingFile = File(directory, "${UUID.randomUUID()}.$extension")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    stagingFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IOException("Could not open the shared document.")
                return enqueueFile(context, stagingFile, title)
            } catch (error: Exception) {
                stagingFile.delete()
                throw error
            }
        }

        fun enqueueFile(context: Context, source: File, title: String, forceNew: Boolean = false): UUID {
            val directory = File(context.filesDir, "pending-uploads").apply { mkdirs() }
            val digest = MessageDigest.getInstance("SHA-256")
            source.inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            val file = File(directory, "$hash.${source.extension.ifBlank { "pdf" }}")
            val uniqueName = "upload-$hash"
            val workManager = WorkManager.getInstance(context)
            if (!forceNew) {
                val existing = workManager.getWorkInfosForUniqueWork(uniqueName).get()
                existing.firstOrNull { it.state == androidx.work.WorkInfo.State.SUCCEEDED }?.let {
                    if (source.absolutePath != file.absolutePath) source.delete()
                    if (file.exists()) file.delete()
                    return it.id
                }
            }
            if (source.absolutePath != file.absolutePath) {
                if (file.exists()) {
                    source.delete()
                } else if (!source.renameTo(file)) {
                    source.copyTo(file)
                    source.delete()
                }
            }
            val request = OneTimeWorkRequestBuilder<UploadWorker>()
                .setInputData(
                    Data.Builder()
                        .putString(KEY_FILE, file.absolutePath)
                        .putString(KEY_TITLE, title)
                        .build(),
                )
                .addTag(TAG)
                .addTag("$FILE_TAG_PREFIX${file.absolutePath}")
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            workManager.enqueueUniqueWork(
                if (forceNew) "$uniqueName-retry-${UUID.randomUUID()}" else uniqueName,
                ExistingWorkPolicy.KEEP,
                request,
            )
            return request.id
        }
    }
}
