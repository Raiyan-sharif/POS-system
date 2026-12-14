package com.supperpos.core.printing

import com.supperpos.core.common.UuidV7
import com.supperpos.core.model.PrinterConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PrintJobStatus {
    QUEUED,
    PRINTING,
    SUCCEEDED,
    FAILED
}

data class PrintJobSnapshot(
    val id: String,
    val title: String,
    val printerName: String,
    val status: PrintJobStatus,
    val attempts: Int,
    val maxAttempts: Int,
    val lastError: String? = null
)

private data class QueuedPrintPayload(
    val id: String,
    val title: String,
    val printer: PrinterConfig,
    val bytes: ByteArray,
    val maxAttempts: Int
)

@Singleton
class PrintQueueManager internal constructor(
    private val sender: PrinterSender,
    dispatcher: CoroutineDispatcher,
    private val retryDelaysMs: List<Long>
) {

    @Inject
    constructor(router: PrinterTransportRouter) : this(
        sender = router,
        dispatcher = Dispatchers.IO,
        retryDelaysMs = listOf(500L, 1500L, 3000L)
    )

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val payloads = linkedMapOf<String, QueuedPrintPayload>()
    private val _jobs = MutableStateFlow<List<PrintJobSnapshot>>(emptyList())
    val jobs: StateFlow<List<PrintJobSnapshot>> = _jobs.asStateFlow()

    fun enqueue(
        title: String,
        printer: PrinterConfig,
        bytes: ByteArray,
        copies: Int = 1,
        maxAttempts: Int = 3
    ): String {
        val jobId = UuidV7.generate()
        val combinedBytes = if (copies <= 1) {
            bytes
        } else {
            ByteArray(bytes.size * copies).also { dest ->
                repeat(copies) { idx ->
                    System.arraycopy(bytes, 0, dest, idx * bytes.size, bytes.size)
                }
            }
        }
        val payload = QueuedPrintPayload(jobId, title, printer, combinedBytes, maxAttempts.coerceAtLeast(1))
        synchronized(payloads) {
            payloads[jobId] = payload
        }
        _jobs.update { current ->
            listOf(
                PrintJobSnapshot(
                    id = jobId,
                    title = title,
                    printerName = printer.name,
                    status = PrintJobStatus.QUEUED,
                    attempts = 0,
                    maxAttempts = payload.maxAttempts
                )
            ) + current
        }
        scope.launch { executeWithRetry(payload) }
        return jobId
    }

    fun retry(jobId: String) {
        val payload = synchronized(payloads) { payloads[jobId] } ?: return
        updateJob(jobId) { it.copy(status = PrintJobStatus.QUEUED, attempts = 0, lastError = null) }
        scope.launch { executeWithRetry(payload) }
    }

    fun clearCompleted() {
        _jobs.update { list -> list.filterNot { it.status == PrintJobStatus.SUCCEEDED } }
    }

    private suspend fun executeWithRetry(payload: QueuedPrintPayload) {
        var attempt = 0
        var lastError: String? = null
        while (attempt < payload.maxAttempts) {
            attempt++
            updateJob(payload.id) { it.copy(status = PrintJobStatus.PRINTING, attempts = attempt, lastError = null) }
            val result = sender.send(payload.printer, payload.bytes)
            if (result.isSuccess) {
                updateJob(payload.id) {
                    it.copy(status = PrintJobStatus.SUCCEEDED, attempts = attempt, lastError = null)
                }
                return
            }
            lastError = result.exceptionOrNull()?.message ?: "Printer send failed"
            if (attempt < payload.maxAttempts) {
                val backoff = retryDelaysMs.getOrElse(attempt - 1) { retryDelaysMs.lastOrNull() ?: 1000L }
                if (backoff > 0L) delay(backoff)
            }
        }
        updateJob(payload.id) {
            it.copy(status = PrintJobStatus.FAILED, attempts = attempt, lastError = lastError)
        }
    }

    private fun updateJob(id: String, transform: (PrintJobSnapshot) -> PrintJobSnapshot) {
        _jobs.update { list -> list.map { job -> if (job.id == id) transform(job) else job } }
    }
}
