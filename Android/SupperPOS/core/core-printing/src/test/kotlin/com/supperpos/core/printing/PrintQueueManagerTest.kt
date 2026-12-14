package com.supperpos.core.printing

import com.supperpos.core.model.PrinterConfig
import com.supperpos.core.model.PrinterTransportType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PrintQueueManagerTest {

    private val testPrinter = PrinterConfig(
        id = "pr-1",
        businessId = "b1",
        branchId = "br1",
        name = "Counter LAN",
        transportType = PrinterTransportType.LAN,
        address = "192.168.1.50:9100",
        paperWidthMm = 80,
        isDefaultReceipt = true,
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun retriesTransientFailureAndCopiesPayload() = runBlocking {
        var calls = 0
        val receivedBytes = mutableListOf<ByteArray>()
        val sender = PrinterSender { _, bytes ->
            calls++
            receivedBytes += bytes
            if (calls == 1) Result.failure(IllegalStateException("Socket timeout")) else Result.success(Unit)
        }
        val manager = PrintQueueManager(sender, Dispatchers.Default, listOf(0L, 0L))

        val jobId = manager.enqueue("Receipt #1", testPrinter, byteArrayOf(1, 2, 3), copies = 2, maxAttempts = 3)
        val finished = awaitTerminalJob(manager, jobId)

        assertEquals(PrintJobStatus.SUCCEEDED, finished.status)
        assertEquals(2, finished.attempts)
        assertArrayEquals(byteArrayOf(1, 2, 3, 1, 2, 3), receivedBytes.last())
    }

    @Test
    fun marksFailedAfterMaxAttemptsAndSupportsManualRetryAndClear() = runBlocking {
        var shouldFail = true
        val sender = PrinterSender { _, _ ->
            if (shouldFail) Result.failure(IllegalStateException("Printer offline")) else Result.success(Unit)
        }
        val manager = PrintQueueManager(sender, Dispatchers.Default, listOf(0L, 0L))

        val jobId = manager.enqueue("Receipt #2", testPrinter, byteArrayOf(9, 8), maxAttempts = 2)
        val failed = awaitTerminalJob(manager, jobId)
        assertEquals(PrintJobStatus.FAILED, failed.status)
        assertEquals(2, failed.attempts)
        assertEquals("Printer offline", failed.lastError)

        shouldFail = false
        manager.retry(jobId)
        val recovered = awaitTerminalJob(manager, jobId)
        assertEquals(PrintJobStatus.SUCCEEDED, recovered.status)

        manager.clearCompleted()
        assertEquals(0, manager.jobs.value.size)
    }

    private suspend fun awaitTerminalJob(manager: PrintQueueManager, jobId: String): PrintJobSnapshot =
        withTimeout(3000L) {
            while (true) {
                val job = manager.jobs.value.firstOrNull { it.id == jobId }
                if (job != null && (job.status == PrintJobStatus.SUCCEEDED || job.status == PrintJobStatus.FAILED)) {
                    return@withTimeout job
                }
                delay(15L)
            }
            @Suppress("UNREACHABLE_CODE")
            error("Unreachable")
        }
}
