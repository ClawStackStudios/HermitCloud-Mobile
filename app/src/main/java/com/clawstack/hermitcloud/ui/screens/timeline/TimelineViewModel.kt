package com.clawstack.hermitcloud.ui.screens.timeline

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clawstack.hermitcloud.data.local.entities.AlbumEntity
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.repository.GalleryItem
import com.clawstack.hermitcloud.data.repository.SyncStatus
import com.clawstack.hermitcloud.data.repository.UploadOutcome
import com.clawstack.hermitcloud.data.repository.mergeGalleryItems
import com.clawstack.hermitcloud.di.AppContainer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.DateFormatSymbols

data class DayGroup(
    val key: String,
    val label: String,
    val year: Int,
    val month: Int,
    val day: Int,
    val items: List<GalleryItem>
)

data class TimelineUiState(
    val dayGroups: List<DayGroup> = emptyList(),
    val availableYears: List<Int> = emptyList(),
    val selectedYear: Int? = null,
    val searchQuery: String = "",
    val selectedIds: Set<String> = emptySet(),
    val onThisDayCount: Int = 0,
    val albums: List<AlbumEntity> = emptyList(),
    val hasActiveSession: Boolean = false,
    val hasMediaPermission: Boolean = false,
    val isSyncing: Boolean = false,
    val generatedShareUrl: String? = null,
    val statusBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class TimelineViewModel(
    val container: AppContainer
) : ViewModel() {

    private val selectedYearFlow = MutableStateFlow<Int?>(null)
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    private val isSyncingFlow = MutableStateFlow(false)
    private val onThisDayCountFlow = MutableStateFlow(0)
    private val shareUrlFlow = MutableStateFlow<String?>(null)
    private val statusBannerFlow = MutableStateFlow<String?>(null)

    private val monthNames = DateFormatSymbols.getInstance().shortMonths

    private val backedUpFlow: Flow<List<BackedUpMediaEntity>> = container.hasActiveSession.flatMapLatest { active ->
        val owner = container.deviceVault.getOwnerUuid()
        if (active && owner != null) {
            container.database.backedUpMediaDao().observeAllBackedUp(owner)
        } else {
            flowOf(emptyList())
        }
    }

    private val unifiedItemsFlow: Flow<List<GalleryItem>> = combine(
        container.localMediaRepository.observeLocalMedia(),
        container.vaultRepository.observeLibraryAssets(),
        backedUpFlow,
        container.localMediaRepository.observeLocalMediaStates()
    ) { localMedia, remoteAssets, backedUp, localStates ->
        mergeGalleryItems(
            localMedia = localMedia,
            remoteAssets = remoteAssets,
            backedUpEntries = backedUp,
            localStates = localStates
        )
    }

    val uiState: StateFlow<TimelineUiState> = combine(
        unifiedItemsFlow,
        container.vaultRepository.observeAlbums(),
        selectedYearFlow,
        searchQueryFlow,
        selectedIdsFlow
    ) { items, albums, yearFilter, query, selectedIds ->
        val years = items.map { it.capturedYear }.distinct().sortedDescending()
        val q = query.trim().lowercase()
        val filtered = items.filter { item ->
            (yearFilter == null || item.capturedYear == yearFilter) &&
                (q.isEmpty() ||
                    item.fileName.lowercase().contains(q) ||
                    item.cameraLabel.lowercase().contains(q) ||
                    item.tagsJson.lowercase().contains(q))
        }
        val groups = filtered
            .groupBy { "%04d-%02d-%02d".format(it.capturedYear, it.capturedMonth, it.capturedDay) }
            .map { (key, list) ->
                val sample = list.first()
                val mLabel = monthNames.getOrNull((sample.capturedMonth - 1).coerceIn(0, 11))
                    ?: "${sample.capturedMonth}"
                DayGroup(
                    key = key,
                    label = "${sample.capturedYear} · $mLabel ${sample.capturedDay}",
                    year = sample.capturedYear,
                    month = sample.capturedMonth,
                    day = sample.capturedDay,
                    items = list
                )
            }
        TimelineUiState(
            dayGroups = groups,
            availableYears = years,
            selectedYear = yearFilter,
            searchQuery = query,
            selectedIds = selectedIds,
            albums = albums,
            hasActiveSession = container.hasActiveSession.value,
            hasMediaPermission = container.localMediaRepository.hasMediaReadPermission()
        )
    }.combine(
        combine(
            isSyncingFlow,
            onThisDayCountFlow,
            shareUrlFlow,
            statusBannerFlow,
            container.hasActiveSession
        ) { s, m, u, b, active ->
            ExtraFlags(s, m, u, b, active)
        }
    ) { base, extra ->
        base.copy(
            isSyncing = extra.isSyncing,
            onThisDayCount = extra.onThisDayCount,
            generatedShareUrl = extra.shareUrl,
            statusBanner = extra.statusBanner,
            hasActiveSession = extra.hasActiveSession,
            hasMediaPermission = container.localMediaRepository.hasMediaReadPermission()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineUiState())

    init {
        refreshVault()
    }

    fun refreshVault() {
        container.localMediaRepository.notifyMediaChanged()
        if (!container.hasActiveSession.value) return
        viewModelScope.launch {
            isSyncingFlow.value = true
            container.vaultRepository.syncVault()
                .onFailure { statusBannerFlow.value = it.message }
            runCatching {
                val mem = container.apiClient.getMemories()
                onThisDayCountFlow.value = mem.assets.size
            }
            runCatching { container.apiClient.getMe() }
            runCatching { container.notificationRepository.syncNotifications() }
            isSyncingFlow.value = false
        }
    }

    fun onMediaPermissionUpdated() {
        container.localMediaRepository.notifyMediaChanged()
    }

    fun selectYear(year: Int?) {
        selectedYearFlow.value = year
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun toggleSelect(itemId: String) {
        selectedIdsFlow.update { current ->
            if (current.contains(itemId)) current - itemId else current + itemId
        }
    }

    fun clearSelection() {
        selectedIdsFlow.value = emptySet()
    }

    fun clearBanners() {
        shareUrlFlow.value = null
        statusBannerFlow.value = null
    }

    fun uploadPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (!container.hasActiveSession.value) {
            statusBannerFlow.value = "Connect to a HermitCloud server in Settings → Server & Auto-Backup to upload."
            return
        }
        viewModelScope.launch {
            runCatching {
                val (uploaded, dupes) = container.mediaUploadManager.uploadUris(uris)
                statusBannerFlow.value = "Encrypted $uploaded item(s)" +
                    if (dupes > 0) " · Skipped $dupes duplicate(s)" else ""
            }.onFailure {
                statusBannerFlow.value = it.message ?: "Upload failed"
            }
        }
    }

    fun uploadSelectedLocalItems(allItems: List<GalleryItem>) {
        val selected = selectedIdsFlow.value
        val targets = allItems.filter { it.id in selected && it.syncStatus == SyncStatus.LOCAL_ONLY && it.localItem != null }
        if (targets.isEmpty()) return
        if (!container.hasActiveSession.value) {
            statusBannerFlow.value = "Connect to a HermitCloud server in Settings → Server & Auto-Backup to upload."
            return
        }
        val ownerUuid = container.deviceVault.getOwnerUuid() ?: return
        viewModelScope.launch {
            runCatching {
                var uploaded = 0
                var duplicates = 0
                val dao = container.database.backedUpMediaDao()
                container.deviceVault.withEphemeralKeys { shellKey, dedupKey ->
                    for (item in targets) {
                        val local = item.localItem ?: continue
                        when (
                            val outcome = container.mediaUploadManager.uploadSingleUri(
                                uri = local.uri,
                                shellKey = shellKey,
                                dedupKey = dedupKey,
                                fallbackModifiedMs = local.dateTakenMs
                            )
                        ) {
                            is UploadOutcome.Uploaded -> {
                                uploaded += 1
                                dao.markBackedUp(
                                    BackedUpMediaEntity(
                                        mediaStoreKey = local.mediaStoreKey,
                                        ownerUuid = ownerUuid,
                                        dedupHmac = outcome.dedupHmac,
                                        dateModifiedSec = local.dateModifiedSec,
                                        backedUpAtMs = System.currentTimeMillis(),
                                        remoteAssetId = outcome.remoteAssetId
                                    )
                                )
                            }
                            is UploadOutcome.Duplicate -> {
                                duplicates += 1
                                dao.markBackedUp(
                                    BackedUpMediaEntity(
                                        mediaStoreKey = local.mediaStoreKey,
                                        ownerUuid = ownerUuid,
                                        dedupHmac = outcome.dedupHmac,
                                        dateModifiedSec = local.dateModifiedSec,
                                        backedUpAtMs = System.currentTimeMillis(),
                                        remoteAssetId = outcome.remoteAssetId
                                    )
                                )
                            }
                            is UploadOutcome.Failed -> Unit
                        }
                    }
                }
                if (uploaded > 0 || duplicates > 0) {
                    container.vaultRepository.syncVault()
                }
                clearSelection()
                statusBannerFlow.value = "Encrypted $uploaded item(s)" +
                    if (duplicates > 0) " · Linked $duplicates already in vault" else ""
            }.onFailure {
                statusBannerFlow.value = it.message ?: "Upload failed"
            }
        }
    }

    fun performBatchAction(action: String, allItems: List<GalleryItem>) {
        val selected = selectedIdsFlow.value
        if (selected.isEmpty()) return
        val targets = allItems.filter { it.id in selected }
        val remoteIds = targets.mapNotNull { it.remoteAsset?.id }
        val localOnlyItems = targets.filter { it.remoteAsset == null && it.localItem != null }

        viewModelScope.launch {
            if (remoteIds.isNotEmpty()) {
                container.vaultRepository.batchAssets(remoteIds, action)
                    .onFailure { statusBannerFlow.value = it.message ?: "Batch action failed" }
            }
            when (action) {
                "favorite" -> {
                    for (item in localOnlyItems) {
                        item.localItem?.let { container.localMediaRepository.toggleFavorite(it.mediaStoreKey) }
                    }
                }
                "archive" -> {
                    for (item in localOnlyItems) {
                        item.localItem?.let { container.localMediaRepository.setArchived(it.mediaStoreKey, true) }
                    }
                }
            }
            clearSelection()
        }
    }

    fun addSelectedToAlbum(albumId: String, allItems: List<GalleryItem>) {
        val selected = selectedIdsFlow.value
        val remoteIds = allItems.filter { it.id in selected }.mapNotNull { it.remoteAsset?.id }
        if (remoteIds.isEmpty()) {
            statusBannerFlow.value = "Only backed-up items can be added to virtual cloud albums."
            return
        }
        viewModelScope.launch {
            runCatching {
                container.apiClient.addAssetsToAlbum(albumId, remoteIds)
                container.vaultRepository.syncVault()
                clearSelection()
                statusBannerFlow.value = "Added ${remoteIds.size} item(s) to album"
            }.onFailure {
                statusBannerFlow.value = it.message ?: "Could not add to album"
            }
        }
    }

    fun shareSelectedAsset(allItems: List<GalleryItem>) {
        val firstId = selectedIdsFlow.value.firstOrNull() ?: return
        val target = allItems.firstOrNull { it.id == firstId }?.remoteAsset ?: return
        viewModelScope.launch {
            container.vaultRepository.createZeroKnowledgeAssetShare(target)
                .onSuccess { url ->
                    clearSelection()
                    shareUrlFlow.value = url
                }
                .onFailure {
                    statusBannerFlow.value = it.message ?: "Share creation failed"
                }
        }
    }

    private data class ExtraFlags(
        val isSyncing: Boolean,
        val onThisDayCount: Int,
        val shareUrl: String?,
        val statusBanner: String?,
        val hasActiveSession: Boolean
    )
}
