package com.amed.clinic.ui.patients

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.share.ShareHelper
import com.amed.clinic.data.local.db.dao.PatientWithBalance
import com.amed.clinic.data.local.db.entities.UdhaarLedgerEntity
import com.amed.clinic.data.local.db.entities.VisitEntity
import com.amed.clinic.data.local.db.entities.VisitItemEntity
import com.amed.clinic.data.repository.VisitDraftPayload
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.domain.model.UdhaarEntryTypes
import com.amed.clinic.domain.model.VisitEntryTypes
import com.amed.clinic.ui.aaj.BillEntrySheet
import com.amed.clinic.ui.aaj.QuickChip
import com.amed.clinic.ui.components.AMedConfirmDialog
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EmptyStateCard
import com.amed.clinic.ui.components.FlatSearchBar
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedChipShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch

@Composable
fun PatientsScreen(
    viewModel: PatientsViewModel,
    isHelperLocked: Boolean = false,
    onRequestOwnerUnlock: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedPatientId by viewModel.selectedPatientId.collectAsStateWithLifecycle()
    val detailVisits by viewModel.detailVisits.collectAsStateWithLifecycle()
    val detailPassbook by viewModel.detailPassbook.collectAsStateWithLifecycle()
    val detailBalancePaise by viewModel.detailBalancePaise.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val undoBanner by viewModel.undoBanner.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()

    var activeBillDraft by remember { mutableStateOf<VisitDraftPayload?>(null) }
    var returnDialogState by remember { mutableStateOf<Pair<Long, List<VisitItemEntity>>?>(null) }

    val selectedPatient = remember(selectedPatientId, state.allPatients) {
        selectedPatientId?.let { id -> state.allPatients.firstOrNull { it.id == id } }
    }

    val visiblePatients = remember(state.filteredPatients, state.visibleCount) {
        state.filteredPatients.take(state.visibleCount)
    }
    val hasMore = state.filteredPatients.size > state.visibleCount

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sticky Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Patients",
                    style = AMedTextStyles.ScreenTitle,
                    modifier = Modifier.weight(1f)
                )
                if (state.totalOutstandingPaise > 0L) {
                    Surface(
                        shape = AMedChipShape,
                        color = AMedColors.AlertRedSoft,
                        border = BorderStroke(1.dp, AMedColors.AlertRed.copy(alpha = 0.3f)),
                        shadowElevation = 0.dp
                    ) {
                        Text(
                            text = "Total Due ${CurrencyFormatter.formatPaise(state.totalOutstandingPaise)}",
                            style = AMedTextStyles.Caption.copy(
                                color = AMedColors.AlertRed,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Sticky Fuzzy Search + Filters
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AMedSpacing.ScreenHorizontal),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlatSearchBar(
                    value = state.query,
                    onValueChange = { viewModel.onQueryChange(it) },
                    placeholder = "Search patients...",
                    showMicIcon = true
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PatientFilter.entries.forEach { f ->
                        QuickChip(
                            label = f.label,
                            selected = state.filter == f,
                            selectedBg = if (f == PatientFilter.UDHAAR) AMedColors.AlertRedSoft else AMedColors.PrimaryTealSoft,
                            selectedFg = if (f == PatientFilter.UDHAAR) AMedColors.AlertRed else AMedColors.PrimaryTealDark,
                            onClick = { viewModel.onFilterChange(f) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = AMedSpacing.ScreenHorizontal, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorBanner != null) {
                    item(key = "err_banner") {
                        StatusBanner(
                            message = errorBanner.orEmpty(),
                            tone = BannerTone.ERROR,
                            actionLabel = "OK",
                            onActionClick = { viewModel.dismissError() }
                        )
                    }
                }

                if (visiblePatients.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_lucide_users,
                            title = if (state.query.isNotBlank()) "No matching patients" else "No patients yet",
                            subtitle = if (state.query.isNotBlank()) {
                                "Try a different spelling, village, or phone number."
                            } else {
                                "Create your first bill from the Today tab."
                            }
                        )
                    }
                } else {
                    items(items = visiblePatients, key = { it.id }) { p ->
                        PatientDirectoryCard(
                            patient = p,
                            onClick = { viewModel.openPatientDetail(p.id) }
                        )
                    }
                    if (hasMore) {
                        item(key = "load_more") {
                            OutlinedFlatButton(
                                text = "Load More (${state.filteredPatients.size - state.visibleCount} left)",
                                onClick = { viewModel.loadMore() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item(key = "pad") { Spacer(modifier = Modifier.height(56.dp)) }
            }
        }

        // Undo snackbar
        undoBanner?.let { undo ->
            Surface(
                shape = AMedCardShape,
                color = AMedColors.TextPrimary,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = undo.message,
                        style = AMedTextStyles.Label.copy(color = Color.White),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Undo",
                        style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealSoft, fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .clip(AMedControlShape)
                            .clickable {
                                viewModel.dismissUndo()
                                undo.undoAction()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    // Patient Detail Full-Screen Modal
    selectedPatient?.let { patient ->
        PatientDetailSheet(
            patient = patient,
            liveBalancePaise = detailBalancePaise,
            visits = detailVisits,
            passbook = detailPassbook,
            isSaving = isSaving,
            onDismiss = { viewModel.closePatientDetail() },
            onNewVisit = {
                activeBillDraft = VisitDraftPayload(
                    selectedPatientId = patient.id,
                    patientName = patient.name,
                    patientPhone = patient.phone.orEmpty(),
                    guardianName = patient.guardianName.orEmpty(),
                    villageArea = patient.villageArea.orEmpty(),
                    ageText = patient.age?.toString().orEmpty()
                )
            },
            onRepeatVisit = {
                scope.launch {
                    activeBillDraft = viewModel.buildRepeatDraft(patient.id)
                }
            },
            onRecordRepayment = { amt, mode, note, share, onErr, onDone ->
                viewModel.recordRepayment(
                    patientId = patient.id,
                    amountPaise = amt,
                    paymentMode = mode,
                    note = note,
                    shareReceipt = share,
                    onSaved = { res, shouldShare ->
                        onDone()
                        if (shouldShare) {
                            ShareHelper.shareToPatient(context, res.patientPhone, res.receiptText, "Share Receipt")
                        }
                    },
                    onError = onErr
                )
            },
            onShareReminder = {
                val txt = viewModel.getReminderText(patient.name, detailBalancePaise)
                ShareHelper.shareToPatient(context, patient.phone, txt, "Payment Reminder")
            },
            onShareVisit = { visit ->
                scope.launch {
                    val txt = viewModel.getParchiText(visit.id, patient.name)
                    ShareHelper.shareToPatient(context, patient.phone, txt, "Share Prescription")
                }
            },
            onReturnVisit = { visit ->
                scope.launch {
                    val items = viewModel.getVisitItems(visit.id)
                    returnDialogState = visit.id to items
                }
            },
            onUpdatePatient = { name, phone, guardian, village, age, notes, onErr, onDone ->
                viewModel.updatePatient(patient.id, name, phone, guardian, village, age, notes, onDone, onErr)
            },
            onDeletePatient = {
                if (isHelperLocked) onRequestOwnerUnlock() else viewModel.softDeletePatient(patient.id)
            }
        )
    }

    returnDialogState?.let { (visitId, items) ->
        ReturnExchangeDialog(
            items = items,
            onConfirmReturn = { selections, refundMode, note, onErr ->
                viewModel.recordReturn(visitId, selections, refundMode, note, {
                    returnDialogState = null
                }, onErr)
            },
            onDismiss = { returnDialogState = null }
        )
    }

    // Reuse BillEntrySheet directly for + Nayi Parchi & Pichli Baar Wali Dawa
    activeBillDraft?.let { draft ->
        BillEntrySheet(
            initialDraft = draft,
            patients = state.allPatients,
            medicines = state.medicines,
            quickServices = state.quickServices,
            comboKits = state.comboKits,
            isSaving = isSaving,
            onLoadKit = { kit -> viewModel.loadKitItems(kit) },
            onSaveDraft = { /* Keep patient repeat drafts isolated */ },
            onDiscardDraft = { activeBillDraft = null },
            onSaveVisit = { payload, shareAfterSave, onError ->
                viewModel.saveVisitFromPatient(
                    draft = payload,
                    shareAfterSave = shareAfterSave,
                    onSaved = { saved, shouldShare ->
                        activeBillDraft = null
                        if (shouldShare) {
                            ShareHelper.shareToPatient(context, saved.patientPhone, saved.parchiText)
                        }
                    },
                    onError = onError
                )
            },
            onDismiss = { activeBillDraft = null }
        )
    }
}

@Composable
private fun PatientDirectoryCard(
    patient: PatientWithBalance,
    onClick: () -> Unit
) {
    val sub = listOfNotNull(
        patient.guardianName,
        patient.villageArea,
        patient.age?.let { "${it}y" },
        patient.phone,
        patient.lastVisitDate?.let { DateFormatters.formatShortEpochDay(it) }
    ).joinToString(" - ")
    val initials = remember(patient.name) { makeInitials(patient.name) }
    val hasDue = patient.udhaarBalancePaise > 0L

    BentoCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (hasDue) AMedColors.AlertRedSoft else AMedColors.PrimaryTealSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = AMedTextStyles.Label.copy(
                        color = if (hasDue) AMedColors.AlertRed else AMedColors.PrimaryTealDark,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = patient.name,
                    style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (sub.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = sub,
                        style = AMedTextStyles.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (hasDue) {
                Surface(
                    shape = AMedChipShape,
                    color = AMedColors.AlertRedSoft,
                    border = BorderStroke(1.dp, AMedColors.AlertRed.copy(alpha = 0.25f)),
                    shadowElevation = 0.dp
                ) {
                    AmountText(
                        text = "${CurrencyFormatter.formatPaise(patient.udhaarBalancePaise)} Due",
                        color = AMedColors.AlertRed,
                        style = AMedTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            } else {
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_chevron_right),
                    contentDescription = null,
                    tint = AMedColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun makeInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "P"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

@Composable
private fun PatientDetailSheet(
    patient: PatientWithBalance,
    liveBalancePaise: Long,
    visits: List<VisitEntity>,
    passbook: List<UdhaarLedgerEntity>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onNewVisit: () -> Unit,
    onRepeatVisit: () -> Unit,
    onRecordRepayment: (Long, String, String, Boolean, (String) -> Unit, () -> Unit) -> Unit,
    onShareReminder: () -> Unit,
    onShareVisit: (VisitEntity) -> Unit,
    onReturnVisit: (VisitEntity) -> Unit,
    onUpdatePatient: (String, String, String, String, Int?, String, (String) -> Unit, () -> Unit) -> Unit,
    onDeletePatient: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Visits, 1 = Udhaar Passbook
    var showJamaDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val sub = listOfNotNull(
        patient.guardianName,
        patient.villageArea,
        patient.age?.let { "${it}y" },
        patient.phone
    ).joinToString(" - ")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AMedColors.Background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AMedColors.SurfaceCard)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_x),
                        contentDescription = "Close",
                        tint = AMedColors.TextPrimary
                    )
                }
                Text(
                    text = patient.name,
                    style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showEditDialog = true }) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_file_pen_line),
                        contentDescription = "Edit",
                        tint = AMedColors.TextMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_trash_2),
                        contentDescription = "Delete",
                        tint = AMedColors.AlertRed,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(AMedSpacing.ScreenHorizontal),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Summary Card
                item(key = "header") {
                    val hasDue = liveBalancePaise > 0L
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (hasDue) AMedColors.AlertRedSoft else AMedColors.PrimaryTealSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = makeInitials(patient.name),
                                    style = AMedTextStyles.CardTitle.copy(
                                        color = if (hasDue) AMedColors.AlertRed else AMedColors.PrimaryTealDark,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = patient.name, style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp))
                                if (sub.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(text = sub, style = AMedTextStyles.Caption)
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (hasDue) "Balance Due" else "Status",
                                    style = AMedTextStyles.Caption
                                )
                                AmountText(
                                    text = if (hasDue) CurrencyFormatter.formatPaise(liveBalancePaise) else "Paid",
                                    color = if (hasDue) AMedColors.AlertRed else AMedColors.PaidGreen,
                                    style = AMedTextStyles.HeroKpi
                                )
                            }
                        }
                    }
                }

                // Quick Actions (balanced 2-column layout; Collect/Remind prominent only when Due > 0)
                item(key = "actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryFlatButton(
                                text = "New Bill",
                                iconRes = R.drawable.ic_lucide_plus,
                                onClick = onNewVisit,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedFlatButton(
                                text = "Repeat Last",
                                iconRes = R.drawable.ic_lucide_rotate_ccw,
                                enabled = visits.isNotEmpty(),
                                borderColor = AMedColors.PrimaryTeal,
                                contentColor = AMedColors.PrimaryTealDark,
                                onClick = onRepeatVisit,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (liveBalancePaise > 0L) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedFlatButton(
                                    text = "Collect Due",
                                    iconRes = R.drawable.ic_lucide_wallet,
                                    onClick = { showJamaDialog = true },
                                    borderColor = AMedColors.PaidGreen,
                                    contentColor = AMedColors.PaidGreen,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedFlatButton(
                                    text = "Remind",
                                    iconRes = R.drawable.ic_lucide_message_circle,
                                    onClick = onShareReminder,
                                    borderColor = AMedColors.AlertRed.copy(alpha = 0.5f),
                                    contentColor = AMedColors.AlertRed,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Segmented Tab Switcher
                item(key = "switcher") {
                    Surface(
                        shape = AMedChipShape,
                        color = AMedColors.SurfaceCard,
                        border = BorderStroke(1.dp, AMedColors.Border),
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                0 to "Visits (${visits.size})",
                                1 to "Payments (${passbook.size})"
                            ).forEach { (idx, label) ->
                                val selected = activeTab == idx
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(AMedChipShape)
                                        .background(if (selected) AMedColors.PrimaryTealSoft else Color.Transparent)
                                        .clickable { activeTab = idx }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = AMedTextStyles.Label.copy(
                                            color = if (selected) AMedColors.PrimaryTealDark else AMedColors.TextMuted,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeTab == 0) {
                    if (visits.isEmpty()) {
                        item(key = "no_visits") {
                            EmptyStateCard(
                                iconRes = R.drawable.ic_lucide_file_pen_line,
                                title = "No visits recorded",
                                subtitle = "Tap New Bill to create a prescription."
                            )
                        }
                    } else {
                        items(items = visits, key = { it.id }) { visit ->
                            val modeLabel = PaymentModes.displayLabel(visit.paymentSummaryMode)
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = visit.complaintNote?.takeIf { it.isNotBlank() } ?: "OPD Visit",
                                            style = AMedTextStyles.CardTitle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${DateFormatters.formatEpochDay(visit.visitDate)} - $modeLabel",
                                            style = AMedTextStyles.Caption
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    AmountText(
                                        text = if (visit.isFree) "Free" else CurrencyFormatter.formatPaise(visit.netAmountPaise),
                                        color = if (visit.udhaarPaise > 0L || visit.entryType == VisitEntryTypes.RETURN) AMedColors.AlertRed else AMedColors.TextPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (visit.entryType == VisitEntryTypes.VISIT) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(AMedColors.Background)
                                                .clickable { onReturnVisit(visit) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_lucide_rotate_ccw),
                                                contentDescription = "Return",
                                                tint = AMedColors.TextMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(AMedColors.PrimaryTealSoft)
                                            .clickable { onShareVisit(visit) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_lucide_share_2),
                                            contentDescription = "Share",
                                            tint = AMedColors.PrimaryTealDark,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (liveBalancePaise == 0L) {
                        item(key = "advance_link") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = "+ Record Payment / Advance",
                                    style = AMedTextStyles.Label.copy(
                                        color = AMedColors.PrimaryTealDark,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    modifier = Modifier
                                        .clip(AMedControlShape)
                                        .clickable { showJamaDialog = true }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    if (passbook.isEmpty()) {
                        item(key = "no_passbook") {
                            EmptyStateCard(
                                iconRes = R.drawable.ic_lucide_wallet,
                                title = "No pending dues",
                                subtitle = "Dues and payments will appear here."
                            )
                        }
                    } else {
                        items(items = passbook, key = { it.id }) { entry ->
                            val isDebit = entry.deltaPaise > 0L
                            val color = if (isDebit) AMedColors.AlertRed else AMedColors.PaidGreen
                            val sign = if (isDebit) "+" else "-"
                            val absAmt = kotlin.math.abs(entry.deltaPaise)
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.note?.takeIf { it.isNotBlank() } ?: when (entry.entryType) {
                                                UdhaarEntryTypes.REPAYMENT -> "Payment (${PaymentModes.displayLabel(entry.paymentMode)})"
                                                UdhaarEntryTypes.BILL_DUE -> "Bill Due"
                                                else -> entry.entryType
                                            },
                                            style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${DateFormatters.formatEpochDay(entry.entryDate)} - Balance: ${CurrencyFormatter.formatPaise(entry.balanceAfterPaise)}",
                                            style = AMedTextStyles.Caption.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                    AmountText(
                                        text = "$sign${CurrencyFormatter.formatPaise(absAmt)}",
                                        color = color
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJamaDialog) {
        JamaKareinDialog(
            patientName = patient.name,
            currentDuePaise = liveBalancePaise,
            isSaving = isSaving,
            onSave = { amt, mode, note, share, onErr ->
                onRecordRepayment(amt, mode, note, share, onErr) {
                    showJamaDialog = false
                }
            },
            onDismiss = { showJamaDialog = false }
        )
    }

    if (showEditDialog) {
        EditPatientDialog(
            patient = patient,
            onSave = { name, phone, guardian, village, age, notes, onErr ->
                onUpdatePatient(name, phone, guardian, village, age, notes, onErr) {
                    showEditDialog = false
                }
            },
            onDismiss = { showEditDialog = false }
        )
    }

    if (showDeleteConfirm) {
        AMedConfirmDialog(
            title = "Delete Patient?",
            message = "${patient.name} will remain in the Recycle Bin for 30 days.",
            confirmLabel = "Delete",
            onConfirm = {
                showDeleteConfirm = false
                onDeletePatient()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
