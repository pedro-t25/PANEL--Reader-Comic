package com.example.data.engine

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.roundToInt

class PdfDocumentSession private constructor(
    private val fileDescriptor: ParcelFileDescriptor,
    private val pdfRenderer: PdfRenderer
) : ComicPageSession {

    @Volatile
    private var isClosed = false

    override val pageCount: Int
        get() = pdfRenderer.pageCount

    override suspend fun renderPage(index: Int, targetWidthPx: Int, zoomScale: Float): Bitmap? {
        if (isClosed || index !in 0 until pageCount) return null
        return withContext(Dispatchers.IO) {
            PdfRenderLock.mutex.withLock {
                if (isClosed) return@withLock null
                var page: PdfRenderer.Page? = null
                try {
                    page = pdfRenderer.openPage(index)
                    val safeWidth = targetWidthPx.coerceAtLeast(480)
                    val desiredWidth = (safeWidth * zoomScale.coerceIn(1f, 3f)).roundToInt()
                    val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)

                    var outWidth = desiredWidth.coerceAtMost(3200)
                    var outHeight = (outWidth * aspect).roundToInt().coerceAtLeast(1)
                    if (outHeight > 3600) {
                        outHeight = 3600
                        outWidth = (outHeight / aspect).roundToInt().coerceAtLeast(1)
                    }

                    val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                } catch (_: OutOfMemoryError) {
                    null
                } catch (_: Exception) {
                    null
                } finally {
                    try {
                        page?.close()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    override suspend fun renderThumbnail(index: Int, targetWidthPx: Int, targetHeightPx: Int): Bitmap? {
        if (isClosed || index !in 0 until pageCount) return null
        return withContext(Dispatchers.IO) {
            PdfRenderLock.mutex.withLock {
                if (isClosed) return@withLock null
                var page: PdfRenderer.Page? = null
                try {
                    page = pdfRenderer.openPage(index)
                    val reqW = targetWidthPx.coerceIn(120, 480)
                    val maxH = targetHeightPx.coerceIn(160, 720)
                    val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    var outW = reqW
                    var outH = (outW * aspect).roundToInt().coerceAtLeast(1)
                    if (outH > maxH) {
                        outH = maxH
                        outW = (outH / aspect).roundToInt().coerceAtLeast(1)
                    }
                    val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                } catch (_: OutOfMemoryError) {
                    null
                } catch (_: Exception) {
                    null
                } finally {
                    try {
                        page?.close()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    override suspend fun closeSafely() {
        isClosed = true
        withContext(Dispatchers.IO) {
            PdfRenderLock.mutex.withLock {
                closeResources()
            }
        }
    }

    override fun close() {
        isClosed = true
        closeResources()
    }

    private fun closeResources() {
        try {
            pdfRenderer.close()
        } catch (_: Exception) {
        }
        try {
            fileDescriptor.close()
        } catch (_: Exception) {
        }
    }

    companion object {
        fun open(contentResolver: ContentResolver, uri: Uri): PdfDocumentSession {
            val pfd = try {
                contentResolver.openFileDescriptor(uri, "r")
            } catch (e: SecurityException) {
                throw DocumentOpenException(DocumentErrorReason.ACCESS_DENIED, e)
            } catch (e: Exception) {
                throw DocumentOpenException(DocumentErrorReason.ACCESS_DENIED, e)
            } ?: throw DocumentOpenException(DocumentErrorReason.ACCESS_DENIED)

            return try {
                val renderer = PdfRenderer(pfd)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    pfd.close()
                    throw DocumentOpenException(DocumentErrorReason.EMPTY_ARCHIVE)
                }
                PdfDocumentSession(pfd, renderer)
            } catch (e: SecurityException) {
                try { pfd.close() } catch (_: Exception) {}
                throw DocumentOpenException(DocumentErrorReason.PASSWORD_PROTECTED, e)
            } catch (e: IOException) {
                try { pfd.close() } catch (_: Exception) {}
                throw DocumentOpenException(DocumentErrorReason.CORRUPT, e)
            } catch (e: DocumentOpenException) {
                throw e
            } catch (e: Exception) {
                try { pfd.close() } catch (_: Exception) {}
                throw DocumentOpenException(DocumentErrorReason.CORRUPT, e)
            }
        }
    }
}
