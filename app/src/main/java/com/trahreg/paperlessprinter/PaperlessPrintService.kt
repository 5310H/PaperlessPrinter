package com.trahreg.paperlessprinter

import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PaperlessPrintService : PrintService() {
    private val executor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val workIds = ConcurrentHashMap<String, java.util.UUID>()

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession = PaperlessDiscoverySession()

    override fun onPrintJobQueued(printJob: PrintJob) {
        if (!printJob.start()) return
        executor.execute { uploadPrintJob(printJob) }
    }

    override fun onRequestCancelPrintJob(printJob: PrintJob) {
        workIds.remove(printJob.id.toString())?.let {
            WorkManager.getInstance(this).cancelWorkById(it)
        }
        printJob.cancel()
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }

    private fun uploadPrintJob(job: PrintJob) {
        val name = job.info.label?.takeIf(String::isNotBlank) ?: "Printed document"
        val source = File(cacheDir, "print-${job.id}.pdf")
        try {
            val descriptor = job.document.data
                ?: throw IllegalStateException("Android did not provide the rendered PDF.")
            android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                source.outputStream().use { output -> input.copyTo(output) }
            }
            if (job.isCancelled) {
                source.delete()
                return
            }
            val workId = UploadWorker.enqueueFile(this, source, name)
            workIds[job.id.toString()] = workId
            val manager = WorkManager.getInstance(this)
            while (!job.isCancelled) {
                val info = manager.getWorkInfoById(workId).get(2, TimeUnit.MINUTES)
                    ?: throw IllegalStateException("Could not read the upload status.")
                val percent = info.progress.getInt(UploadWorker.KEY_PROGRESS, -1)
                if (percent >= 0) mainHandler.post { if (!job.isCancelled) job.setProgress(percent / 100f) }
                when (info.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        mainHandler.post { if (!job.isCancelled) job.complete() }
                        return
                    }
                    WorkInfo.State.FAILED -> {
                        val error = info.outputData.getString(UploadWorker.KEY_ERROR) ?: "Paperless upload failed."
                        mainHandler.post { if (!job.isCancelled) job.fail(error) }
                        return
                    }
                    WorkInfo.State.CANCELLED -> {
                        mainHandler.post { if (!job.isCancelled) job.fail("Upload was cancelled.") }
                        return
                    }
                    else -> Thread.sleep(1000)
                }
            }
        } catch (error: Exception) {
            mainHandler.post { if (!job.isCancelled) job.fail(error.message ?: "Could not upload the printed document.") }
        } finally {
            workIds.remove(job.id.toString())
        }
    }

    private inner class PaperlessDiscoverySession : PrinterDiscoverySession() {
        private val printerId: PrinterId
            get() = generatePrinterId("paperless-printer")

        private fun printer(): PrinterInfo {
            val capabilities = PrinterCapabilitiesInfo.Builder(printerId)
                .addMediaSize(PrintAttributes.MediaSize.ISO_A4, true)
                .addMediaSize(PrintAttributes.MediaSize.NA_LETTER, false)
                .addResolution(PrintAttributes.Resolution("default", "Default", 300, 300), true)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .setColorModes(
                    PrintAttributes.COLOR_MODE_COLOR or PrintAttributes.COLOR_MODE_MONOCHROME,
                    PrintAttributes.COLOR_MODE_MONOCHROME,
                )
                .build()
            return PrinterInfo.Builder(printerId, getString(R.string.print_service_name), PrinterInfo.STATUS_IDLE)
                .setDescription(getString(R.string.print_service_description))
                .setCapabilities(capabilities)
                .build()
        }

        override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
            addPrinters(listOf(printer()))
        }

        override fun onStopPrinterDiscovery() = Unit

        override fun onValidatePrinters(printerIds: MutableList<PrinterId>) {
            if (printerIds.contains(printerId)) addPrinters(listOf(printer()))
        }

        override fun onStartPrinterStateTracking(printerId: PrinterId) {
            if (printerId == this.printerId) addPrinters(listOf(printer()))
        }

        override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

        override fun onRequestCustomPrinterIcon(printerId: PrinterId) = Unit

        override fun onDestroy() = Unit
    }
}
