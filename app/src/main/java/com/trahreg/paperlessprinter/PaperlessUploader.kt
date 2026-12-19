package com.trahreg.paperlessprinter

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer
import okio.ForwardingSink
import okio.buffer
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class PaperlessApiException(message: String, val retryable: Boolean = false) : IOException(message)

class PaperlessUploader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .writeTimeout(2, TimeUnit.MINUTES)
        .build()

    fun testConnection(settings: ServerSettings) {
        val request = apiRequest(settings, "/api/documents/?page_size=1").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw responseError(response.code, response.message)
        }
    }

    fun upload(
        settings: ServerSettings,
        file: File,
        title: String,
        onProgress: (Int) -> Unit = {},
    ) {
        require(file.isFile) { "The document is no longer available." }
        val mimeType = when (file.extension.lowercase()) {
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "txt" -> "text/plain"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            else -> "application/octet-stream"
        }
        val requestBody = object : RequestBody() {
            private val delegate = file.asRequestBody(mimeType.toMediaTypeOrNull())

            override fun contentType() = delegate.contentType()
            override fun contentLength() = delegate.contentLength()

            override fun writeTo(sink: okio.BufferedSink) {
                var written = 0L
                val countingSink = object : ForwardingSink(sink) {
                    override fun write(source: Buffer, byteCount: Long) {
                        super.write(source, byteCount)
                        written += byteCount
                        val total = contentLength()
                        if (total > 0) onProgress((written * 100 / total).toInt())
                    }
                }
                val bufferedSink = countingSink.buffer()
                delegate.writeTo(bufferedSink)
                bufferedSink.flush()
            }
        }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("document", file.name, requestBody)
            .addFormDataPart("title", title)

        val correspondent = settings.correspondent.takeIf(String::isNotBlank)
            ?.let { findObjectId(settings, "/api/correspondents/", it) }
        correspondent?.let { multipart.addFormDataPart("correspondent", it.toString()) }

        val documentType = settings.documentType.takeIf(String::isNotBlank)
            ?.let { findObjectId(settings, "/api/document_types/", it) }
        documentType?.let { multipart.addFormDataPart("document_type", it.toString()) }

        settings.createdDate.takeIf(String::isNotBlank)?.let { date ->
            val parsed = runCatching { java.time.LocalDate.parse(date) }.getOrElse {
                throw PaperlessApiException("Created date must use YYYY-MM-DD format.")
            }
            multipart.addFormDataPart("created", "${parsed}T00:00:00Z")
        }

        settings.defaultTags.forEach { tag ->
            val id = findObjectId(settings, "/api/tags/", tag)
            multipart.addFormDataPart("tags", id.toString())
        }

        val request = apiRequest(settings, "/api/documents/post_document/")
            .post(multipart.build())
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw responseError(response.code, response.message)
        }
    }

    private fun findObjectId(settings: ServerSettings, endpoint: String, name: String): Int {
        var next: String? = endpoint + "?page_size=100"
        while (next != null) {
            val request = apiRequest(settings, next).get().build()
            val page = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw responseError(response.code, response.message)
                JSONObject(response.body?.string().orEmpty())
            }
            val results = page.optJSONArray("results")
            for (index in 0 until (results?.length() ?: 0)) {
                val item = results?.getJSONObject(index) ?: continue
                if (item.optString("name").equals(name, ignoreCase = true)) {
                    return item.getInt("id")
                }
            }
            val nextValue = page.opt("next")
            next = if (nextValue == null || nextValue == JSONObject.NULL) null else nextValue.toString()
                .takeIf(String::isNotBlank)?.let { value ->
                    val base = settings.serverUrl.trimEnd('/').toHttpUrl()
                    val url = base.resolve(value)
                        ?: throw PaperlessApiException("Paperless returned an invalid metadata page URL.")
                    if (url.scheme != base.scheme || url.host != base.host || url.port != base.port) {
                        throw PaperlessApiException("Paperless returned a metadata URL on a different server.")
                    }
                    url.encodedPath + url.encodedQuery?.let { "?$it" }.orEmpty()
                }
        }
        throw PaperlessApiException("Paperless has no matching metadata entry named \"$name\".")
    }

    private fun apiRequest(settings: ServerSettings, path: String): Request.Builder {
        require(settings.serverUrl.startsWith("http://") || settings.serverUrl.startsWith("https://")) {
            "Enter a server URL beginning with http:// or https://."
        }
        validateToken(settings.apiToken)?.let { throw PaperlessApiException(it) }
        val base = settings.serverUrl.trimEnd('/')
        val url = if (path.startsWith("http://") || path.startsWith("https://")) path else "$base$path"
        return Request.Builder()
            .url(url)
            .header("Authorization", "Token ${settings.apiToken.trim()}")
            .header("Accept", "application/json")
    }

    companion object {
        /** Returns a user-facing problem description, or null if the token looks valid. */
        fun validateToken(token: String): String? {
            val trimmed = token.trim()
            if (trimmed.isEmpty()) return "Enter your Paperless API token in settings."
            val badIndex = trimmed.indexOfFirst { !it.isLetterOrDigit() }
            if (badIndex >= 0) {
                return "The API token contains an invalid character '${trimmed[badIndex]}' at position " +
                    "${badIndex + 1}. A Paperless token is 40 letters/numbers with no dashes or spaces — " +
                    "re-copy it from Paperless (Profile → API token)."
            }
            if (trimmed.length != 40) {
                return "The API token is ${trimmed.length} characters; Paperless tokens are exactly 40. " +
                    "Check for missing or extra characters."
            }
            return null
        }
    }

    private fun responseError(code: Int, message: String): IOException = when (code) {
        401, 403 -> PaperlessApiException("Paperless rejected the API token. Check your saved token.")
        404 -> PaperlessApiException("Paperless API endpoint was not found (HTTP $code).")
        else -> PaperlessApiException(
            "Paperless returned HTTP $code${message.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}",
            retryable = code == 429 || code >= 500,
        )
    }
}
