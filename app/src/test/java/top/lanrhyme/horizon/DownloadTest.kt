package top.lanrhyme.horizon

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class DownloadTest {
    @Test fun fileFiltersMatchFinalNamesCategoryAndStatus() {
        val guide = Download("one", "application/octet-stream", state = DownloadState.Saved)
        guide.displayName = "Safari 指南.PDF"
        assertTrue(FileFilter.Pdf.matches(guide, "  safari  "))
        assertFalse(FileFilter.Unfinished.matches(guide, ""))
        assertFalse(FileFilter.Images.matches(guide, ""))
        val photo = Download("湖泊", "image/jpeg", state = DownloadState.Interrupted)
        assertTrue(FileFilter.Images.matches(photo, "湖"))
        assertTrue(FileFilter.Unfinished.matches(photo, ""))
        assertFalse(FileFilter.All.matches(photo, "指南"))
    }

    @Test fun filtersNeverDiscloseAPrivateFileNameOrMimeType() {
        val file = Download("report.pdf", "application/pdf", privateMode = true)
        assertTrue(FileFilter.All.matches(file, ""))
        assertFalse(FileFilter.All.matches(file, "report"))
        assertFalse(FileFilter.Pdf.matches(file, ""))
    }

    @Test fun namesStayInsideDocumentAndKeepExtensions() {
        assertEquals("report.pdf", downloadName("..\\..\\report\u202e.pdf"))
        assertEquals("Horizon", downloadName("/..."))
        val long = downloadName("letter".repeat(20) + ".pdf")
        assertTrue(long.endsWith(".pdf"))
        assertEquals(96, long.length)
    }

    @Test fun lengthIsNotComparedAgainstCompressedOrChunkedStreams() {
        val headers = mapOf("content-length" to "4294967296")
        assertEquals(4294967296L, downloadLength(headers))
        assertNull(downloadLength(headers + ("content-encoding" to "gzip")))
        assertNull(downloadLength(headers + ("transfer-encoding" to "chunked")))
        assertNull(downloadLength(mapOf("content-length" to "-1")))
    }

    @Test fun completeAndUnknownLengths() = runBlocking {
        val bytes = ByteArray(160_127) { it.toByte() }
        val destination = ByteArrayOutputStream()
        assertEquals(bytes.size.toLong(), copyDownload(bytes.inputStream(), destination, null) {})
        assertArrayEquals(bytes, destination.toByteArray())
        assertEquals(0L, copyDownload(ByteArray(0).inputStream(), destination, 0L) {})
    }

    @Test(expected = EOFException::class) fun interruptedStreamsAreNotReportedAsSaved() {
        runBlocking { copyDownload(byteArrayOf(1).inputStream(), ByteArrayOutputStream(), 2L) {} }
    }

    @Test fun cancellationDuringReadStopsWrites() = runBlocking {
        val output = ByteArrayOutputStream()
        val worker = launch {
            val source = object : ByteArrayInputStream(ByteArray(20)) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    cancel()
                    return super.read(b, off, len)
                }
            }
            copyDownload(source, output, null) {}
        }
        worker.join()
        assertTrue(worker.isCancelled)
        assertEquals(0, output.size())
    }
}
