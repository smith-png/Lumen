package com.example.viewmodel

import com.example.data.key
import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MediaAccessCapability
import com.example.data.MediaStoreScanner
import com.example.data.PlaybackPositionStore
import com.example.data.PlayerPrefs
import com.example.data.compareNatural
import com.example.model.AudioItem
import com.example.model.LibraryTab
import com.example.model.MediaFolder
import com.example.model.MediaItem
import com.example.model.MediaLibrarySnapshot
import com.example.model.PermissionStatus
import com.example.model.SortField
import com.example.model.SortOrder
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class PlaybackSession(
    val currentItem: MediaItem,
    val queue: List<MediaItem>,
    val currentIndex: Int,
    val sharedSource: String,
    val initialPositionMs: Long = 0L,
    val sessionId: Long = System.nanoTime(),
)

@Immutable
data class LumenUiState(
    val permissionStatus: PermissionStatus = PermissionStatus.CHECKING,
    val hasRequestedPermissionOnce: Boolean = false,
    val isInitialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val activeTab: LibraryTab = LibraryTab.VIDEOS,
    val searchQuery: String = "",
    val isSearchExpanded: Boolean = false,
    val sortField: SortField = SortField.DATE_MODIFIED,
    val sortOrder: SortOrder = SortOrder.DESCENDING,
    val selectedFolderId: Long? = null,
    val videos: List<VideoItem> = emptyList(),
    val audios: List<AudioItem> = emptyList(),
    val folders: List<MediaFolder> = emptyList(),
    val selectedFolder: MediaFolder? = null,
    val selectedFolderItems: List<MediaItem> = emptyList(),
    val totalVideoCount: Int = 0,
    val totalAudioCount: Int = 0,
    val totalFolderCount: Int = 0,
    val playbackSession: PlaybackSession? = null,
    val isPlayerFullScreen: Boolean = false,
    val backgroundAudioEnabled: Boolean = false,
)

private data class FilterSortParams(
    val query: String,
    val isSearchExpanded: Boolean,
    val sortField: SortField,
    val sortOrder: SortOrder,
    val selectedFolderId: Long?,
)

private data class StatusParams(
    val permissionStatus: PermissionStatus,
    val hasRequestedOnce: Boolean,
    val isInitialLoading: Boolean,
    val isRefreshing: Boolean,
    val activeTab: LibraryTab,
    val playbackSession: PlaybackSession? = null,
    val isPlayerFullScreen: Boolean = false,
    val backgroundAudioEnabled: Boolean = false,
)

class LumenViewModel(application: Application) : AndroidViewModel(application) {

    private val scanner = MediaStoreScanner(application.applicationContext)
    private val positionStore = PlaybackPositionStore(application.applicationContext)

    private val rawSnapshot = MutableStateFlow(MediaLibrarySnapshot())
    private val permissionStatus = MutableStateFlow(PermissionStatus.CHECKING)
    private val hasRequestedOnce = MutableStateFlow(false)
    private val isInitialLoading = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val activeTab = MutableStateFlow(LibraryTab.VIDEOS)
    private val searchQuery = MutableStateFlow("")
    private val isSearchExpanded = MutableStateFlow(false)
    private val sortField = MutableStateFlow(SortField.DATE_MODIFIED)
    private val sortOrder = MutableStateFlow(SortOrder.DESCENDING)
    private val selectedFolderId = MutableStateFlow<Long?>(null)
    private val playbackSession = MutableStateFlow<PlaybackSession?>(null)
    private val isPlayerFullScreen = MutableStateFlow(false)
    private val backgroundAudioEnabled = MutableStateFlow(false)

    private var lastCapability: MediaAccessCapability? = null
    private var scanJob: Job? = null
    private var changeJob: Job? = null

    // Rescan shortly after files are added, renamed or removed.
    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            changeJob?.cancel()
            changeJob = viewModelScope.launch {
                delay(1_500L)
                if (lastCapability != null) rescanLibrary()
            }
        }
    }

    init {
        listOf(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        ).forEach { uri ->
            getApplication<Application>().contentResolver
                .registerContentObserver(uri, true, mediaObserver)
        }
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(mediaObserver)
        super.onCleared()
    }

    private val filterSortFlow = combine(
        searchQuery,
        isSearchExpanded,
        sortField,
        sortOrder,
        selectedFolderId,
    ) { query, expanded, field, order, folderId ->
        FilterSortParams(
            query = query,
            isSearchExpanded = expanded,
            sortField = field,
            sortOrder = order,
            selectedFolderId = folderId,
        )
    }

    private val playbackStateFlow = combine(
        playbackSession,
        isPlayerFullScreen,
        backgroundAudioEnabled,
    ) { session, fullScreen, bgAudio ->
        Triple(session, fullScreen, bgAudio)
    }

    private val statusFlow = combine(
        permissionStatus,
        hasRequestedOnce,
        isInitialLoading,
        isRefreshing,
        activeTab,
    ) { perm, requested, initialLoad, refreshing, tab ->
        StatusParams(
            permissionStatus = perm,
            hasRequestedOnce = requested,
            isInitialLoading = initialLoad,
            isRefreshing = refreshing,
            activeTab = tab,
        )
    }.combine(playbackStateFlow) { status, (session, fullScreen, bgAudio) ->
        status.copy(
            playbackSession = session,
            isPlayerFullScreen = fullScreen,
            backgroundAudioEnabled = bgAudio,
        )
    }

    val uiState: StateFlow<LumenUiState> = combine(
        rawSnapshot,
        filterSortFlow,
        statusFlow,
    ) { snapshot, filterSort, status ->
        val normalizedQuery = filterSort.query.trim().lowercase()

        val filteredVideos = filterAndSortVideos(
            videos = snapshot.videos,
            query = normalizedQuery,
            sortField = filterSort.sortField,
            sortOrder = filterSort.sortOrder,
        )

        val filteredAudios = filterAndSortAudios(
            audios = snapshot.audios,
            query = normalizedQuery,
            sortField = filterSort.sortField,
            sortOrder = filterSort.sortOrder,
        )

        val filteredFolders = filterAndSortFolders(
            folders = snapshot.folders,
            query = normalizedQuery,
            sortField = filterSort.sortField,
            sortOrder = filterSort.sortOrder,
        )

        val activeFolder = filterSort.selectedFolderId?.let { id ->
            snapshot.folders.firstOrNull { it.bucketId == id }
        }

        val activeFolderItems = if (activeFolder != null) {
            filterAndSortMediaItems(
                items = activeFolder.items,
                query = normalizedQuery,
                sortField = filterSort.sortField,
                sortOrder = filterSort.sortOrder,
            )
        } else {
            emptyList()
        }

        LumenUiState(
            permissionStatus = status.permissionStatus,
            hasRequestedPermissionOnce = status.hasRequestedOnce,
            isInitialLoading = status.isInitialLoading,
            isRefreshing = status.isRefreshing,
            activeTab = status.activeTab,
            searchQuery = filterSort.query,
            isSearchExpanded = filterSort.isSearchExpanded,
            sortField = filterSort.sortField,
            sortOrder = filterSort.sortOrder,
            selectedFolderId = filterSort.selectedFolderId,
            videos = filteredVideos,
            audios = filteredAudios,
            folders = filteredFolders,
            selectedFolder = activeFolder,
            selectedFolderItems = activeFolderItems,
            totalVideoCount = snapshot.videos.size,
            totalAudioCount = snapshot.audios.size,
            totalFolderCount = snapshot.folders.size,
            playbackSession = status.playbackSession,
            isPlayerFullScreen = status.isPlayerFullScreen,
            backgroundAudioEnabled = status.backgroundAudioEnabled,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LumenUiState(),
        )

    fun syncPermissions(
        shouldShowRationale: Boolean,
        fromUserPromptResult: Boolean = false,
    ) {
        if (fromUserPromptResult) {
            hasRequestedOnce.value = true
        }

        val capability = scanner.checkAccessCapability()
        val hasAnyAccess = capability.canReadVideos || capability.canReadAudio

        if (hasAnyAccess) {
            val isFull = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                capability.canReadVideos && capability.canReadAudio && !capability.isPartialVisualAccess
            } else {
                true
            }
            permissionStatus.value = if (isFull) PermissionStatus.GRANTED else PermissionStatus.PARTIAL

            val capabilityChanged = lastCapability != capability
            if (capabilityChanged || (rawSnapshot.value.videos.isEmpty() && rawSnapshot.value.audios.isEmpty())) {
                lastCapability = capability
                triggerScan(capability, showFullLoading = rawSnapshot.value.videos.isEmpty() && rawSnapshot.value.audios.isEmpty())
            }
        } else {
            lastCapability = null
            rawSnapshot.value = MediaLibrarySnapshot()
            isInitialLoading.value = false
            isRefreshing.value = false
            permissionStatus.value = when {
                !hasRequestedOnce.value -> PermissionStatus.DENIED_CAN_ASK
                shouldShowRationale -> PermissionStatus.DENIED_CAN_ASK
                else -> PermissionStatus.DENIED_PERMANENTLY
            }
        }
    }

    fun rescanLibrary() {
        val capability = scanner.checkAccessCapability()
        if (capability.canReadVideos || capability.canReadAudio) {
            lastCapability = capability
            val hasExisting = rawSnapshot.value.videos.isNotEmpty() || rawSnapshot.value.audios.isNotEmpty()
            triggerScan(capability, showFullLoading = !hasExisting)
        } else {
            syncPermissions(shouldShowRationale = false)
        }
    }

    private fun triggerScan(capability: MediaAccessCapability, showFullLoading: Boolean) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            if (showFullLoading) {
                isInitialLoading.value = true
            } else {
                isRefreshing.value = true
            }
            try {
                val snapshot = scanner.scanLibrary(capability)
                rawSnapshot.value = snapshot
                val currentFolderId = selectedFolderId.value
                if (currentFolderId != null && snapshot.folders.none { it.bucketId == currentFolderId }) {
                    selectedFolderId.value = null
                }
            } finally {
                isInitialLoading.value = false
                isRefreshing.value = false
            }
        }
    }

    fun selectTab(tab: LibraryTab) {
        activeTab.value = tab
    }

    fun setSearchExpanded(expanded: Boolean) {
        isSearchExpanded.value = expanded
        if (!expanded) {
            searchQuery.value = ""
        }
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun clearSearch() {
        searchQuery.value = ""
    }

    fun updateSortField(field: SortField) {
        if (sortField.value == field) {
            toggleSortOrder()
        } else {
            sortField.value = field
            sortOrder.value = when (field) {
                SortField.NAME -> SortOrder.ASCENDING
                SortField.DATE_MODIFIED, SortField.DURATION, SortField.SIZE -> SortOrder.DESCENDING
            }
        }
    }

    fun setSortOrder(order: SortOrder) {
        sortOrder.value = order
    }

    fun toggleSortOrder() {
        sortOrder.value = if (sortOrder.value == SortOrder.DESCENDING) {
            SortOrder.ASCENDING
        } else {
            SortOrder.DESCENDING
        }
    }

    fun openFolder(bucketId: Long) {
        selectedFolderId.value = bucketId
    }

    fun closeFolder() {
        selectedFolderId.value = null
    }

    fun playMedia(item: MediaItem, queue: List<MediaItem>, sharedSource: String) {
        // Videos play on in name order within their own folder, so "next" is the next
        // episode however the list on screen is sorted.
        val ordered = if (item is VideoItem) {
            queue.filter { it is VideoItem && it.bucketId == item.bucketId }
                .sortedWith { a, b -> compareNatural(a.title, b.title) }
        } else {
            queue
        }
        val found = ordered.indexOfFirst { it.id == item.id && it::class == item::class }
        val safeQueue = if (found < 0) listOf(item) else ordered
        val index = found.coerceAtLeast(0)
        viewModelScope.launch {
            val savedPosition = if (PlayerPrefs.resumePlayback) positionStore.getSavedPosition(item.id) else 0L
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                com.example.data.Companions.attachSubtitles(getApplication(), safeQueue)
            }
            playbackSession.value = PlaybackSession(
                currentItem = item,
                queue = safeQueue,
                currentIndex = index,
                sharedSource = sharedSource,
                initialPositionMs = savedPosition,
            )
            isPlayerFullScreen.value = true
            backgroundAudioEnabled.value = item is AudioItem || PlayerPrefs.backgroundAudio
        }
    }

    /** Plays a file handed over by another app. */
    fun openExternal(uri: android.net.Uri, type: String?, knownId: Long = 0L) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val (name, size, mime) = kotlinx.coroutines.withContext(Dispatchers.IO) {
                var n = uri.lastPathSegment ?: "Video"
                var s = 0L
                runCatching {
                    resolver.query(uri, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            val si = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                            if (ni >= 0) n = c.getString(ni) ?: n
                            if (si >= 0) s = c.getLong(si)
                        }
                    }
                }
                Triple(n, s, type ?: runCatching { resolver.getType(uri) }.getOrNull() ?: "video/*")
            }
            val id = if (knownId > 0L) knownId else -(uri.toString().hashCode().toLong() and 0xffffffffL) - 1L
            val title = name.substringBeforeLast('.')
            val item: MediaItem = if (mime.startsWith("audio/")) {
                com.example.model.AudioItem(id, uri, title, name, 0L, size, 0L, mime, -1L, "", "", "", "",
                    "external_$id", "", "", -1L, android.net.Uri.EMPTY)
            } else {
                com.example.model.VideoItem(id, uri, title, name, 0L, size, 0L, mime, -1L, "", "", "", "",
                    "external_$id", 0, 0, "")
            }
            playMedia(item, listOf(item), "external")
        }
    }

    fun playQueue(items: List<MediaItem>, index: Int) {
        val item = items.getOrNull(index) ?: return
        viewModelScope.launch {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                com.example.data.Companions.attachSubtitles(getApplication(), items)
            }
            playbackSession.value = PlaybackSession(item, items, index, "playlist")
            isPlayerFullScreen.value = true
            backgroundAudioEnabled.value = item is AudioItem || PlayerPrefs.backgroundAudio
        }
    }

    fun enqueue(item: MediaItem, next: Boolean) {
        val s = playbackSession.value ?: return playQueue(listOf(item), 0)
        val current = s.queue.getOrNull(s.currentIndex) ?: return
        if (item.key() == current.key()) return
        val rest = s.queue.filter { it.key() != item.key() }.toMutableList()
        val at = rest.indexOf(current)
        rest.add(if (next) at + 1 else rest.size, item)
        setQueue(s, rest, current)
    }

    fun moveInQueue(from: Int, to: Int) {
        val s = playbackSession.value ?: return
        if (from !in s.queue.indices || to !in s.queue.indices) return
        val queue = s.queue.toMutableList().also { it.add(to, it.removeAt(from)) }
        setQueue(s, queue, s.queue[s.currentIndex])
    }

    fun removeFromQueue(index: Int) {
        val s = playbackSession.value ?: return
        if (index == s.currentIndex || index !in s.queue.indices) return
        setQueue(s, s.queue.filterIndexed { i, _ -> i != index }, s.queue[s.currentIndex])
    }

    private fun setQueue(s: PlaybackSession, queue: List<MediaItem>, current: MediaItem) {
        playbackSession.value = s.copy(queue = queue, currentItem = current, currentIndex = queue.indexOf(current))
    }

    fun updateSessionIndex(index: Int) {
        val session = playbackSession.value ?: return
        if (index in session.queue.indices && session.currentIndex != index) {
            playbackSession.value = session.copy(
                currentIndex = index,
                currentItem = session.queue[index],
                initialPositionMs = 0L,
            )
        }
    }

    fun toggleBackgroundAudio() {
        backgroundAudioEnabled.value = !backgroundAudioEnabled.value
        PlayerPrefs.updateBackgroundAudio(backgroundAudioEnabled.value)
    }

    fun minimizePlayer() {
        isPlayerFullScreen.value = false
    }

    fun expandPlayer() {
        if (playbackSession.value != null) {
            isPlayerFullScreen.value = true
        }
    }

    suspend fun getSavedPosition(mediaId: Long): Long {
        return positionStore.getSavedPosition(mediaId)
    }

    fun savePlaybackPosition(mediaId: Long, positionMs: Long, durationMs: Long) {
        viewModelScope.launch {
            positionStore.savePosition(mediaId, positionMs, durationMs)
        }
    }

    fun clearPlaybackPosition(mediaId: Long) {
        viewModelScope.launch {
            positionStore.clearPosition(mediaId)
        }
    }

    fun closePlayer() {
        isPlayerFullScreen.value = false
        playbackSession.value = null
        backgroundAudioEnabled.value = false
    }

    private fun filterAndSortVideos(
        videos: List<VideoItem>,
        query: String,
        sortField: SortField,
        sortOrder: SortOrder,
    ): List<VideoItem> {
        val filtered = if (query.isEmpty()) {
            videos
        } else {
            videos.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.displayName.contains(query, ignoreCase = true) ||
                    it.bucketName.contains(query, ignoreCase = true)
            }
        }

        val comparator = when (sortField) {
            SortField.DATE_MODIFIED -> compareBy<VideoItem> { it.dateModifiedSec }.thenBy { it.title.lowercase() }
            SortField.NAME -> compareBy<VideoItem> { it.title.lowercase() }.thenByDescending { it.dateModifiedSec }
            SortField.DURATION -> compareBy<VideoItem> { it.durationMs }.thenBy { it.title.lowercase() }
            SortField.SIZE -> compareBy<VideoItem> { it.sizeBytes }.thenBy { it.title.lowercase() }
        }
        return if (sortOrder == SortOrder.DESCENDING) {
            filtered.sortedWith(comparator.reversed())
        } else {
            filtered.sortedWith(comparator)
        }
    }

    private fun filterAndSortAudios(
        audios: List<AudioItem>,
        query: String,
        sortField: SortField,
        sortOrder: SortOrder,
    ): List<AudioItem> {
        val filtered = if (query.isEmpty()) {
            audios
        } else {
            audios.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true) ||
                    it.bucketName.contains(query, ignoreCase = true)
            }
        }

        val comparator = when (sortField) {
            SortField.DATE_MODIFIED -> compareBy<AudioItem> { it.dateModifiedSec }.thenBy { it.title.lowercase() }
            SortField.NAME -> compareBy<AudioItem> { it.title.lowercase() }.thenBy { it.artist.lowercase() }
            SortField.DURATION -> compareBy<AudioItem> { it.durationMs }.thenBy { it.title.lowercase() }
            SortField.SIZE -> compareBy<AudioItem> { it.sizeBytes }.thenBy { it.title.lowercase() }
        }
        return if (sortOrder == SortOrder.DESCENDING) {
            filtered.sortedWith(comparator.reversed())
        } else {
            filtered.sortedWith(comparator)
        }
    }

    private fun filterAndSortFolders(
        folders: List<MediaFolder>,
        query: String,
        sortField: SortField,
        sortOrder: SortOrder,
    ): List<MediaFolder> {
        val filtered = if (query.isEmpty()) {
            folders
        } else {
            folders.filter {
                it.name.contains(query, ignoreCase = true) ||
                    it.relativePath.contains(query, ignoreCase = true)
            }
        }

        val comparator = when (sortField) {
            SortField.DATE_MODIFIED -> compareBy<MediaFolder> { it.latestDateModifiedSec }.thenBy { it.name.lowercase() }
            SortField.NAME -> compareBy<MediaFolder> { it.name.lowercase() }
            SortField.DURATION -> compareBy<MediaFolder> { it.totalItemCount }.thenBy { it.name.lowercase() }
            SortField.SIZE -> compareBy<MediaFolder> { it.totalSizeBytes }.thenBy { it.name.lowercase() }
        }
        return if (sortOrder == SortOrder.DESCENDING) {
            filtered.sortedWith(comparator.reversed())
        } else {
            filtered.sortedWith(comparator)
        }
    }

    private fun filterAndSortMediaItems(
        items: List<MediaItem>,
        query: String,
        sortField: SortField,
        sortOrder: SortOrder,
    ): List<MediaItem> {
        val filtered = if (query.isEmpty()) {
            items
        } else {
            items.filter { item ->
                item.title.contains(query, ignoreCase = true) ||
                    item.displayName.contains(query, ignoreCase = true) ||
                    (item is AudioItem && (
                        item.artist.contains(query, ignoreCase = true) ||
                            item.album.contains(query, ignoreCase = true)
                        ))
            }
        }

        val comparator = when (sortField) {
            SortField.DATE_MODIFIED -> compareBy<MediaItem> { it.dateModifiedSec }.thenBy { it.title.lowercase() }
            SortField.NAME -> compareBy<MediaItem> { it.title.lowercase() }
            SortField.DURATION -> compareBy<MediaItem> { it.durationMs }.thenBy { it.title.lowercase() }
            SortField.SIZE -> compareBy<MediaItem> { it.sizeBytes }.thenBy { it.title.lowercase() }
        }
        return if (sortOrder == SortOrder.DESCENDING) {
            filtered.sortedWith(comparator.reversed())
        } else {
            filtered.sortedWith(comparator)
        }
    }
}
