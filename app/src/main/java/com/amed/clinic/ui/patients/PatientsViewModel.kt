package com.amed.clinic.ui.patients

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.core.security.SessionRoleManager
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.dao.PatientWithBalance
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.db.entities.UdhaarLedgerEntity
import com.amed.clinic.data.local.db.entities.VisitEntity
import com.amed.clinic.data.local.prefs.AppPrefs
import com.amed.clinic.data.local.prefs.ClinicProfile
import com.amed.clinic.data.repository.PatientRepository
import com.amed.clinic.data.repository.RepaymentResult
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

enum class PatientFilter(val label: String) {
    ALL("All"),
    UDHAAR("With Due"),
    TODAY("Today")
}

@Immutable
data class PatientsUndoBanner(
    val message: String,
    val undoAction: () -> Unit
)

@Immutable
data class PatientsUiState(
    val allPatients: List<PatientWithBalance> = emptyList(),
    val filteredPatients: List<PatientWithBalance> = emptyList(),
    val visibleCount: Int = PAGE_SIZE,
    val totalOutstandingPaise: Long = 0L,
    val query: String = "",
    val filter: PatientFilter = PatientFilter.ALL,
    val clinicProfile: ClinicProfile = ClinicProfile(),
    val medicines: List<MedicineWithStock> = emptyList(),
    val quickServices: List<QuickServiceEntity> = emptyList(),
    val comboKits: List<ComboKitEntity> = emptyList()
) {
    companion object {
        const val PAGE_SIZE = 40
    }
}

class PatientsViewModel(
    private val patientRepo: PatientRepository,
    private val visitRepo: VisitRepository,
    private val prefs: AppPrefs,
    private val licenseManager: LicenseManager,
    private val sessionRoleManager: SessionRoleManager
) : ViewModel() {

    private val todayEpochDay: Long = DateFormatters.todayEpochDay()

    private suspend fun resolveActorRole(): String {
        val helperModeOn = prefs.featureToggles.first().helperModeEnabled
        return if (helperModeOn && sessionRoleManager.currentRole.value == ActorRoles.HELPER) {
            ActorRoles.HELPER
        } else {
            ActorRoles.OWNER
        }
    }

    val licenseState: StateFlow<LicenseState> = licenseManager.state

    private val _query = MutableStateFlow("")
    private val _filter = MutableStateFlow(PatientFilter.ALL)
    private val _visibleCount = MutableStateFlow(PatientsUiState.PAGE_SIZE)

    val uiState: StateFlow<PatientsUiState> = combine(
        patientRepo.observePatientsWithBalance(),
        patientRepo.observeTotalOutstandingUdhaar(),
        _query,
        _filter,
        _visibleCount
    ) { patients, totalDue, q, f, limit ->
        val baseFiltered = when (f) {
            PatientFilter.ALL -> patients
            PatientFilter.UDHAAR -> patients.filter { it.udhaarBalancePaise > 0L }
            PatientFilter.TODAY -> patients.filter { it.lastVisitDate == todayEpochDay }
        }
        val searched = if (q.isBlank()) {
            baseFiltered
        } else {
            baseFiltered
                .map {
                    it to FuzzySearchMatcher.scoreMatch(q, it.name, it.phone, it.guardianName, it.villageArea)
                }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .map { it.first }
        }
        PatientsUiState(
            allPatients = patients,
            filteredPatients = searched,
            visibleCount = limit,
            totalOutstandingPaise = totalDue,
            query = q,
            filter = f
        )
    }.combine(
        combine(
            prefs.clinicProfile,
            visitRepo.observeMedicinesWithStock(todayEpochDay),
            visitRepo.observeQuickServices(),
            visitRepo.observeComboKits()
        ) { profile, meds, svcs, kits ->
            listOf(profile, meds, svcs, kits)
        }
    ) { base, extras ->
        @Suppress("UNCHECKED_CAST")
        base.copy(
            clinicProfile = extras[0] as ClinicProfile,
            medicines = extras[1] as List<MedicineWithStock>,
            quickServices = extras[2] as List<QuickServiceEntity>,
            comboKits = extras[3] as List<ComboKitEntity>
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PatientsUiState()
    )

    private val _selectedPatientId = MutableStateFlow<Long?>(null)
    val selectedPatientId: StateFlow<Long?> = _selectedPatientId.asStateFlow()

    private val _detailVisits = MutableStateFlow<List<VisitEntity>>(emptyList())
    val detailVisits: StateFlow<List<VisitEntity>> = _detailVisits.asStateFlow()

    private val _detailPassbook = MutableStateFlow<List<UdhaarLedgerEntity>>(emptyList())
    val detailPassbook: StateFlow<List<UdhaarLedgerEntity>> = _detailPassbook.asStateFlow()

    private val _detailBalancePaise = MutableStateFlow(0L)
    val detailBalancePaise: StateFlow<Long> = _detailBalancePaise.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _undoBanner = MutableStateFlow<PatientsUndoBanner?>(null)
    val undoBanner: StateFlow<PatientsUndoBanner?> = _undoBanner.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private var detailJob: Job? = null
    private var undoTimerJob: Job? = null
    private var lastSaveMs: Long = 0L

    fun onQueryChange(value: String) {
        _query.value = value
        _visibleCount.value = PatientsUiState.PAGE_SIZE
    }

    fun onFilterChange(filter: PatientFilter) {
        _filter.value = filter
        _visibleCount.value = PatientsUiState.PAGE_SIZE
    }

    fun loadMore() {
        _visibleCount.value += PatientsUiState.PAGE_SIZE
    }

    fun openPatientDetail(patientId: Long) {
        _selectedPatientId.value = patientId
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            launch { patientRepo.observeVisitsForPatient(patientId).collect { _detailVisits.value = it } }
            launch { patientRepo.observeUdhaarPassbook(patientId).collect { _detailPassbook.value = it } }
            launch { patientRepo.observeBalanceForPatient(patientId).collect { _detailBalancePaise.value = it } }
        }
    }

    fun closePatientDetail() {
        _selectedPatientId.value = null
        detailJob?.cancel()
        detailJob = null
    }

    fun recordRepayment(
        patientId: Long,
        amountPaise: Long,
        paymentMode: String,
        note: String?,
        shareReceipt: Boolean,
        onSaved: (RepaymentResult, Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to record payments.")
            return
        }
        val now = System.currentTimeMillis()
        if (_isSaving.value || now - lastSaveMs < 1_000L) return
        lastSaveMs = now
        _isSaving.value = true

        viewModelScope.launch {
            val profile = prefs.clinicProfile.first()
            val res = patientRepo.recordUdhaarRepayment(
                patientId = patientId,
                amountPaise = amountPaise,
                paymentMode = paymentMode,
                note = note,
                clinicName = profile.clinicName,
                doctorName = profile.doctorName,
                actorRole = resolveActorRole()
            )
            _isSaving.value = false
            when (res) {
                is AppResult.Success -> {
                    val data = res.data
                    showUndo("Payment recorded - ${data.patientName}") {
                        viewModelScope.launch {
                            patientRepo.undoRepayment(data.patientId, data.paidPaise, resolveActorRole())
                        }
                    }
                    onSaved(data, shareReceipt)
                }
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun updatePatient(
        id: Long,
        name: String,
        phone: String?,
        guardianName: String?,
        villageArea: String?,
        age: Int?,
        notes: String?,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to edit patients.")
            return
        }
        viewModelScope.launch {
            when (val res = patientRepo.updatePatient(id, name, phone, guardianName, villageArea, age, notes, resolveActorRole())) {
                is AppResult.Success -> onDone()
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun softDeletePatient(id: Long) {
        if (!licenseManager.canWriteData()) {
            _errorBanner.value = "Trial expired. Activate license to delete patients."
            return
        }
        viewModelScope.launch {
            when (val res = patientRepo.softDeletePatient(id, resolveActorRole())) {
                is AppResult.Success -> closePatientDetail()
                is AppResult.Error -> _errorBanner.value = res.message
            }
        }
    }

    suspend fun buildRepeatDraft(patientId: Long): VisitDraftPayload? {
        return when (val res = patientRepo.buildRepeatVisitDraft(patientId)) {
            is AppResult.Success -> res.data
            is AppResult.Error -> {
                _errorBanner.value = res.message
                null
            }
        }
    }

    suspend fun loadKitItems(kit: ComboKitEntity) = visitRepo.loadKitPreload(kit)

    fun saveVisitFromPatient(
        draft: VisitDraftPayload,
        shareAfterSave: Boolean,
        onSaved: (SaveVisitResult, Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to save new bills.")
            return
        }
        val now = System.currentTimeMillis()
        if (_isSaving.value || now - lastSaveMs < 1_000L) return
        lastSaveMs = now
        _isSaving.value = true

        viewModelScope.launch {
            val profile = prefs.clinicProfile.first()
            val res = visitRepo.saveVisit(draft, profile.clinicName, profile.doctorName, resolveActorRole())
            _isSaving.value = false
            when (res) {
                is AppResult.Success -> {
                    val saved = res.data
                    showUndo("Saved - ${saved.patientName}") {
                        viewModelScope.launch {
                            visitRepo.undoOrSoftDeleteVisit(saved.visitId, resolveActorRole(), "Undo from Patients")
                        }
                    }
                    onSaved(saved, shareAfterSave)
                }
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    suspend fun getParchiText(visitId: Long, patientName: String): String {
        val profile = prefs.clinicProfile.first()
        return visitRepo.buildParchiTextForVisit(visitId, patientName, profile.clinicName, profile.doctorName)
    }

    suspend fun getVisitItems(visitId: Long) = visitRepo.getVisitItems(visitId)

    fun recordReturn(
        originalVisitId: Long,
        selections: List<com.amed.clinic.data.repository.ReturnItemSelection>,
        refundMode: String,
        note: String,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!licenseManager.canWriteData()) {
            onError("Trial expired. Activate license to save returns.")
            return
        }
        viewModelScope.launch {
            when (val res = visitRepo.recordMedicineReturn(originalVisitId, selections, refundMode, note, resolveActorRole())) {
                is AppResult.Success -> onDone()
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun getReminderText(patientName: String, duePaise: Long): String {
        val p = uiState.value.clinicProfile
        return patientRepo.buildUdhaarReminderText(p.clinicName, p.doctorName, patientName, duePaise)
    }

    fun dismissError() {
        _errorBanner.value = null
    }

    fun dismissUndo() {
        undoTimerJob?.cancel()
        _undoBanner.value = null
    }

    private fun showUndo(message: String, onUndo: () -> Unit) {
        undoTimerJob?.cancel()
        _undoBanner.value = PatientsUndoBanner(message, onUndo)
        undoTimerJob = viewModelScope.launch {
            delay(8_000L)
            _undoBanner.value = null
        }
    }

    class Factory(
        private val patientRepo: PatientRepository,
        private val visitRepo: VisitRepository,
        private val prefs: AppPrefs,
        private val licenseManager: LicenseManager,
        private val sessionRoleManager: SessionRoleManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PatientsViewModel(patientRepo, visitRepo, prefs, licenseManager, sessionRoleManager) as T
        }
    }
}
