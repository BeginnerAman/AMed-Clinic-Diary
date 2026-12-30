package com.amed.clinic.ui.aaj

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.security.SessionRoleManager
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.dao.PatientWithBalance
import com.amed.clinic.data.local.db.dao.PeriodTotals
import com.amed.clinic.data.local.db.dao.VisitWithPatient
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.db.entities.VisitItemEntity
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class UndoSnackbarState(
    val visitId: Long,
    val message: String,
    val warningNote: String? = null,
    val createdNewPatient: Boolean = false
)

@Immutable
data class AajDashboardData(
    val totals: PeriodTotals = PeriodTotals(0L, 0L, 0L, 0L, 0),
    val visits: List<VisitWithPatient> = emptyList(),
    val samplePatientCount: Int = 0,
    val realVisitCount: Int = 0,
    val comboKits: List<ComboKitEntity> = emptyList(),
    val quickServices: List<QuickServiceEntity> = emptyList(),
    val patients: List<PatientWithBalance> = emptyList(),
    val medicines: List<MedicineWithStock> = emptyList(),
    val clinicProfile: ClinicProfile = ClinicProfile()
)

@OptIn(ExperimentalCoroutinesApi::class)
class AajViewModel(
    private val visitRepo: VisitRepository,
    private val maintenanceRepo: MaintenanceRepository,
    private val prefs: AppPrefs,
    private val licenseManager: LicenseManager,
    private val sessionRoleManager: SessionRoleManager
) : ViewModel() {

    private val todayEpochDayFlow = MutableStateFlow(DateFormatters.todayEpochDay())

    val licenseState: StateFlow<LicenseState> = licenseManager.state

    val dashboardData: StateFlow<AajDashboardData> = todayEpochDayFlow.flatMapLatest { day ->
        combine(
            visitRepo.observePeriodTotals(day, day),
            visitRepo.observeVisitsForDate(day),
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
                visitRepo.observeMedicinesWithStock(day),
                prefs.clinicProfile,
                visitRepo.observeNonSampleVisitCount()
            ) { patients, meds, profile, realCount -> listOf(patients, meds, profile, realCount) }
        ) { base, extras ->
            @Suppress("UNCHECKED_CAST")
            base.copy(
                patients = extras[0] as List<PatientWithBalance>,
                medicines = extras[1] as List<MedicineWithStock>,
                clinicProfile = extras[2] as ClinicProfile,
                realVisitCount = extras[3] as Int
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AajDashboardData()
    )

    fun refreshTodayIfChanged() {
        val current = DateFormatters.todayEpochDay()
        if (todayEpochDayFlow.value != current) {
            todayEpochDayFlow.value = current
        }
    }

    private suspend fun resolveActorRole(): String {
        val helperModeOn = prefs.featureToggles.first().helperModeEnabled
        return if (helperModeOn && sessionRoleManager.currentRole.value == ActorRoles.HELPER) {
            ActorRoles.HELPER
        } else {
            ActorRoles.OWNER
        }
    }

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
            onError("Trial expired. Activate license to save new bills.")
            return
        }

        // 1-second double-tap save lock
        val now = System.currentTimeMillis()
        if (_isSaving.value || (now - lastSaveAttemptMs) < 1_000L) return
        lastSaveAttemptMs = now
        _isSaving.value = true

        viewModelScope.launch {
            val profile = prefs.clinicProfile.first()
            val actorRole = resolveActorRole()
            val result = visitRepo.saveVisit(
                draft = draft,
                clinicName = profile.clinicName,
                doctorName = profile.doctorName,
                actorRole = actorRole
            )
            _isSaving.value = false

            when (result) {
                is AppResult.Success -> {
                    _hasSavedDraft.value = false
                    val saved = result.data
                    val warn = when {
                        saved.usedExpiredWarning && saved.usedZeroStockWarning ->
                            "Expired and zero-stock items used. Review stock."
                        saved.usedExpiredWarning ->
                            "Expired batch used. Review expiry dates."
                        saved.usedZeroStockWarning ->
                            "Zero-stock item billed."
                        else -> null
                    }
                    showUndoSnackbar(
                        visitId = saved.visitId,
                        message = "Saved - ${saved.patientName}",
                        warningNote = warn,
                        createdNewPatient = saved.createdNewPatient
                    )
                    onSaved(saved, shareAfterSave)
                }
                is AppResult.Error -> {
                    onError(result.message)
                }
            }
        }
    }

    fun undoVisit(
        visitId: Long,
        reasonNote: String = "Undo save",
        removePatientIfOrphan: Boolean = false
    ) {
        undoTimerJob?.cancel()
        _undoState.value = null
        viewModelScope.launch {
            val actorRole = resolveActorRole()
            when (
                val res = visitRepo.undoOrSoftDeleteVisit(
                    visitId = visitId,
                    actorRole = actorRole,
                    reasonNote = reasonNote,
                    removePatientIfOrphan = removePatientIfOrphan
                )
            ) {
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

    private fun showUndoSnackbar(
        visitId: Long,
        message: String,
        warningNote: String?,
        createdNewPatient: Boolean
    ) {
        undoTimerJob?.cancel()
        _undoState.value = UndoSnackbarState(
            visitId = visitId,
            message = message,
            warningNote = warningNote,
            createdNewPatient = createdNewPatient
        )
        undoTimerJob = viewModelScope.launch {
            delay(8_000L)
            _undoState.value = null
        }
    }

    fun removeSampleData() {
        viewModelScope.launch {
            val actorRole = resolveActorRole()
            when (val res = maintenanceRepo.removeSampleDataOnly(actorRole)) {
                is AppResult.Success -> Unit
                is AppResult.Error -> _bannerError.value = res.message
            }
        }
    }

    suspend fun getVisitItems(visitId: Long): List<VisitItemEntity> =
        visitRepo.getVisitItems(visitId)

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
        private val licenseManager: LicenseManager,
        private val sessionRoleManager: SessionRoleManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AajViewModel(visitRepo, maintenanceRepo, prefs, licenseManager, sessionRoleManager) as T
        }
    }
}
