package com.example.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.engine.DocumentErrorReason
import com.example.data.engine.DocumentOpenException
import com.example.data.local.ComicEntity
import com.example.data.local.LibraryViewMode
import com.example.data.local.PreferencesRepository
import com.example.data.repository.CoverStatus
import com.example.data.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LocationItem(
    val uriString: String,
    val displayName: String,
    val fileCount: Int,
    val lastCarouselIndex: Int,
    val isAvailable: Boolean = true
)

data class LibraryUiState(
    val isLoading: Boolean = true,
    val locations: List<LocationItem> = emptyList(),
    val selectedLocationUri: String? = null,
    val comics: List<ComicEntity> = emptyList(),
    val comicsByFolder: Map<String, List<ComicEntity>> = emptyMap(),
    val viewMode: LibraryViewMode = LibraryViewMode.STACKED,
    val isScanning: Boolean = false,
    val scanningFolderUris: Set<String> = emptySet(),
    val unavailableLocation: LocationItem? = null,
    val errorMessage: String? = null,
    val showFirstFolderHint: Boolean = false
) {
    val selectedLocation: LocationItem?
        get() = locations.firstOrNull { it.uriString == selectedLocationUri }

    val totalComicsCount: Int
        get() = locations.sumOf { it.fileCount }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val repository: LibraryRepository,
    private val preferences: PreferencesRepository
) : ViewModel() {

    private val scanningFolders = MutableStateFlow<Set<String>>(emptySet())
    private val unavailableUris = MutableStateFlow<Set<String>>(emptySet())
    private val errorMessage = MutableStateFlow<String?>(null)
    private val initialStorageLoaded = MutableStateFlow(false)
    private val firstFolderHintActive = MutableStateFlow(false)
    private val scannedThisSession = HashSet<String>()

    val coverStates: StateFlow<Map<String, CoverStatus>> = repository.coverRepository.coverStates
    val isLightTheme: StateFlow<Boolean> = preferences.isLightTheme

    private val allComicsFlow = repository.observeAllComics()

    private val locationsFlow = combine(
        repository.observeLocations(),
        repository.observeFolderFileCounts(),
        unavailableUris
    ) { entities, counts, unavailable ->
        entities.map { loc ->
            LocationItem(
                uriString = loc.uriString,
                displayName = loc.displayName,
                fileCount = counts[loc.uriString] ?: 0,
                lastCarouselIndex = loc.lastCarouselIndex,
                isAvailable = loc.uriString !in unavailable
            )
        }
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        initialStorageLoaded,
        locationsFlow,
        preferences.selectedFolderUri,
        allComicsFlow,
        preferences.viewMode,
        scanningFolders,
        errorMessage,
        firstFolderHintActive
    ) { values ->
        val storageReady = values[0] as Boolean
        @Suppress("UNCHECKED_CAST")
        val locations = values[1] as List<LocationItem>
        val selectedUri = values[2] as String?
        @Suppress("UNCHECKED_CAST")
        val allByFolder = values[3] as Map<String, List<ComicEntity>>
        val mode = values[4] as LibraryViewMode
        @Suppress("UNCHECKED_CAST")
        val activeScans = values[5] as Set<String>
        val err = values[6] as String?
        val hintActive = values[7] as Boolean

        if (!storageReady) {
            return@combine LibraryUiState(
                isLoading = true,
                viewMode = mode
            )
        }

        val effectiveSelected = when {
            selectedUri != null && locations.any { it.uriString == selectedUri } -> selectedUri
            locations.isNotEmpty() -> locations.first().uriString
            else -> null
        }

        val selectedComics = effectiveSelected?.let { allByFolder[it] }.orEmpty()
        val selectedItem = locations.firstOrNull { it.uriString == effectiveSelected }
        val unavailableItem = selectedItem?.takeIf { !it.isAvailable }

        LibraryUiState(
            isLoading = false,
            locations = locations,
            selectedLocationUri = effectiveSelected,
            comics = selectedComics,
            comicsByFolder = allByFolder,
            viewMode = mode,
            isScanning = activeScans.isNotEmpty(),
            scanningFolderUris = activeScans,
            unavailableLocation = unavailableItem,
            errorMessage = err,
            showFirstFolderHint = hintActive && locations.isEmpty()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState(isLoading = true, viewMode = preferences.viewMode.value)
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            preferences.warmUpFromStorage()

            val legacyUri = preferences.selectedFolderUri.first()
            repository.ensureInitialLocationsMigrated(legacyUri)
            val allLocations = repository.observeLocations().first()
            if (legacyUri == null && allLocations.isNotEmpty()) {
                preferences.setSelectedFolderUri(allLocations.first().uriString)
            }
            if (!preferences.firstFolderHintShown.value) {
                if (allLocations.isNotEmpty()) {
                    // Existing users updating from an earlier version must never see the hint
                    preferences.markFirstFolderHintShown()
                } else {
                    firstFolderHintActive.value = true
                }
            }
            // Ensure Room's initial cached comics snapshot is loaded before leaving loading state
            allComicsFlow.first()
            initialStorageLoaded.value = true

            launch {
                preferences.selectedFolderUri
                    .distinctUntilChanged()
                    .collect { folderUri ->
                        if (folderUri != null && preferences.viewMode.value != LibraryViewMode.STACKED) {
                            scanFolderInternal(
                                uri = Uri.parse(folderUri),
                                scheduleBackgroundCovers = true
                            )
                        }
                    }
            }

            launch {
                combine(
                    preferences.viewMode,
                    repository.observeLocations()
                ) { mode, locs -> mode to locs }
                    .collect { (mode, locs) ->
                        if (mode == LibraryViewMode.STACKED) {
                            val selected = uiState.value.selectedLocationUri
                            val ordered = locs.sortedBy { if (it.uriString == selected) 0 else 1 }
                            for (loc in ordered) {
                                if (loc.uriString !in scannedThisSession && loc.uriString !in scanningFolders.value) {
                                    scanFolderInternal(
                                        uri = Uri.parse(loc.uriString),
                                        scheduleBackgroundCovers = false
                                    )
                                }
                            }
                        }
                    }
            }
        }
    }

    fun onFolderSelected(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val uriStr = uri.toString()
            val wasSameSelected = uiState.value.selectedLocationUri == uriStr
            val result = repository.addOrSelectLocation(uri)
            unavailableUris.update { it - result.uriString }
            errorMessage.value = null
            preferences.setSelectedFolderUri(result.uriString)
            if (wasSameSelected || preferences.viewMode.value == LibraryViewMode.STACKED) {
                scanFolderInternal(
                    uri = uri,
                    scheduleBackgroundCovers = preferences.viewMode.value != LibraryViewMode.STACKED
                )
            }
        }
    }

    fun selectLocation(uriString: String) {
        if (uriString == uiState.value.selectedLocationUri) return
        viewModelScope.launch {
            errorMessage.value = null
            preferences.setSelectedFolderUri(uriString)
        }
    }

    fun renameLocation(uriString: String, newName: String) {
        viewModelScope.launch {
            repository.renameLocation(uriString, newName)
        }
    }

    fun removeLocation(uriString: String) {
        viewModelScope.launch {
            val wasSelected = uiState.value.selectedLocationUri == uriString
            val nextSelected = repository.removeLocationFromApp(uriString)
            unavailableUris.update { it - uriString }
            scannedThisSession.remove(uriString)
            if (wasSelected) {
                preferences.setSelectedFolderUri(nextSelected)
            }
        }
    }

    fun onCarouselPageChanged(uriString: String, index: Int) {
        viewModelScope.launch {
            repository.updateCarouselIndex(uriString, index)
        }
    }

    fun ensureCoverLoaded(comic: ComicEntity, targetWidthPx: Int, targetHeightPx: Int) {
        repository.coverRepository.ensureCoverLoaded(comic, targetWidthPx, targetHeightPx)
    }

    fun updateCoverPriorities(
        visibleComics: List<ComicEntity>,
        neighborComics: List<ComicEntity>,
        targetWidthPx: Int,
        targetHeightPx: Int
    ) {
        repository.coverRepository.prioritize(
            visibleComics = visibleComics,
            neighborComics = neighborComics,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx
        )
    }

    fun refreshLibrary() {
        val state = uiState.value
        viewModelScope.launch {
            if (state.viewMode == LibraryViewMode.STACKED) {
                for (loc in state.locations) {
                    scanFolderInternal(
                        uri = Uri.parse(loc.uriString),
                        forceRetryCovers = true,
                        scheduleBackgroundCovers = false
                    )
                }
            } else {
                val currentFolder = state.selectedLocationUri ?: return@launch
                scanFolderInternal(
                    uri = Uri.parse(currentFolder),
                    forceRetryCovers = true,
                    scheduleBackgroundCovers = true
                )
            }
        }
    }

    fun setViewMode(mode: LibraryViewMode) {
        if (uiState.value.viewMode == mode) return
        viewModelScope.launch {
            preferences.setViewMode(mode)
        }
    }

    fun toggleTheme() {
        preferences.setLightTheme(!isLightTheme.value)
    }

    fun dismissError() {
        errorMessage.value = null
    }

    fun onFirstFolderHintShown() {
        preferences.markFirstFolderHintShown()
    }

    fun dismissFirstFolderHint() {
        preferences.markFirstFolderHintShown()
        firstFolderHintActive.value = false
    }

    private suspend fun scanFolderInternal(
        uri: Uri,
        forceRetryCovers: Boolean = false,
        scheduleBackgroundCovers: Boolean = true
    ) {
        val uriStr = uri.toString()
        scanningFolders.update { it + uriStr }
        errorMessage.value = null
        val result = repository.scanFolder(
            treeUri = uri,
            forceRetryCovers = forceRetryCovers,
            scheduleBackgroundCovers = scheduleBackgroundCovers
        )
        scannedThisSession.add(uriStr)
        result.onSuccess {
            unavailableUris.update { it - uriStr }
        }.onFailure { throwable ->
            if (throwable is DocumentOpenException && throwable.reason == DocumentErrorReason.ACCESS_DENIED) {
                unavailableUris.update { it + uriStr }
            } else {
                errorMessage.value = throwable.localizedMessage ?: "No se pudo leer la carpeta seleccionada."
            }
        }
        scanningFolders.update { it - uriStr }
    }

    class Factory(
        private val repository: LibraryRepository,
        private val preferences: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository, preferences) as T
        }
    }
}
