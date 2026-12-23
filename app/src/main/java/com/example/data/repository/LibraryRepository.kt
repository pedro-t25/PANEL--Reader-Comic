package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.engine.ArchiveFormatDetector
import com.example.data.engine.ComicPageSession
import com.example.data.engine.DetectedArchiveFormat
import com.example.data.engine.DocumentErrorReason
import com.example.data.engine.DocumentOpenException
import com.example.data.engine.NaturalOrderComparator
import com.example.data.engine.PdfDocumentSession
import com.example.data.engine.RarDocumentSession
import com.example.data.local.BookmarkDao
import com.example.data.local.BookmarkEntity
import com.example.data.local.ComicDao
import com.example.data.local.ComicEntity
import com.example.data.local.LocationDao
import com.example.data.local.LocationEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class AddLocationResult(
    val uriString: String,
    val isNew: Boolean
)

class LibraryRepository(
    private val context: Context,
    private val comicDao: ComicDao,
    private val locationDao: LocationDao,
    private val bookmarkDao: BookmarkDao,
    val coverRepository: CoverRepository,
    val bookmarkThumbnailRepository: BookmarkThumbnailRepository = BookmarkThumbnailRepository(context)
) {
    init {
        // Clean up any legacy temp files from earlier versions off the main thread
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            File(context.cacheDir, "active_session").deleteRecursively()
        }
    }

    fun observeLocations(): Flow<List<LocationEntity>> = locationDao.observeAllLocations()

    fun observeFolderFileCounts(): Flow<Map<String, Int>> {
        return comicDao.observeFolderFileCounts().map { counts ->
            counts.associate { it.folderUri to it.count }
        }
    }

    fun observeComics(folderUri: String): Flow<List<ComicEntity>> {
        return comicDao.observeComicsByFolder(folderUri).map { list ->
            list.sortedWith { a, b -> NaturalOrderComparator.compare(a.title, b.title) }
        }
    }

    fun observeAllComics(): Flow<Map<String, List<ComicEntity>>> {
        return comicDao.observeAllComics().map { list ->
            list.groupBy { it.folderUri }
                .mapValues { (_, items) ->
                    items.sortedWith { a, b -> NaturalOrderComparator.compare(a.title, b.title) }
                }
        }
    }

    suspend fun ensureInitialLocationsMigrated(legacySelectedUri: String?) = withContext(Dispatchers.IO) {
        val urisToEnsure = buildList {
            if (!legacySelectedUri.isNullOrBlank()) add(legacySelectedUri)
            comicDao.getDistinctFolderUris().forEach { uri ->
                if (uri.isNotBlank() && uri !in this) add(uri)
            }
        }
        if (urisToEnsure.isEmpty()) return@withContext

        var nextOrder = (locationDao.getMaxSortOrder() + 1).coerceAtLeast(0)
        for ((index, uriStr) in urisToEnsure.withIndex()) {
            if (locationDao.getLocationByUri(uriStr) == null) {
                val uri = Uri.parse(uriStr)
                val defaultName = resolveFolderDisplayName(uri)
                val sortOrder = if (index == 0 && nextOrder == 0) 0 else nextOrder++
                locationDao.insertIfAbsent(
                    LocationEntity(
                        uriString = uriStr,
                        displayName = defaultName,
                        sortOrder = sortOrder
                    )
                )
            }
        }
    }

    suspend fun addOrSelectLocation(treeUri: Uri): AddLocationResult = withContext(Dispatchers.IO) {
        takePersistablePermission(treeUri)
        val uriString = treeUri.toString()
        val existing = locationDao.getLocationByUri(uriString)
        if (existing != null) {
            return@withContext AddLocationResult(uriString = uriString, isNew = false)
        }

        val nextOrder = locationDao.getMaxSortOrder() + 1
        val displayName = resolveFolderDisplayName(treeUri)
        locationDao.insertIfAbsent(
            LocationEntity(
                uriString = uriString,
                displayName = displayName,
                sortOrder = nextOrder
            )
        )
        AddLocationResult(uriString = uriString, isNew = true)
    }

    suspend fun renameLocation(uriString: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        withContext(Dispatchers.IO) {
            locationDao.renameLocation(uriString, trimmed)
        }
    }

    suspend fun removeLocationFromApp(uriString: String): String? = withContext(Dispatchers.IO) {
        locationDao.deleteLocation(uriString)
        comicDao.deleteAllInFolder(uriString)
        try {
            context.contentResolver.releasePersistableUriPermission(
                Uri.parse(uriString),
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }
        locationDao.getAllLocations().firstOrNull()?.uriString
    }

    suspend fun updateCarouselIndex(uriString: String, index: Int) {
        withContext(Dispatchers.IO) {
            locationDao.updateCarouselIndex(uriString, index.coerceAtLeast(0))
        }
    }

    fun hasPersistedReadPermission(treeUri: Uri): Boolean {
        return context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == treeUri && perm.isReadPermission
        }
    }

    fun takePersistablePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: SecurityException) {
        }
    }

    suspend fun scanFolder(
        treeUri: Uri,
        forceRetryCovers: Boolean = false,
        scheduleBackgroundCovers: Boolean = true
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            if (!hasPersistedReadPermission(treeUri)) {
                return@withContext Result.failure(DocumentOpenException(DocumentErrorReason.ACCESS_DENIED))
            }

            val resolver = context.contentResolver
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)

            // Verify that the root folder still exists and is accessible (e.g., SD card mounted)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val rootExists = resolver.query(
                rootDocUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false

            if (!rootExists) {
                return@withContext Result.failure(DocumentOpenException(DocumentErrorReason.ACCESS_DENIED))
            }

            val existingMap = comicDao.getComicsByFolder(treeUri.toString())
                .associateBy { it.uriString }

            val discovered = mutableListOf<ComicEntity>()
            val visitedDirs = HashSet<String>()

            fun traverse(parentDocId: String, relativeFolder: String) {
                if (!visitedDirs.add(parentDocId)) return
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                )

                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: continue else continue
                        val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                        val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L

                        if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val nextRelative = if (relativeFolder.isEmpty()) displayName else "$relativeFolder/$displayName"
                            traverse(docId, nextRelative)
                        } else {
                            val format = ArchiveFormatDetector.detectDisplayFormatFromFileName(displayName)
                            if (format != null) {
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                val uriString = docUri.toString()
                                val prev = existingMap[uriString]
                                val unchanged = prev != null && prev.fileSize == size && prev.lastModified == lastMod
                                val cachedCover = coverRepository.getValidDiskCachePath(uriString, size, lastMod)

                                discovered.add(
                                    ComicEntity(
                                        uriString = uriString,
                                        title = displayName.substringBeforeLast('.').ifBlank { displayName },
                                        fileName = displayName,
                                        relativeFolder = relativeFolder,
                                        format = format,
                                        fileSize = size,
                                        lastModified = lastMod,
                                        coverPath = cachedCover,
                                        coverFailed = false,
                                        totalPages = if (unchanged) prev?.totalPages ?: 0 else 0,
                                        lastPage = prev?.lastPage ?: 0,
                                        folderUri = treeUri.toString()
                                    )
                                )
                            }
                        }
                    }
                }
            }

            traverse(rootDocId, "")

            if (discovered.isEmpty()) {
                comicDao.deleteAllInFolder(treeUri.toString())
            } else {
                comicDao.upsertAll(discovered)
                comicDao.deleteMissingInFolder(
                    folderUri = treeUri.toString(),
                    activeUris = discovered.map { it.uriString }
                )
            }

            val sortedForCovers = discovered.sortedWith { a, b ->
                NaturalOrderComparator.compare(a.title, b.title)
            }
            if (scheduleBackgroundCovers) {
                coverRepository.scheduleCovers(sortedForCovers, forceRetryFailed = forceRetryCovers)
            } else if (forceRetryCovers) {
                coverRepository.clearFailedStates(sortedForCovers)
            }
            Result.success(discovered.size)
        } catch (se: SecurityException) {
            Result.failure(DocumentOpenException(DocumentErrorReason.ACCESS_DENIED, se))
        } catch (e: Exception) {
            Result.failure(DocumentOpenException(DocumentErrorReason.ACCESS_DENIED, e))
        }
    }

    private fun resolveFolderDisplayName(treeUri: Uri): String {
        try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            context.contentResolver.query(
                rootDocUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val name = if (idx >= 0) cursor.getString(idx) else null
                    if (!name.isNullOrBlank()) return name
                }
            }
            val afterColon = rootDocId.substringAfter(':', rootDocId)
            val candidate = afterColon.trimEnd('/').substringAfterLast('/')
            if (candidate.isNotBlank()) return candidate
        } catch (_: Exception) {
        }
        return treeUri.lastPathSegment
            ?.substringAfter(':', treeUri.lastPathSegment ?: "")
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: "Carpeta"
    }

    suspend fun updateCoverMetadata(uriString: String, coverPath: String, pageCount: Int) {
        withContext(Dispatchers.IO) {
            comicDao.updateCoverResult(
                uriString = uriString,
                coverPath = coverPath,
                failed = false,
                totalPages = pageCount
            )
        }
    }

    suspend fun openSession(comic: ComicEntity): ComicPageSession = withContext(Dispatchers.IO) {
        val uri = Uri.parse(comic.uriString)
        val resolver = context.contentResolver
        val detected = ArchiveFormatDetector.detectFromUriOrThrow(resolver, uri)
        val lowerName = comic.fileName.lowercase()
        val extIsPdf = lowerName.endsWith(".pdf")
        val extIsArchive = lowerName.endsWith(".cbr") || lowerName.endsWith(".cbz")

        val session: ComicPageSession = when {
            detected == DetectedArchiveFormat.PDF || (detected == DetectedArchiveFormat.UNKNOWN && extIsPdf) -> {
                PdfDocumentSession.open(resolver, uri)
            }

            detected == DetectedArchiveFormat.ZIP ||
                detected == DetectedArchiveFormat.RAR4 ||
                detected == DetectedArchiveFormat.RAR5 ||
                detected == DetectedArchiveFormat.SEVEN_Z ||
                (detected == DetectedArchiveFormat.UNKNOWN && extIsArchive) -> {
                RarDocumentSession.open(resolver, uri)
            }

            else -> throw DocumentOpenException(DocumentErrorReason.UNSUPPORTED_FORMAT)
        }

        if (session.pageCount > 0 && session.pageCount != comic.totalPages) {
            comicDao.updateReadingProgress(
                uriString = comic.uriString,
                lastPage = comic.lastPage.coerceIn(0, session.pageCount - 1),
                totalPages = session.pageCount
            )
        }
        session
    }

    suspend fun updateReadingProgress(uriString: String, lastPage: Int, totalPages: Int) {
        withContext(Dispatchers.IO) {
            comicDao.updateReadingProgress(uriString, lastPage, totalPages)
        }
    }

    suspend fun getComicByUri(uriString: String): ComicEntity? = withContext(Dispatchers.IO) {
        comicDao.getComicByUri(uriString)
    }

    fun observeBookmarks(uriString: String): Flow<List<Int>> {
        return bookmarkDao.observeBookmarkedPages(uriString)
    }

    suspend fun addBookmark(uriString: String, pageIndex: Int) {
        withContext(Dispatchers.IO) {
            bookmarkDao.insert(BookmarkEntity(comicUri = uriString, pageIndex = pageIndex))
        }
    }

    suspend fun removeBookmark(uriString: String, pageIndex: Int) {
        withContext(Dispatchers.IO) {
            bookmarkDao.delete(comicUri = uriString, pageIndex = pageIndex)
        }
    }
}
