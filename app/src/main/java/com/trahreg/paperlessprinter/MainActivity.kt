package com.trahreg.paperlessprinter

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.android.material.color.DynamicColors
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {
    private val repository by lazy { SettingsRepository(this) }
    private lateinit var serverUrl: TextInputEditText
    private lateinit var apiToken: TextInputEditText
    private lateinit var tags: TextInputEditText
    private lateinit var correspondent: TextInputEditText
    private lateinit var documentType: TextInputEditText
    private lateinit var createdDate: TextInputEditText
    private lateinit var connectionStatus: TextView
    private lateinit var uploadList: LinearLayout
    private val dismissedUploads by lazy {
        getSharedPreferences("paperless_uploads", MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)

        val settings = repository.load()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(28), dp(24), dp(24))
        }
        val scroll = android.widget.ScrollView(this).apply { addView(root) }
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 28f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "Send documents to your Paperless-ngx server"
            textSize = 15f
            setPadding(0, dp(4), 0, dp(20))
        })

        serverUrl = addField(root, "Server URL", settings.serverUrl)
        apiToken = addField(root, "API token", settings.apiToken, secret = true)
        tags = addField(root, "Default tags (comma-separated)", settings.defaultTags.joinToString(", "))
        correspondent = addField(root, "Default correspondent (optional)", settings.correspondent)
        documentType = addField(root, "Default document type (optional)", settings.documentType)
        createdDate = addField(root, "Created date (YYYY-MM-DD, optional)", settings.createdDate)

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val saveButton = Button(this).apply {
            text = "Save settings"
            setOnClickListener {
                val settings = readSettings()
                val tokenProblem = PaperlessUploader.validateToken(settings.apiToken)
                if (tokenProblem != null) {
                    connectionStatus.text = tokenProblem
                } else {
                    runCatching { repository.save(settings) }
                        .onSuccess { connectionStatus.text = "Settings saved securely on this device." }
                        .onFailure { connectionStatus.text = it.message ?: "Could not save settings." }
                }
            }
        }
        val testButton = Button(this).apply {
            text = "Test connection"
            setOnClickListener { testConnection(this) }
        }
        buttons.addView(saveButton, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(testButton, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(buttons)
        connectionStatus = TextView(this).apply {
            text = "Print service: enable PaperlessPrinter in Android Settings > Connected devices > Printing."
            textSize = 14f
            setPadding(0, dp(8), 0, dp(20))
        }
        root.addView(connectionStatus)

        root.addView(TextView(this).apply {
            text = "Uploads"
            textSize = 21f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        uploadList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(uploadList)
        WorkManager.getInstance(this)
            .getWorkInfosByTagLiveData(UploadWorker.TAG)
            .observe(this) { infos -> renderUploads(infos) }
    }

    private fun addField(
        parent: LinearLayout,
        label: String,
        value: String,
        secret: Boolean = false,
    ): TextInputEditText {
        val layout = TextInputLayout(this).apply {
            hint = label
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            isEndIconVisible = false
        }
        val input = TextInputEditText(layout.context).apply {
            setText(value)
            if (secret) {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
        }
        layout.addView(input)
        parent.addView(layout, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(8)
        })
        return input
    }

    private fun readSettings() = ServerSettings(
        serverUrl = serverUrl.text?.toString().orEmpty(),
        apiToken = apiToken.text?.toString().orEmpty(),
        defaultTags = tags.text?.toString().orEmpty()
            .split(",").map(String::trim).filter(String::isNotEmpty),
        correspondent = correspondent.text?.toString().orEmpty(),
        documentType = documentType.text?.toString().orEmpty(),
        createdDate = createdDate.text?.toString().orEmpty(),
    )

    private fun testConnection(button: Button) {
        val settings = runCatching { readSettings() }.getOrElse {
            connectionStatus.text = it.message ?: "Enter valid settings."
            return
        }
        button.isEnabled = false
        connectionStatus.text = "Connecting…"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { PaperlessUploader().testConnection(settings) }
            }
            connectionStatus.text = result.fold(
                onSuccess = { "Connected to Paperless-ngx. Save settings to keep them." },
                onFailure = { it.message ?: "Connection failed." },
            )
            button.isEnabled = true
        }
    }

    private fun renderUploads(infos: List<WorkInfo>) {
        uploadList.removeAllViews()
        val visibleInfos = infos.filterNot { dismissedUploads.getBoolean(it.id.toString(), false) }
        if (visibleInfos.isEmpty()) {
            uploadList.addView(TextView(this).apply { text = "No uploads yet." })
            return
        }
        visibleInfos.sortedByDescending { it.runAttemptCount }.take(30).forEach { info ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(12))
            }
            val title = info.outputData.getString(UploadWorker.KEY_TITLE)
                ?: info.progress.getString(UploadWorker.KEY_TITLE)
                ?: "Document"
            val progress = info.progress.getInt(UploadWorker.KEY_PROGRESS, -1)
            val status = when (info.state) {
                WorkInfo.State.ENQUEUED -> "Waiting for network"
                WorkInfo.State.RUNNING -> if (progress >= 0) "Uploading: $progress%" else "Uploading…"
                WorkInfo.State.SUCCEEDED -> "Uploaded"
                WorkInfo.State.FAILED -> info.outputData.getString(UploadWorker.KEY_ERROR) ?: "Upload failed"
                WorkInfo.State.CANCELLED -> "Cancelled"
                WorkInfo.State.BLOCKED -> "Waiting"
            }
            item.addView(TextView(this).apply {
                text = "$title\n$status"
                textSize = 14f
            })
            if (info.state == WorkInfo.State.RUNNING) {
                item.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    if (progress >= 0) {
                        isIndeterminate = false
                        this.progress = progress
                    }
                })
            }
            if (info.state == WorkInfo.State.FAILED || info.state == WorkInfo.State.CANCELLED) {
                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                actions.addView(Button(this).apply {
                    text = "Retry"
                    setOnClickListener {
                        val path = uploadFilePath(info)
                        val file = path?.let(::File)
                        if (file != null && file.isFile) {
                            lifecycleScope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        UploadWorker.enqueueFile(
                                            this@MainActivity,
                                            file,
                                            title,
                                            forceNew = true,
                                        )
                                    }
                                }
                                result.onFailure {
                                    connectionStatus.text = it.message ?: "Could not retry upload."
                                }
                            }
                        } else {
                            connectionStatus.text = "The saved upload file is no longer available."
                        }
                    }
                })
                actions.addView(Button(this).apply {
                    text = "Dismiss"
                    setOnClickListener {
                        dismissedUploads.edit().putBoolean(info.id.toString(), true).apply()
                        val path = uploadFilePath(info)
                        val pending = File(filesDir, "pending-uploads").canonicalFile
                        val file = path?.let(::File)?.canonicalFile
                        if (file != null && file.parentFile == pending) file.delete()
                        WorkManager.getInstance(this@MainActivity).cancelWorkById(info.id)
                        uploadList.removeView(item)
                        if (uploadList.childCount == 0) {
                            uploadList.addView(TextView(this@MainActivity).apply { text = "No uploads yet." })
                        }
                    }
                })
                item.addView(actions)
            }
            uploadList.addView(item)
        }
    }

    private fun uploadFilePath(info: WorkInfo): String? =
        info.outputData.getString(UploadWorker.KEY_FILE)
            ?: info.tags.firstOrNull { it.startsWith(UploadWorker.FILE_TAG_PREFIX) }
                ?.removePrefix(UploadWorker.FILE_TAG_PREFIX)

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
