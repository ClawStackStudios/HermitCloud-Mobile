package com.clawstack.hermitcloud.ui.screens.timeline

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clawstack.hermitcloud.data.local.entities.AlbumEntity
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.di.AppContainer
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.DateFormatSymbols

data class DayGroup(
    val key: String,
    val label: String,
    val year: Int,
    val month: Int,
    val day: Int,
    val assets: List<AssetEntity>
)

data class TimelineUiState(
    val dayGroups: List<DayGroup> = emptyList(),
    val availableYears: List<Int> = emptyList(),
    val selectedYear: Int? = null,
    val searchQuery: String = "",
    val selectedIds: Set<String> = emptySet(),
    val onThisDayCount: Int = 0,
    val albums: List<AlbumEntity> = emptyList(),
    val isSyncing: Boolean = false,
    val generatedShareUrl: String? = null,
    val statusBanner: String? = null
)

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

    val uiState: StateFlow<TimelineUiState> = combine(
        container.vaultRepository.observeLibraryAssets(),
        container.vaultRepository.observeAlbums(),
        selectedYearFlow,
        searchQueryFlow,
        selectedIdsFlow
    ) { assets, albums, yearFilter, query, selectedIds ->
        val years = assets.map { it.capturedYear }.distinct().sortedDescending()
        val q = query.trim().lowercase()
        val filtered = assets.filter { item ->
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
                val mLabel = monthNames.getOrNull((sample.capturedMonth - 1).coerceIn(0, 11)) ?: "${sample.capturedMonth}"
                DayGroup(
                    key = key,
                    label = "${sample.capturedYear} · $mLabel ${sample.capturedDay}",
                    year = sample.capturedYear,
                    month = sample.capturedMonth,
                    day = sample.capturedDay,
                    assets = list
                )
            }
        TimelineUiState(
            dayGroups = groups,
            availableYears = years,
            selectedYear = yearFilter,
            searchQuery = query,
            selectedIds = selectedIds,
            albums = albums
        )
    }.combine(
        combine(isSyncingFlow, onThisDayCountFlow, shareUrlFlow, statusBannerFlow) { s, m, u, b ->
            Quad(s, m, u, b)
        }
    ) { base, extra ->
        base.copy(
            isSyncing = extra.first,
            onThisDayCount = extra.second,
            generatedShareUrl = extra.third,
            statusBanner = extra.fourth
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineUiState())

    init {
        refreshVault()
    }

    fun refreshVault() {
        viewModelScope.launch {
            isSyncingFlow.value = true
            container.vaultRepository.syncVault()
                .onFailure { statusBannerFlow.value = it.message }
            runCatching {
                val mem = container.apiClient.getMemories()
                onThisDayCountFlow.value = mem.assets.size
            }
            isSyncingFlow.value = false
        }
    }

    fun selectYear(year: Int?) {
        selectedYearFlow.value = year
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun toggleSelect(assetId: String) {
        selectedIdsFlow.update { current ->
            if (current.contains(assetId)) current - assetId else current + assetId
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

    fun performBatchAction(action: String) {
        val ids = selectedIdsFlow.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            container.vaultRepository.batchAssets(ids, action)
                .onSuccess {
                    clearSelection()
                }
                .onFailure {
                    statusBannerFlow.value = it.message ?: "Batch action failed"
                }
        }
    }

    fun addSelectedToAlbum(albumId: String) {
        val ids = selectedIdsFlow.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                container.apiClient.addAssetsToAlbum(albumId, ids)
                container.vaultRepository.syncVault()
                clearSelection()
                statusBannerFlow.value = "Added ${ids.size} item(s) to album"
            }.onFailure {
                statusBannerFlow.value = it.message ?: "Could not add to album"
            }
        }
    }

    fun shareSelectedAsset(allAssets: List<AssetEntity>) {
        val firstId = selectedIdsFlow.value.firstOrNull() ?: return
        val target = allAssets.firstOrNull { it.id == firstId } ?: return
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

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
