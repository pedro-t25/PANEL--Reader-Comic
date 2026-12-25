package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.engine.ArchiveFormatDetector
import com.example.data.local.AppDatabase
import com.example.data.local.ComicEntity
import com.example.data.local.PreferencesRepository
import com.example.data.repository.BookmarkThumbnailRepository
import com.example.data.repository.CoverRepository
import com.example.data.repository.LibraryRepository
import com.example.ui.about.AboutDonateScreen
import com.example.ui.components.BookTransitionData
import com.example.ui.components.BookTransitionOverlay
import com.example.ui.library.LibraryLoadingView
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.reader.ReaderScreen
import com.example.ui.reader.ReaderSessionState
import com.example.ui.reader.ReaderViewModel
import com.example.ui.theme.DayBackground
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.VinetaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ExternalOpenRequest(
    val uri: Uri,
    val eventId: Long
)

private data class AppDependencies(
    val preferencesRepository: PreferencesRepository,
    val libraryRepository: LibraryRepository
)

class MainActivity : ComponentActivity() {

    private val _appDependencies = MutableStateFlow<AppDependencies?>(null)
    private val _initialLibraryReady = MutableStateFlow(false)
    private val _splashTimedOut = MutableStateFlow(false)
    private val _externalOpenRequest = MutableStateFlow<ExternalOpenRequest?>(null)
    private var externalSeq = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        splashScreen.setKeepOnScreenCondition {
            !_splashTimedOut.value && (_appDependencies.value == null || !_initialLibraryReady.value)
        }

        enableEdgeToEdge()
        handleViewIntent(intent)

        lifecycleScope.launch {
            delay(1000L)
            _splashTimedOut.value = true
        }

        lifecycleScope.launch(Dispatchers.IO) {
            val prefs = PreferencesRepository(applicationContext)
            prefs.warmUpFromStorage()
            val initialLight = prefs.isLightTheme.value

            val db = AppDatabase.getInstance(applicationContext)
            val coverRepository = CoverRepository(
                context = applicationContext,
                onCoverPersisted = { uriString, coverPath, pageCount ->
                    db.comicDao().updateCoverResult(
                        uriString = uriString,
                        coverPath = coverPath,
                        failed = false,
                        totalPages = pageCount
                    )
                }
            )
            val bookmarkThumbnailRepository = BookmarkThumbnailRepository(applicationContext)
            val libRepo = LibraryRepository(
                context = applicationContext,
                comicDao = db.comicDao(),
                locationDao = db.locationDao(),
                bookmarkDao = db.bookmarkDao(),
                coverRepository = coverRepository,
                bookmarkThumbnailRepository = bookmarkThumbnailRepository
            )

            withContext(Dispatchers.Main) {
                applyWindowTheme(
                    isLightSystemBars = initialLight,
                    windowBackgroundArgb = if (initialLight) DayBackground.toArgb() else ObsidianBackground.toArgb()
                )
            }

            _appDependencies.value = AppDependencies(
                preferencesRepository = prefs,
                libraryRepository = libRepo
            )
        }

        setContent {
            val deps by _appDependencies.collectAsStateWithLifecycle()
            val currentDeps = deps

            if (currentDeps == null) {
                VinetaTheme(isLightTheme = false) {
                    LibraryLoadingView()
                }
            } else {
                val isLightTheme by currentDeps.preferencesRepository.isLightTheme.collectAsStateWithLifecycle()
                val externalOpenRequest by _externalOpenRequest.asStateFlow().collectAsStateWithLifecycle()

                VinetaTheme(isLightTheme = isLightTheme) {
                    VinetaApp(
                        repository = currentDeps.libraryRepository,
                        preferencesRepository = currentDeps.preferencesRepository,
                        isLightTheme = isLightTheme,
                        externalOpenRequest = externalOpenRequest,
                        onExternalRequestHandled = { _externalOpenRequest.value = null },
                        resolveExternalComic = { uri -> buildExternalComicEntity(uri) },
                        onInitialLibraryReady = { _initialLibraryReady.value = true },
                        onSystemBarStateChanged = { useLightSystemBars, windowBackgroundArgb ->
                            applyWindowTheme(
                                isLightSystemBars = useLightSystemBars,
                                windowBackgroundArgb = windowBackgroundArgb
                            )
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val dataUri = intent.data ?: return
            externalSeq += 1L
            _externalOpenRequest.value = ExternalOpenRequest(uri = dataUri, eventId = externalSeq)
        }
    }

    private fun buildExternalComicEntity(uri: Uri): ComicEntity {
        var displayName: String? = null
        var fileSize = 0L
        try {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) fileSize = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
        }

        val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Documento"
        val finalName = displayName?.takeIf { it.isNotBlank() } ?: fallbackName
        val detectedFormat = ArchiveFormatDetector.detectDisplayFormatFromFileName(finalName)
            ?: when (contentResolver.getType(uri)?.lowercase()) {
                "application/pdf" -> "PDF"
                "application/vnd.comicbook+zip", "application/x-cbz", "application/zip" -> "CBZ"
                "application/vnd.comicbook-rar", "application/x-cbr", "application/x-rar-compressed" -> "CBR"
                else -> "PDF"
            }

        return ComicEntity(
            uriString = uri.toString(),
            title = finalName.substringBeforeLast('.').ifBlank { finalName },
            fileName = finalName,
            relativeFolder = "",
            format = detectedFormat,
            fileSize = fileSize,
            lastModified = 0L,
            folderUri = ""
        )
    }

    private fun applyWindowTheme(
        isLightSystemBars: Boolean,
        windowBackgroundArgb: Int
    ) {
        window.setBackgroundDrawable(ColorDrawable(windowBackgroundArgb))
        val barStyle = if (isLightSystemBars) {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )
    }
}

@Composable
fun VinetaApp(
    repository: LibraryRepository,
    preferencesRepository: PreferencesRepository,
    isLightTheme: Boolean = false,
    externalOpenRequest: ExternalOpenRequest? = null,
    onExternalRequestHandled: () -> Unit = {},
    resolveExternalComic: (Uri) -> ComicEntity = { uri ->
        ComicEntity(
            uriString = uri.toString(),
            title = uri.lastPathSegment ?: "Documento",
            fileName = uri.lastPathSegment ?: "documento",
            relativeFolder = "",
            format = "PDF",
            fileSize = 0L,
            lastModified = 0L,
            folderUri = ""
        )
    },
    onInitialLibraryReady: () -> Unit = {},
    onSystemBarStateChanged: (Boolean, Int) -> Unit = { _, _ -> }
) {
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(repository, preferencesRepository)
    )
    val readerViewModel: ReaderViewModel = viewModel(
        factory = ReaderViewModel.Factory(repository, preferencesRepository)
    )

    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val coverStates by libraryViewModel.coverStates.collectAsStateWithLifecycle()
    val readerState by readerViewModel.sessionState.collectAsStateWithLifecycle()
    val isMangaMode by readerViewModel.isMangaMode.collectAsStateWithLifecycle()
    val nightLightPercent by readerViewModel.nightLightPercent.collectAsStateWithLifecycle()
    val bookmarkedPages by readerViewModel.bookmarkedPages.collectAsStateWithLifecycle()
    val bookmarkThumbStates by readerViewModel.bookmarkThumbStates.collectAsStateWithLifecycle()

    LaunchedEffect(libraryState.isLoading) {
        if (!libraryState.isLoading) {
            onInitialLibraryReady()
        }
    }

    val coverBoundsRegistry = remember { mutableStateMapOf<String, Rect>() }
    var activeComic by remember { mutableStateOf<ComicEntity?>(null) }
    var bookTransition by remember { mutableStateOf<BookTransitionData?>(null) }
    var showAboutScreen by remember { mutableStateOf(false) }

    val isReaderVisible = activeComic != null && readerState !is ReaderSessionState.Idle
    val useLightSystemBars = isLightTheme && !isReaderVisible && !showAboutScreen
    val targetWindowBg = when {
        showAboutScreen -> AndroidColor.BLACK
        isLightTheme -> DayBackground.toArgb()
        else -> ObsidianBackground.toArgb()
    }
    LaunchedEffect(useLightSystemBars, targetWindowBg) {
        onSystemBarStateChanged(useLightSystemBars, targetWindowBg)
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        libraryViewModel.onFolderSelected(uri)
    }

    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenWidthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1080)

        LaunchedEffect(externalOpenRequest?.eventId) {
            val request = externalOpenRequest ?: return@LaunchedEffect
            val existing = repository.getComicByUri(request.uri.toString())
            val comicToOpen = existing ?: resolveExternalComic(request.uri)
            bookTransition = null
            activeComic = comicToOpen
            readerViewModel.openComic(comicToOpen, screenWidthPx)
            onExternalRequestHandled()
        }

        LibraryScreen(
            uiState = libraryState,
            isLightTheme = isLightTheme,
            coverStates = coverStates,
            coverCacheKeyProvider = { comic -> repository.coverRepository.cacheKeyFor(comic) },
            bitmapProvider = { comic -> repository.coverRepository.getCachedBitmap(comic) },
            onEnsureCoverLoaded = { comic, w, h -> libraryViewModel.ensureCoverLoaded(comic, w, h) },
            onUpdateCoverPriorities = { visible, neighbors, w, h ->
                libraryViewModel.updateCoverPriorities(visible, neighbors, w, h)
            },
            onPickFolder = { folderPickerLauncher.launch(null) },
            onSelectLocation = { uri -> libraryViewModel.selectLocation(uri) },
            onRenameLocation = { uri, newName -> libraryViewModel.renameLocation(uri, newName) },
            onRemoveLocation = { uri -> libraryViewModel.removeLocation(uri) },
            onCarouselPageChanged = { uri, page -> libraryViewModel.onCarouselPageChanged(uri, page) },
            onRefresh = { libraryViewModel.refreshLibrary() },
            onSelectViewMode = { mode -> libraryViewModel.setViewMode(mode) },
            onToggleTheme = { libraryViewModel.toggleTheme() },
            onOpenComic = { comic, bounds ->
                if (bookTransition == null && activeComic == null) {
                    activeComic = comic
                    readerViewModel.openComic(comic, screenWidthPx)
                    bookTransition = BookTransitionData(
                        comic = comic,
                        sourceBounds = bounds ?: coverBoundsRegistry[comic.uriString],
                        isOpening = true
                    )
                }
            },
            onDismissError = { libraryViewModel.dismissError() },
            onTitleClick = { showAboutScreen = true },
            showFirstFolderHint = libraryState.showFirstFolderHint && !isReaderVisible && !showAboutScreen,
            onFirstFolderHintShown = { libraryViewModel.onFirstFolderHintShown() },
            onDismissFirstFolderHint = { libraryViewModel.dismissFirstFolderHint() },
            coverBoundsRegistry = coverBoundsRegistry
        )

        AnimatedVisibility(
            visible = showAboutScreen,
            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.97f, animationSpec = tween(180))
        ) {
            AboutDonateScreen(
                onBack = { showAboutScreen = false }
            )
        }

        val currentComic = activeComic
        if (currentComic != null && readerState !is ReaderSessionState.Idle) {
            ReaderScreen(
                sessionState = readerState,
                isMangaMode = isMangaMode,
                nightLightPercent = nightLightPercent,
                bookmarkedPages = bookmarkedPages,
                bookmarkThumbStates = bookmarkThumbStates,
                bookmarkThumbKeyProvider = { comic, page ->
                    readerViewModel.bookmarkThumbCacheKey(comic, page)
                },
                bookmarkBitmapProvider = { comic, page ->
                    readerViewModel.getBookmarkThumbnail(comic, page)
                },
                onEnsureBookmarkThumbnail = { comic, page ->
                    readerViewModel.ensureBookmarkThumbnailLoaded(comic, page)
                },
                onToggleBookmark = { page ->
                    readerViewModel.toggleBookmark(page)
                },
                onRemoveBookmark = { page ->
                    readerViewModel.removeBookmark(page)
                },
                onPageSelected = { page -> readerViewModel.onPageSelected(page) },
                onRequestHighRes = { page, zoom -> readerViewModel.requestZoomQuality(page, zoom) },
                onToggleMangaMode = { readerViewModel.toggleMangaMode() },
                onNightLightPercentChange = { percent, commitLastUsed ->
                    readerViewModel.setNightLightPercent(percent, rememberAsLastUsed = commitLastUsed)
                },
                onToggleNightLight = { readerViewModel.toggleNightLight() },
                onClose = {
                    if (bookTransition == null) {
                        val closingBounds = coverBoundsRegistry[currentComic.uriString]
                        readerViewModel.closeSession()
                        activeComic = null
                        bookTransition = BookTransitionData(
                            comic = currentComic,
                            sourceBounds = closingBounds,
                            isOpening = false
                        )
                    }
                }
            )
        }

        val currentTransition = bookTransition
        if (currentTransition != null) {
            BookTransitionOverlay(
                transition = currentTransition,
                coverStatus = coverStates[repository.coverRepository.cacheKeyFor(currentTransition.comic)],
                bitmapProvider = { comic -> repository.coverRepository.getCachedBitmap(comic) },
                onAnimationFinished = {
                    bookTransition = null
                }
            )
        }
    }
}
