package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import com.example.data.engine.BitmapDecodeHelper
import com.example.data.engine.ComicPageSession
import com.example.data.local.ComicEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

sealed interface BookmarkThumbStatus {
    data object Loading : BookmarkThumbStatus
    data class Ready(val version: Long) : BookmarkThumbStatus
    data object Failed : BookmarkThumbStatus
}

class BookmarkThumbnailRepository(context: Context) {

    companion object {
        const val THUMB_WIDTH_PX = 180
        const val THUMB_HEIGHT_PX = 256
    }

    private val thumbDir = File(context.cacheDir, "bookmark_thumbs").apply {
        mkdirs()
        listFiles()?.forEach { file ->
            if (file.name.contains(".tmp.")) {
                file.delete()
            }
        }
    }

    private val maxMemoryKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 24L)
        .toInt()
        .coerceIn(4 * 1024, 12 * 1024)

    private val memoryCache = object : LruCache<String, Bitmap>(maxMemoryKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private val _thumbStates = MutableStateFlow<Map<String, BookmarkThumbStatus>>(emptyMap())
    val thumbStates: StateFlow<Map<String, BookmarkThumbStatus>> = _thumbStates.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightMutex = Mutex()
    private val inFlightKeys = HashSet<String>()
    private val renderSemaphore = Semaphore(2)
    private val versionCounter = AtomicLong(0L)

    fun cacheKeyFor(comic: ComicEntity, pageIndex: Int): String {
        return "${comic.uriString}|${comic.fileSize}|${comic.lastModified}|$pageIndex"
    }

    fun getCachedBitmap(comic: ComicEntity, pageIndex: Int): Bitmap? {
        return memoryCache.get(cacheKeyFor(comic, pageIndex))
    }

    fun ensureThumbnailLoaded(
        comic: ComicEntity,
        pageIndex: Int,
        sessionProvider: () -> ComicPageSession?
    ) {
        val key = cacheKeyFor(comic, pageIndex)
        if (memoryCache.get(key) != null) {
            if (_thumbStates.value[key] !is BookmarkThumbStatus.Ready) {
                setState(key, BookmarkThumbStatus.Ready(versionCounter.incrementAndGet()))
            }
            return
        }

        scope.launch {
            val shouldStart = inFlightMutex.withLock {
                if (key in inFlightKeys) {
                    false
                } else {
                    inFlightKeys.add(key)
                    true
                }
            }
            if (!shouldStart) return@launch

            try {
                if (memoryCache.get(key) != null) {
                    setState(key, BookmarkThumbStatus.Ready(versionCounter.incrementAndGet()))
                    return@launch
                }

                setState(key, BookmarkThumbStatus.Loading)

                renderSemaphore.withPermit {
                    val diskFile = webpFileFor(key)
                    if (diskFile.exists() && diskFile.length() > 0L) {
                        val fromDisk = BitmapDecodeHelper.decodeThumbnailFile(
                            file = diskFile,
                            targetWidthPx = THUMB_WIDTH_PX,
                            targetHeightPx = THUMB_HEIGHT_PX,
                            minWidthPx = 120,
                            minHeightPx = 160
                        )
                        if (fromDisk != null) {
                            memoryCache.put(key, fromDisk)
                            setState(key, BookmarkThumbStatus.Ready(versionCounter.incrementAndGet()))
                            return@withPermit
                        } else {
                            diskFile.delete()
                        }
                    }

                    val session = sessionProvider()
                    if (session == null) {
                        clearLoadingState(key)
                        return@withPermit
                    }

                    val rendered = session.renderThumbnail(
                        index = pageIndex,
                        targetWidthPx = THUMB_WIDTH_PX,
                        targetHeightPx = THUMB_HEIGHT_PX
                    )

                    if (rendered == null) {
                        if (sessionProvider() == null) {
                            clearLoadingState(key)
                        } else {
                            setState(key, BookmarkThumbStatus.Failed)
                        }
                        return@withPermit
                    }

                    runCatching { saveWebpAtomically(rendered, diskFile) }
                    memoryCache.put(key, rendered)
                    setState(key, BookmarkThumbStatus.Ready(versionCounter.incrementAndGet()))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                setState(key, BookmarkThumbStatus.Failed)
            } finally {
                inFlightMutex.withLock {
                    inFlightKeys.remove(key)
                }
            }
        }
    }

    fun evictThumbnail(comic: ComicEntity, pageIndex: Int) {
        val key = cacheKeyFor(comic, pageIndex)
        memoryCache.remove(key)
        _thumbStates.update { it - key }
        scope.launch {
            runCatching { webpFileFor(key).delete() }
        }
    }

    private fun saveWebpAtomically(bitmap: Bitmap, outFile: File) {
        val tmpOut = File(thumbDir, "${outFile.name}.tmp.${System.nanoTime()}")
        try {
            FileOutputStream(tmpOut).use { fos ->
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                val compressed = bitmap.compress(format, 80, fos)
                if (!compressed) throw IOException("WebP compression returned false")
                fos.flush()
            }
            if (!tmpOut.renameTo(outFile)) {
                tmpOut.copyTo(outFile, overwrite = true)
                tmpOut.delete()
            }
        } catch (t: Throwable) {
            tmpOut.delete()
            throw t
        }
    }

    private fun setState(key: String, status: BookmarkThumbStatus) {
        _thumbStates.update { current ->
            if (current[key] == status) current else current + (key to status)
        }
    }

    private fun clearLoadingState(key: String) {
        _thumbStates.update { current ->
            if (current[key] is BookmarkThumbStatus.Loading) current - key else current
        }
    }

    private fun webpFileFor(cacheKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(cacheKey.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }
        return File(thumbDir, "$hex.webp")
    }
}
