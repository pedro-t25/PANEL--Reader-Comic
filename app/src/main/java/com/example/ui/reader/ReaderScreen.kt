package com.example.ui.reader

import android.app.Activity
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.data.engine.DocumentErrorReason
import com.example.data.local.ComicEntity
import com.example.data.repository.BookmarkThumbStatus
import com.example.ui.theme.VinetaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

private data class BookmarkFeedbackBanner(
    val added: Boolean,
    val eventId: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    sessionState: ReaderSessionState,
    isMangaMode: Boolean,
    nightLightPercent: Int = 0,
    bookmarkedPages: List<Int> = emptyList(),
    bookmarkThumbStates: Map<String, BookmarkThumbStatus> = emptyMap(),
    bookmarkThumbKeyProvider: (ComicEntity, Int) -> String = { comic, page -> "${comic.uriString}|$page" },
    bookmarkBitmapProvider: (ComicEntity, Int) -> Bitmap? = { _, _ -> null },
    onEnsureBookmarkThumbnail: (ComicEntity, Int) -> Unit = { _, _ -> },
    onToggleBookmark: (Int) -> Boolean? = { null },
    onRemoveBookmark: (Int) -> Unit = {},
    onPageSelected: (Int) -> Unit,
    onRequestHighRes: (Int, Float) -> Unit,
    onToggleMangaMode: () -> Unit,
    onNightLightPercentChange: (Int, Boolean) -> Unit = { _, _ -> },
    onToggleNightLight: () -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler {
        onClose()
    }

    var hudVisible by remember { mutableStateOf(false) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var pendingDeleteBookmarkPage by remember { mutableStateOf<Int?>(null) }
    var feedbackBanner by remember { mutableStateOf<BookmarkFeedbackBanner?>(null) }
    var feedbackSeq by remember { mutableLongStateOf(0L) }

    val haptics = LocalHapticFeedback.current

    LaunchedEffect(feedbackBanner?.eventId) {
        if (feedbackBanner != null) {
            delay(1800)
            feedbackBanner = null
        }
    }

    // Manage immersive system bars cleanly
    val view = LocalView.current
    DisposableEffect(hudVisible, view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hudVisible) {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    VinetaTheme(isLightTheme = false) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("reader_screen")
        ) {
            when (sessionState) {
                is ReaderSessionState.Idle,
                is ReaderSessionState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { hudVisible = !hudVisible })
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.loading_document),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is ReaderSessionState.Error -> {
                    ReaderErrorView(
                        reason = sessionState.reason,
                        onBack = onClose
                    )
                }

                is ReaderSessionState.Ready -> {
                    val pagerState = rememberPagerState(
                        initialPage = sessionState.initialPage,
                        pageCount = { sessionState.totalPages }
                    )
                    val scope = rememberCoroutineScope()

                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.settledPage }
                            .distinctUntilChanged()
                            .collect { page ->
                                isCurrentPageZoomed = false
                                onPageSelected(page)
                            }
                    }

                    val nightLightColorFilter = remember(nightLightPercent) {
                        buildNightLightColorFilter(nightLightPercent)
                    }

                    HorizontalPager(
                        state = pagerState,
                        reverseLayout = isMangaMode,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = !isCurrentPageZoomed,
                        key = { index -> index },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("reader_pager")
                    ) { pageIndex ->
                        val bitmap = sessionState.loadedPages[pageIndex]
                        val isCurrent = pagerState.currentPage == pageIndex

                        ZoomableComicPage(
                            bitmap = bitmap,
                            pageIndex = pageIndex,
                            isCurrentPage = isCurrent,
                            pageColorFilter = nightLightColorFilter,
                            onToggleHud = { hudVisible = !hudVisible },
                            onLongPressBookmark = {
                                val added = onToggleBookmark(pageIndex)
                                if (added != null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    feedbackSeq += 1L
                                    feedbackBanner = BookmarkFeedbackBanner(
                                        added = added,
                                        eventId = feedbackSeq
                                    )
                                }
                            },
                            onZoomStateChanged = { zoomed ->
                                if (isCurrent) {
                                    isCurrentPageZoomed = zoomed
                                }
                            },
                            onRequestHighRes = { zoomScale ->
                                onRequestHighRes(pageIndex, zoomScale)
                            }
                        )
                    }

                    val currentPage = pagerState.currentPage
                    val isCurrentBookmarked = currentPage in bookmarkedPages

                    // Minimalist Top HUD Bar
                    AnimatedVisibility(
                        visible = hudVisible,
                        enter = fadeIn(tween(180)) + slideInVertically { -it },
                        exit = fadeOut(tween(180)) + slideOutVertically { -it },
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        ReaderTopBar(
                            title = sessionState.comic.title,
                            isMangaMode = isMangaMode,
                            bookmarkCount = bookmarkedPages.size,
                            nightLightPercent = nightLightPercent,
                            hudVisible = hudVisible,
                            onNightLightPercentChange = onNightLightPercentChange,
                            onToggleNightLight = onToggleNightLight,
                            onOpenBookmarks = { showBookmarksSheet = true },
                            onToggleMangaMode = onToggleMangaMode,
                            onBack = onClose
                        )
                    }

                    // Minimalist Bottom HUD Bar with page indicator, ribbon & slider
                    AnimatedVisibility(
                        visible = hudVisible,
                        enter = fadeIn(tween(180)) + slideInVertically { it },
                        exit = fadeOut(tween(180)) + slideOutVertically { it },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        ReaderBottomBar(
                            currentPage = currentPage,
                            totalPages = sessionState.totalPages,
                            isMangaMode = isMangaMode,
                            isCurrentPageBookmarked = isCurrentBookmarked,
                            bookmarkedPages = bookmarkedPages,
                            onSeekToPage = { targetPage ->
                                scope.launch {
                                    pagerState.scrollToPage(targetPage)
                                }
                            }
                        )
                    }

                    // Brief bookmark feedback pill (visible even when HUD is hidden)
                    AnimatedVisibility(
                        visible = feedbackBanner != null,
                        enter = fadeIn(tween(160)) + slideInVertically { it / 2 },
                        exit = fadeOut(tween(200)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = if (hudVisible) 108.dp else 28.dp)
                    ) {
                        feedbackBanner?.let { banner ->
                            BookmarkFeedbackPill(added = banner.added)
                        }
                    }

                    if (showBookmarksSheet) {
                        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                        BookmarksBottomSheet(
                            sheetState = sheetState,
                            comic = sessionState.comic,
                            bookmarkedPages = bookmarkedPages,
                            currentPage = currentPage,
                            thumbStates = bookmarkThumbStates,
                            thumbKeyProvider = bookmarkThumbKeyProvider,
                            bitmapProvider = bookmarkBitmapProvider,
                            onEnsureThumbnailLoaded = onEnsureBookmarkThumbnail,
                            onSelectPage = { page ->
                                showBookmarksSheet = false
                                scope.launch {
                                    pagerState.scrollToPage(page)
                                }
                            },
                            onRequestDelete = { page ->
                                pendingDeleteBookmarkPage = page
                            },
                            onDismiss = { showBookmarksSheet = false }
                        )
                    }

                    pendingDeleteBookmarkPage?.let { pageToDelete ->
                        RemoveBookmarkConfirmDialog(
                            pageIndex = pageToDelete,
                            onDismiss = { pendingDeleteBookmarkPage = null },
                            onConfirm = {
                                onRemoveBookmark(pageToDelete)
                                pendingDeleteBookmarkPage = null
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableComicPage(
    bitmap: Bitmap?,
    pageIndex: Int,
    isCurrentPage: Boolean,
    pageColorFilter: ColorFilter?,
    onToggleHud: () -> Unit,
    onLongPressBookmark: () -> Unit,
    onZoomStateChanged: (Boolean) -> Unit,
    onRequestHighRes: (Float) -> Unit
) {
    var scale by remember(pageIndex) { mutableFloatStateOf(1f) }
    var offset by remember(pageIndex) { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()

    val currentOnToggleHud by rememberUpdatedState(onToggleHud)
    val currentOnLongPressBookmark by rememberUpdatedState(onLongPressBookmark)

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && scale != 1f) {
            scale = 1f
            offset = Offset.Zero
        } else if (isCurrentPage) {
            onZoomStateChanged(scale > 1.02f)
        }
    }

    LaunchedEffect(scale) {
        if (isCurrentPage) {
            onZoomStateChanged(scale > 1.02f)
        }
        if (scale > 1.35f) {
            delay(160)
            onRequestHighRes(scale)
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val moveThresholdPx = minOf(
            with(density) { 8.dp.toPx() },
            androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop
        )
        val doubleTapSlopPx = with(density) { 48.dp.toPx() }

        fun clampOffset(targetOffset: Offset, targetScale: Float): Offset {
            if (targetScale <= 1.01f) return Offset.Zero
            val maxX = ((containerWidthPx * targetScale) - containerWidthPx) / 2f
            val maxY = ((containerHeightPx * targetScale) - containerHeightPx) / 2f
            return Offset(
                x = targetOffset.x.coerceIn(-maxX.coerceAtLeast(0f), maxX.coerceAtLeast(0f)),
                y = targetOffset.y.coerceIn(-maxY.coerceAtLeast(0f), maxY.coerceAtLeast(0f))
            )
        }

        fun performDoubleTapZoom(tapOffset: Offset) {
            scope.launch {
                val startScale = scale
                val endScale = if (startScale > 1.2f) 1f else 2.5f
                val startOffset = offset
                val endOffset = if (endScale == 1f) {
                    Offset.Zero
                } else {
                    val center = Offset(containerWidthPx / 2f, containerHeightPx / 2f)
                    val focalShift = (center - tapOffset) * (endScale - 1f)
                    clampOffset(focalShift, endScale)
                }

                val animScale = Animatable(startScale)
                val animOffset = Animatable(startOffset, Offset.VectorConverter)
                launch {
                    animScale.animateTo(
                        endScale,
                        tween(240, easing = FastOutSlowInEasing)
                    ) {
                        scale = value
                    }
                }
                launch {
                    animOffset.animateTo(
                        endOffset,
                        tween(240, easing = FastOutSlowInEasing)
                    ) {
                        offset = value
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(pageIndex, containerWidthPx, containerHeightPx) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        val deadline = SystemClock.uptimeMillis() + 600L
                        var longPressFired = false
                        var gestureInvalidated = false
                        var upPosition: Offset? = null

                        while (true) {
                            val remaining = deadline - SystemClock.uptimeMillis()
                            if (remaining <= 0L) {
                                longPressFired = true
                                break
                            }
                            val event = withTimeoutOrNull(remaining) {
                                awaitPointerEvent(PointerEventPass.Final)
                            }
                            if (event == null) {
                                longPressFired = true
                                break
                            }
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount > 1) {
                                gestureInvalidated = true
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == firstDown.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || change.isConsumed) {
                                gestureInvalidated = true
                                break
                            }
                            if (!change.pressed) {
                                upPosition = change.position
                                break
                            }
                            if ((change.position - downPos).getDistance() > moveThresholdPx) {
                                gestureInvalidated = true
                                break
                            }
                        }

                        if (longPressFired) {
                            currentOnLongPressBookmark()
                            // Consume remaining pointer release so tap/pager don't react
                            do {
                                val drain = awaitPointerEvent(PointerEventPass.Main)
                                drain.changes.forEach { it.consume() }
                            } while (drain.changes.any { it.pressed })
                        } else if (!gestureInvalidated && upPosition != null) {
                            val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                                var found: PointerInputChange? = null
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Final)
                                    val pressed = e.changes.filter { it.pressed }
                                    if (pressed.size > 1) {
                                        found = null
                                        break
                                    }
                                    val down = e.changes.firstOrNull { it.changedToDown() && !it.isConsumed }
                                    if (down != null) {
                                        found = down
                                        break
                                    }
                                    if (e.changes.any { it.isConsumed }) {
                                        found = null
                                        break
                                    }
                                }
                                found
                            }

                            if (secondDown == null) {
                                currentOnToggleHud()
                            } else if ((secondDown.position - downPos).getDistance() <= doubleTapSlopPx) {
                                // Double tap detected: wait for second finger up (never trigger long press)
                                val secondDownPos = secondDown.position
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Final)
                                    if (e.changes.count { it.pressed } > 1) {
                                        break
                                    }
                                    val c = e.changes.firstOrNull { it.id == secondDown.id }
                                        ?: e.changes.firstOrNull()
                                    if (c == null || c.isConsumed) {
                                        break
                                    }
                                    if (!c.pressed) {
                                        if ((c.position - secondDownPos).getDistance() <= moveThresholdPx) {
                                            performDoubleTapZoom(c.position)
                                        }
                                        break
                                    }
                                    if ((c.position - secondDownPos).getDistance() > moveThresholdPx) {
                                        break
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(pageIndex, containerWidthPx, containerHeightPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var wasPinching = false
                        do {
                            val event = awaitPointerEvent()
                            val pointerCount = event.changes.count { it.pressed }
                            if (pointerCount >= 2) {
                                wasPinching = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                val nextOffset = clampOffset(offset + panChange, nextScale)
                                scale = nextScale
                                offset = nextOffset
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pointerCount == 1 && (scale > 1.02f || wasPinching)) {
                                // Only pan when zoomed in; never allow accidental page swipe while zoomed
                                val panChange = event.calculatePan()
                                if (panChange != Offset.Zero) {
                                    offset = clampOffset(offset + panChange, scale)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (scale < 1.03f) {
                            scale = 1f
                            offset = Offset.Zero
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = stringResource(R.string.page_indicator, pageIndex + 1, pageIndex + 1),
                    contentScale = ContentScale.Fit,
                    colorFilter = pageColorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            } else {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@Composable
private fun BookmarkFeedbackPill(added: Boolean) {
    val bookmarkRed = VinetaTheme.extendedColors.bookmarkRibbon
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (added) bookmarkRed.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline
        ),
        shadowElevation = 6.dp,
        modifier = Modifier.testTag("bookmark_feedback_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (added) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                contentDescription = null,
                tint = if (added) bookmarkRed else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(
                    if (added) R.string.bookmark_added else R.string.bookmark_removed
                ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun buildNightLightColorFilter(percent: Int): ColorFilter? {
    val clamped = percent.coerceIn(0, 100)
    if (clamped == 0) return null
    val t = clamped / 100f
    // Warm orange-amber tint (reducing blue light) + subtle dimming while staying readable at 100%
    val redScale = 1f - 0.20f * t
    val greenScale = 1f - 0.45f * t
    val blueScale = 1f - 0.78f * t
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                redScale, 0f, 0f, 0f, 0f,
                0f, greenScale, 0f, 0f, 0f,
                0f, 0f, blueScale, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    title: String,
    isMangaMode: Boolean,
    bookmarkCount: Int,
    nightLightPercent: Int,
    hudVisible: Boolean,
    onNightLightPercentChange: (Int, Boolean) -> Unit,
    onToggleNightLight: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onToggleMangaMode: () -> Unit,
    onBack: () -> Unit
) {
    val bookmarkRed = VinetaTheme.extendedColors.bookmarkRibbon
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("reader_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )

                IconButton(
                    onClick = onOpenBookmarks,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("reader_bookmarks_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (bookmarkCount > 0) {
                                Badge(
                                    containerColor = bookmarkRed,
                                    contentColor = Color.White,
                                    modifier = Modifier.testTag("reader_bookmarks_badge")
                                ) {
                                    Text(
                                        text = bookmarkCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmarks,
                            contentDescription = stringResource(R.string.bookmarks_title),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                FilterChip(
                    selected = isMangaMode,
                    onClick = onToggleMangaMode,
                    label = {
                        Text(
                            text = stringResource(R.string.manga_mode),
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isMangaMode,
                        borderColor = Color.Transparent,
                        selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .testTag("manga_mode_toggle")
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )

            NightLightControlRow(
                nightLightPercent = nightLightPercent,
                hudVisible = hudVisible,
                onNightLightPercentChange = onNightLightPercentChange,
                onToggleNightLight = onToggleNightLight
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NightLightControlRow(
    nightLightPercent: Int,
    hudVisible: Boolean,
    onNightLightPercentChange: (Int, Boolean) -> Unit,
    onToggleNightLight: () -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(nightLightPercent.toFloat()) }
    var showPercentage by remember { mutableStateOf(false) }
    var feedbackSeq by remember { mutableLongStateOf(0L) }

    LaunchedEffect(nightLightPercent, isDragging) {
        if (!isDragging) {
            sliderValue = nightLightPercent.toFloat()
        }
    }

    LaunchedEffect(hudVisible) {
        if (!hudVisible) {
            isDragging = false
            showPercentage = false
        }
    }

    LaunchedEffect(isDragging, feedbackSeq) {
        if (isDragging) {
            showPercentage = true
        } else if (showPercentage) {
            delay(1000L)
            showPercentage = false
        }
    }

    val displayedPercent = sliderValue.roundToInt().coerceIn(0, 100)
    val isActive = displayedPercent > 0
    val percentAlpha by animateFloatAsState(
        targetValue = if (showPercentage) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "night_light_percent_alpha"
    )

    val sliderColors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)
    )
    val interactionSource = remember { MutableInteractionSource() }
    val sliderCd = stringResource(R.string.night_light_slider_cd)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 12.dp, bottom = 4.dp)
            .testTag("night_light_bar_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                onToggleNightLight()
                feedbackSeq += 1L
                showPercentage = true
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("night_light_toggle_button")
        ) {
            Icon(
                imageVector = if (isActive) Icons.Rounded.Bedtime else Icons.Outlined.Bedtime,
                contentDescription = stringResource(
                    if (isActive) R.string.night_light_disable else R.string.night_light_enable
                ),
                tint = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                },
                modifier = Modifier.size(20.dp)
            )
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Slider(
                value = sliderValue,
                onValueChange = { raw ->
                    isDragging = true
                    showPercentage = true
                    sliderValue = raw.coerceIn(0f, 100f)
                    onNightLightPercentChange(sliderValue.roundToInt().coerceIn(0, 100), false)
                },
                onValueChangeFinished = {
                    val committed = sliderValue.roundToInt().coerceIn(0, 100)
                    isDragging = false
                    feedbackSeq += 1L
                    onNightLightPercentChange(committed, true)
                },
                valueRange = 0f..100f,
                colors = sliderColors,
                interactionSource = interactionSource,
                thumb = {
                    SliderDefaults.Thumb(
                        interactionSource = interactionSource,
                        colors = sliderColors,
                        thumbSize = DpSize(4.dp, 22.dp)
                    )
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        colors = sliderColors,
                        drawStopIndicator = null,
                        thumbTrackGapSize = 4.dp,
                        modifier = Modifier.height(6.dp)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = sliderCd }
                    .testTag("night_light_slider")
            )
        }

        Box(
            modifier = Modifier
                .width(46.dp)
                .graphicsLayer { alpha = percentAlpha },
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = stringResource(R.string.night_light_percent, displayedPercent),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                modifier = Modifier.testTag("night_light_percent_label")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderBottomBar(
    currentPage: Int,
    totalPages: Int,
    isMangaMode: Boolean,
    isCurrentPageBookmarked: Boolean,
    bookmarkedPages: List<Int>,
    onSeekToPage: (Int) -> Unit
) {
    val bookmarkRed = VinetaTheme.extendedColors.bookmarkRibbon
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.page_indicator, currentPage + 1, totalPages),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.testTag("reader_page_counter")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isMangaMode) {
                        Text(
                            text = "← ${stringResource(R.string.manga_mode)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (isCurrentPageBookmarked) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmark,
                            contentDescription = stringResource(R.string.bookmarked_page_indicator),
                            tint = bookmarkRed,
                            modifier = Modifier
                                .size(20.dp)
                                .testTag("reader_bar_bookmark_ribbon")
                        )
                    }
                }
            }

            if (totalPages > 1) {
                Spacer(modifier = Modifier.height(4.dp))
                val sliderDirection = if (isMangaMode) LayoutDirection.Rtl else LayoutDirection.Ltr
                val sliderColors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)
                )
                CompositionLocalProvider(LocalLayoutDirection provides sliderDirection) {
                    Slider(
                        value = currentPage.toFloat(),
                        onValueChange = { value ->
                            onSeekToPage(value.roundToInt().coerceIn(0, totalPages - 1))
                        },
                        valueRange = 0f..(totalPages - 1).toFloat(),
                        colors = sliderColors,
                        track = { sliderState ->
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                SliderDefaults.Track(
                                    sliderState = sliderState,
                                    colors = sliderColors,
                                    drawStopIndicator = null,
                                    thumbTrackGapSize = 4.dp
                                )
                                if (bookmarkedPages.isNotEmpty()) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(16.dp)
                                    ) {
                                        val maxIndex = (totalPages - 1).coerceAtLeast(1).toFloat()
                                        val isRtl = layoutDirection == LayoutDirection.Rtl
                                        val edgeInset = 4.dp.toPx()
                                        val usableWidth = (size.width - edgeInset * 2f).coerceAtLeast(1f)
                                        val outerRadius = 4.2.dp.toPx()
                                        val innerRadius = 3.0.dp.toPx()
                                        val centerY = size.height / 2f

                                        for (pageIdx in bookmarkedPages) {
                                            if (pageIdx !in 0 until totalPages) continue
                                            val rawFraction = (pageIdx.toFloat() / maxIndex).coerceIn(0f, 1f)
                                            val visualFraction = if (isRtl) 1f - rawFraction else rawFraction
                                            val cx = edgeInset + visualFraction * usableWidth
                                            drawCircle(
                                                color = Color.White.copy(alpha = 0.92f),
                                                radius = outerRadius,
                                                center = Offset(cx, centerY)
                                            )
                                            drawCircle(
                                                color = bookmarkRed,
                                                radius = innerRadius,
                                                center = Offset(cx, centerY)
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reader_page_slider")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun BookmarksBottomSheet(
    sheetState: androidx.compose.material3.SheetState,
    comic: ComicEntity,
    bookmarkedPages: List<Int>,
    currentPage: Int,
    thumbStates: Map<String, BookmarkThumbStatus>,
    thumbKeyProvider: (ComicEntity, Int) -> String,
    bitmapProvider: (ComicEntity, Int) -> Bitmap?,
    onEnsureThumbnailLoaded: (ComicEntity, Int) -> Unit,
    onSelectPage: (Int) -> Unit,
    onRequestDelete: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val bookmarkRed = VinetaTheme.extendedColors.bookmarkRibbon
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
                .testTag("bookmarks_bottom_sheet")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.bookmarks_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (bookmarkedPages.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = bookmarkedPages.size.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (bookmarkedPages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.bookmarks_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .testTag("bookmarks_grid")
                ) {
                    items(bookmarkedPages, key = { it }) { pageIndex ->
                        val key = thumbKeyProvider(comic, pageIndex)
                        val thumbStatus = thumbStates[key]
                        val bitmap = remember(comic.uriString, comic.fileSize, comic.lastModified, pageIndex, thumbStatus) {
                            bitmapProvider(comic, pageIndex)
                        }

                        LaunchedEffect(comic.uriString, pageIndex, bitmap == null) {
                            if (bitmap == null && thumbStatus !is BookmarkThumbStatus.Failed) {
                                onEnsureThumbnailLoaded(comic, pageIndex)
                            }
                        }

                        val isCurrent = pageIndex == currentPage
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (isCurrent) 1.5.dp else 1.dp,
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { onSelectPage(pageIndex) },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onRequestDelete(pageIndex)
                                    }
                                )
                                .testTag("bookmark_item_$pageIndex")
                        ) {
                            Column(
                                modifier = Modifier.padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f / 1.42f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (bitmap != null) {
                                        val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                                        Image(
                                            bitmap = imageBitmap,
                                            contentDescription = stringResource(R.string.bookmark_page_label, pageIndex + 1),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else if (thumbStatus is BookmarkThumbStatus.Failed) {
                                        Icon(
                                            imageVector = Icons.Rounded.BrokenImage,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    // Red ribbon icon in top-left corner of thumbnail card
                                    Icon(
                                        imageVector = Icons.Rounded.Bookmark,
                                        contentDescription = null,
                                        tint = bookmarkRed,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(4.dp)
                                            .size(20.dp)
                                    )

                                    // Small 'x' button in top-right corner to remove bookmark
                                    Surface(
                                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .clickable { onRequestDelete(pageIndex) }
                                            .testTag("bookmark_delete_button_$pageIndex")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(
                                                    R.string.remove_bookmark_cd,
                                                    pageIndex + 1
                                                ),
                                                tint = MaterialTheme.colorScheme.onBackground,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.bookmark_page_label, pageIndex + 1),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoveBookmarkConfirmDialog(
    pageIndex: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.remove_bookmark_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(R.string.remove_bookmark_message, pageIndex + 1),
                style = MaterialTheme.typography.bodyLarge
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.remove_location),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.cancel),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}

@Composable
private fun ReaderErrorView(
    reason: DocumentErrorReason,
    onBack: () -> Unit
) {
    val messageRes = when (reason) {
        DocumentErrorReason.CORRUPT -> R.string.error_corrupt
        DocumentErrorReason.PASSWORD_PROTECTED -> R.string.error_password_protected
        DocumentErrorReason.UNSUPPORTED_FORMAT -> R.string.error_unsupported
        DocumentErrorReason.RAR5_UNSUPPORTED -> R.string.error_rar5_junrar
        DocumentErrorReason.EMPTY_ARCHIVE -> R.string.error_empty_archive
        DocumentErrorReason.ACCESS_DENIED -> R.string.error_access
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onBack,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Text(text = stringResource(R.string.back))
            }
        }
    }
}
