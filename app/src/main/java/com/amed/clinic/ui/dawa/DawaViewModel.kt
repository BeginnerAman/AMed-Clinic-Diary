package com.amed.clinic.ui.dawa

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.core.security.SessionRoleManager
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.ComboKitItemEntity
import com.amed.clinic.data.local.db.entities.MedicineBatchEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.db.entities.StockLedgerEntity
import com.amed.clinic.data.local.prefs.AppPrefs
import com.amed.clinic.data.repository.InventoryRepository
import com.amed.clinic.data.repository.KitItemDraft
import com.amed.clinic.domain.licensing.LicenseManager
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.AppResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class StockFilter(val label: String) {
    ALL("All"),
    LOW("Low Stock"),
    EXPIRY("Expiring")
}

@Immutable
data class DawaUiState(
    val allMedicines: List<MedicineWithStock> = emptyList(),
    val filteredMedicines: List<MedicineWithStock> = emptyList(),
    val quickServices: List<QuickServiceEntity> = emptyList(),
    val comboKits: List<ComboKitEntity> = emptyList(),
    val query: String = "",
    val filter: StockFilter = StockFilter.ALL,
    val batchExpiryVisible: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class DawaViewModel(
    private val inventoryRepo: InventoryRepository,
    private val prefs: AppPrefs,
    private val licenseManager: LicenseManager,
    private val sessionRoleManager: SessionRoleManager
) : ViewModel() {

    private val todayEpochDayFlow = MutableStateFlow(DateFormatters.todayEpochDay())

    private val _query = MutableStateFlow("")
    private val _filter = MutableStateFlow(StockFilter.ALL)

    val uiState: StateFlow<DawaUiState> = todayEpochDayFlow.flatMapLatest { day ->
        val soonExpiryEpochDay = day + 60L
        combine(
            inventoryRepo.observeMedicinesWithStock(day),
            inventoryRepo.observeQuickServices(),
            inventoryRepo.observeComboKits(),
            _query,
            _filter
        ) { meds, services, kits, q, f ->
            val byFilter = when (f) {
                StockFilter.ALL -> meds
                StockFilter.LOW -> meds.filter { it.totalUnitsRemaining <= it.lowStockThresholdUnits }
                StockFilter.EXPIRY -> meds.filter {
                    it.hasExpiredStock || (it.earliestExpiryDate != null && it.earliestExpiryDate <= soonExpiryEpochDay)
                }
            }
            val searched = if (q.isBlank()) {
                byFilter
            } else {
                byFilter
                    .map { it to FuzzySearchMatcher.scoreMatch(q, it.name, it.genericName) }
                    .filter { it.second > 0 }
                    .sortedByDescending { it.second }
                    .map { it.first }
            }
            DawaUiState(
                allMedicines = meds,
                filteredMedicines = searched,
                quickServices = services,
                comboKits = kits,
                query = q,
                filter = f
            )
        }.combine(prefs.featureToggles) { base, toggles ->
            base.copy(batchExpiryVisible = toggles.batchExpiryVisible)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DawaUiState()
    )

    fun refreshTodayIfChanged() {
        val current = DateFormatters.todayEpochDay()
        if (todayEpochDayFlow.value != current) todayEpochDayFlow.value = current
    }

    private suspend fun resolveActorRole(): String {
        val helperModeOn = prefs.featureToggles.first().helperModeEnabled
        return if (helperModeOn && sessionRoleManager.currentRole.value == ActorRoles.HELPER) {
            ActorRoles.HELPER
        } else {
            ActorRoles.OWNER
        }
    }

    private val _selectedMedicineId = MutableStateFlow<Long?>(null)
    val selectedMedicineId: StateFlow<Long?> = _selectedMedicineId.asStateFlow()

    val starterOpeningBatchCount: StateFlow<Int> = inventoryRepo.observeStarterOpeningBatchCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    private val _detailBatches = MutableStateFlow<List<MedicineBatchEntity>>(emptyList())
    val detailBatches: StateFlow<List<MedicineBatchEntity>> = _detailBatches.asStateFlow()

    private val _detailPassbook = MutableStateFlow<List<StockLedgerEntity>>(emptyList())
    val detailPassbook: StateFlow<List<StockLedgerEntity>> = _detailPassbook.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private var detailJob: Job? = null

    fun onQueryChange(v: String) { _query.value = v }
    fun onFilterChange(f: StockFilter) { _filter.value = f }
    fun dismissError() { _errorBanner.value = null }

    fun openMedicineDetail(medicineId: Long) {
        _selectedMedicineId.value = medicineId
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            launch { inventoryRepo.observeBatchesForMedicine(medicineId).collect { _detailBatches.value = it } }
            launch { inventoryRepo.observeStockPassbook(medicineId).collect { _detailPassbook.value = it } }
        }
    }

    fun closeMedicineDetail() {
        _selectedMedicineId.value = null
        detailJob?.cancel()
        detailJob = null
    }

    fun saveMedicine(
        id: Long?,
        name: String,
        genericName: String?,
        unitType: String,
        unitsPerStrip: Int,
        stripSellPricePaise: Long,
        stripBuyPricePaise: Long,
        lowStockThresholdUnits: Int,
        openingStrips: Int,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to save medicines.")
            return
        }
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val res = inventoryRepo.saveMedicine(
                id = id,
                name = name,
                genericName = genericName,
                unitType = unitType,
                unitsPerStrip = unitsPerStrip,
                stripSellPricePaise = stripSellPricePaise,
                stripBuyPricePaise = stripBuyPricePaise,
                lowStockThresholdUnits = lowStockThresholdUnits,
                openingStrips = openingStrips,
                actorRole = resolveActorRole()
            )
            _isSaving.value = false
            when (res) {
                is AppResult.Success -> onDone()
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun addStockBatch(
        medicineId: Long,
        strips: Int,
        looseUnits: Int,
        batchNumber: String?,
        expiryEpochDay: Long?,
        buyPricePerStripPaise: Long,
        note: String?,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to add stock.")
            return
        }
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val res = inventoryRepo.addStockBatch(
                medicineId = medicineId,
                strips = strips,
                looseUnits = looseUnits,
                batchNumber = batchNumber,
                expiryEpochDay = expiryEpochDay,
                buyPricePerStripPaise = buyPricePerStripPaise,
                note = note,
                actorRole = resolveActorRole()
            )
            _isSaving.value = false
            when (res) {
                is AppResult.Success -> onDone()
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun setExactStock(
        medicineId: Long,
        targetUnits: Int,
        note: String?,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to adjust stock.")
            return
        }
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val res = inventoryRepo.setExactStock(
                medicineId = medicineId,
                targetUnits = targetUnits,
                note = note,
                actorRole = resolveActorRole()
            )
            _isSaving.value = false
            when (res) {
                is AppResult.Success -> onDone()
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun resetStarterOpeningStock() {
        if (!licenseManager.canWriteData()) {
            _errorBanner.value = "Trial expired. Activate license to adjust stock."
            return
        }
        viewModelScope.launch {
            when (val res = inventoryRepo.resetStarterOpeningStock(resolveActorRole())) {
                is AppResult.Success -> Unit
                is AppResult.Error -> _errorBanner.value = res.message
            }
        }
    }

    fun softDeleteMedicine(id: Long) {
        if (!licenseManager.canWriteData()) {
            _errorBanner.value = "Trial expired. Activate license to delete items."
            return
        }
        viewModelScope.launch {
            when (val res = inventoryRepo.softDeleteMedicine(id, resolveActorRole())) {
                is AppResult.Success -> closeMedicineDetail()
                is AppResult.Error -> _errorBanner.value = res.message
            }
        }
    }

    fun saveQuickService(id: Long?, name: String, amountPaise: Long, onDone: () -> Unit, onError: (String) -> Unit) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to continue.")
            return
        }
        viewModelScope.launch {
            when (val res = inventoryRepo.saveQuickService(id, name, amountPaise, resolveActorRole())) {
                is AppResult.Success -> onDone()
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun deleteQuickService(id: Long) {
        if (!licenseManager.canWriteData()) {
            _errorBanner.value = "Trial expired. Activate license to continue."
            return
        }
        viewModelScope.launch {
            when (val res = inventoryRepo.softDeleteQuickService(id)) {
                is AppResult.Success -> Unit
                is AppResult.Error -> _errorBanner.value = res.message
            }
        }
    }

    suspend fun getKitItems(kitId: Long): List<ComboKitItemEntity> =
        inventoryRepo.getComboKitItems(kitId)

    fun saveComboKit(id: Long?, name: String, items: List<KitItemDraft>, onDone: () -> Unit, onError: (String) -> Unit) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to continue.")
            return
        }
        viewModelScope.launch {
            when (val res = inventoryRepo.saveComboKit(id, name, items, resolveActorRole())) {
                is AppResult.Success -> onDone()
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun deleteComboKit(id: Long) {
        if (!licenseManager.canWriteData()) {
            _errorBanner.value = "Trial expired. Activate license to continue."
            return
        }
        viewModelScope.launch {
            when (val res = inventoryRepo.softDeleteComboKit(id)) {
                is AppResult.Success -> Unit
                is AppResult.Error -> _errorBanner.value = res.message
            }
        }
    }

    class Factory(
        private val inventoryRepo: InventoryRepository,
        private val prefs: AppPrefs,
        private val licenseManager: LicenseManager,
        private val sessionRoleManager: SessionRoleManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DawaViewModel(inventoryRepo, prefs, licenseManager, sessionRoleManager) as T
        }
    }
}
