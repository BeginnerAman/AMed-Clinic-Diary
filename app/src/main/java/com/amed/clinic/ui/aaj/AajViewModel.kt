package com.amed.clinic.ui.aaj

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.dao.PatientWithBalance
import com.amed.clinic.data.local.db.dao.PeriodTotals
import com.amed.clinic.data.local.db.dao.VisitWithPatient
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.prefs.AppPrefs
import com.amed.clinic.data.local.prefs.ClinicProfile
import com.amed.clinic.data.repository.MaintenanceRepository
import com.amed.clinic.data.repository.SaveVisitResult
import com.amed.clinic.data.repository.VisitDraftPayload
import com.amed.clinic.data.repository.VisitRepository
import com.amed.clinic.domain.licensing.LicenseManager
import com.amed.clinic.domain.licensing.LicenseState
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.AppResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class UndoSnackbarState(
    val visitId: Long,
    val message: String,
    val warningNote: String? = null
)

@Immutable
data class AajDashboardData(
    val totals: PeriodTotals = PeriodTotals(0L, 0L, 0L, 0L, 0),
    val visits: List<VisitWithPatient> = emptyList(),
    val samplePatientCount: Int = 0,
    val comboKits: List<ComboKitEntity> = emptyList(),
    val quickServices: List<QuickServiceEntity> = emptyList(),
    val patients: List<PatientWithBalance> = emptyList(),
    val medicines: List<MedicineWithStock> = emptyList(),
    val clinicProfile: ClinicProfile = ClinicProfile()
)

class AajViewModel(
    private val visitRepo: VisitRepository,
    private val maintenanceRepo: MaintenanceRepository,
    private val prefs: AppPrefs,
    private val licenseManager: LicenseManager
) : ViewModel() {

    private val todayEpochDay: Long = DateFormatters.todayEpochDay()

    val licenseState: StateFlow<LicenseState> = licenseManager.state

    val dashboardData: StateFlow<AajDashboardData> = combine(
        visitRepo.observePeriodTotals(todayEpochDay, todayEpochDay),
        visitRepo.observeVisitsForDate(todayEpochDay),
        maintenanceRepo.observeSamplePatientCount(),
        visitRepo.observeComboKits(),
        visitRepo.observeQuickServices()
    ) { totals, visits, sampleCount, kits, services ->
        AajDashboardData(
            totals = totals,
            visits = visits,
            samplePatientCount = sampleCount,
            comboKits = kits,
            quickServices = services
        )
    }.combine(
        combine(
            visitRepo.observePatientsWithBalance(),
            visitRepo.observeMedicinesWithStock(todayEpochDay),
            prefs.clinicProfile
        ) { patients, meds, profile -> Triple(patients, meds, profile) }
    ) { base, (patients, meds, profile) ->
        base.copy(
            patients = patients,
            medicines = meds,
            clinicProfile = profile
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AajDashboardData()
    )

    private val _hasSavedDraft = MutableStateFlow(false)
    val hasSavedDraft: StateFlow<Boolean> = _hasSavedDraft.asStateFlow()

    private val _undoState = MutableStateFlow<UndoSnackbarState?>(null)
    val undoState: StateFlow<UndoSnackbarState?> = _undoState.asStateFlow()

    private val _bannerError = MutableStateFlow<String?>(null)
    val bannerError: StateFlow<String?> = _bannerError.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private var lastSaveAttemptMs: Long = 0L
    private var undoTimerJob: Job? = null

    init {
        refreshDraftIndicator()
    }

    fun refreshDraftIndicator() {
        viewModelScope.launch {
            _hasSavedDraft.value = visitRepo.loadDraft() != null
        }
    }

    suspend fun loadDraft(): VisitDraftPayload? = visitRepo.loadDraft()

    fun saveDraftAsync(draft: VisitDraftPayload) {
        viewModelScope.launch {
            visitRepo.saveDraft(draft)
            _hasSavedDraft.value = draft.selectedPatientId != null ||
                draft.patientName.isNotBlank() ||
                draft.items.isNotEmpty() ||
                draft.manualTotalOverridePaise != null
        }
    }

    fun clearDraftAsync() {
        viewModelScope.launch {
            visitRepo.clearDraft()
            _hasSavedDraft.value = false
        }
    }

    suspend fun loadKitItems(kit: ComboKitEntity) = visitRepo.loadKitPreload(kit)

    fun saveVisit(
        draft: VisitDraftPayload,
        shareAfterSave: Boolean,
        onSaved: (SaveVisitResult, Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!licenseManager.canWriteData()) {
            onError("Trial khatam ho gaya hai - naya bill save karne ke liye license activate karein.")
            return
        }

        // 1-second double-tap save lock
        val now = System.currentTimeMillis()
        if (_isSaving.value || (now - lastSaveAttemptMs) < 1_000L) return
        lastSaveAttemptMs = now
        _isSaving.value = true

        viewModelScope.launch {
            val profile = prefs.clinicProfile.first()
            val result = visitRepo.saveVisit(
                draft = draft,
                clinicName = profile.clinicName,
                doctorName = profile.doctorName,
                actorRole = ActorRoles.OWNER
            )
            _isSaving.value = false

            when (result) {
                is AppResult.Success -> {
                    _hasSavedDraft.value = false
                    val saved = result.data
                    val warn = when {
                        saved.usedExpiredWarning && saved.usedZeroStockWarning ->
                            "Expire aur zero-stock dawa use hui - stock check karein."
                        saved.usedExpiredWarning ->
                            "Expire dawa use hui - batch check karein."
                        saved.usedZeroStockWarning ->
                            "Stock khatam tha - bill ban gaya."
                        else -> null
                    }
                    showUndoSnackbar(
                        visitId = saved.visitId,
                        message = "Save ho gaya - ${saved.patientName}",
                        warningNote = warn
                    )
                    onSaved(saved, shareAfterSave)
                }
                is AppResult.Error -> {
                    onError(result.message)
                }
            }
        }
    }

    fun undoVisit(visitId: Long, reasonNote: String = "Undo save") {
        undoTimerJob?.cancel()
        _undoState.value = null
        viewModelScope.launch {
            when (val res = visitRepo.undoOrSoftDeleteVisit(visitId, ActorRoles.OWNER, reasonNote)) {
                is AppResult.Success -> Unit
                is AppResult.Error -> _bannerError.value = res.message
            }
        }
    }

    fun dismissUndo() {
        undoTimerJob?.cancel()
        _undoState.value = null
    }

    fun dismissBannerError() {
        _bannerError.value = null
    }

    private fun showUndoSnackbar(visitId: Long, message: String, warningNote: String?) {
        undoTimerJob?.cancel()
        _undoState.value = UndoSnackbarState(visitId = visitId, message = message, warningNote = warningNote)
        undoTimerJob = viewModelScope.launch {
            delay(8_000L)
            _undoState.value = null
        }
    }

    fun removeSampleData() {
        viewModelScope.launch {
            when (val res = maintenanceRepo.removeSampleDataOnly(ActorRoles.OWNER)) {
                is AppResult.Success -> Unit
                is AppResult.Error -> _bannerError.value = res.message
            }
        }
    }

    suspend fun getParchiText(visit: VisitWithPatient): String {
        val profile = prefs.clinicProfile.first()
        return visitRepo.buildParchiTextForVisit(
            visitId = visit.id,
            patientName = visit.patientName,
            clinicName = profile.clinicName,
            doctorName = profile.doctorName
        )
    }

    class Factory(
        private val visitRepo: VisitRepository,
        private val maintenanceRepo: MaintenanceRepository,
        private val prefs: AppPrefs,
        private val licenseManager: LicenseManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AajViewModel(visitRepo, maintenanceRepo, prefs, licenseManager) as T
        }
    }
}
