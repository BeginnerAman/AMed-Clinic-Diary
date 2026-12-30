package com.amed.clinic.ui.aaj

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.share.ShareHelper
import com.amed.clinic.data.local.db.dao.VisitWithPatient
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.VisitItemEntity
import com.amed.clinic.data.repository.VisitDraftPayload
import com.amed.clinic.domain.licensing.KeyVerificationResult
import com.amed.clinic.domain.licensing.LicensePlan
import com.amed.clinic.domain.licensing.LicenseState
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.ui.components.AMedConfirmDialog
import com.amed.clinic.ui.components.AMedFormDialog
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EmptyStateCard
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.SectionHeader
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.gate.LicenseActivationDialog
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedChipShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch

@Composable
fun AajScreen(
    viewModel: AajViewModel,
    isHelperLocked: Boolean = false,
    showBackupReminder: Boolean = false,
    onOpenBackup: () -> Unit = {},
    onDismissBackupReminder: () -> Unit = {},
    onRequestOwnerUnlock: () -> Unit = {},
    onActivateLicenseKey: suspend (String) -> KeyVerificationResult
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val data by viewModel.dashboardData.collectAsStateWithLifecycle()
    val licenseState by viewModel.licenseState.collectAsStateWithLifecycle()
    val hasSavedDraft by viewModel.hasSavedDraft.collectAsStateWithLifecycle()
    val undoState by viewModel.undoState.collectAsStateWithLifecycle()
    val bannerError by viewModel.bannerError.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var activeSheetDraft by remember { mutableStateOf<VisitDraftPayload?>(null) }
    var pendingKitOverwrite by remember { mutableStateOf<ComboKitEntity?>(null) }
    var showSampleConfirm by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var selectedVisitForAction by remember { mutableStateOf<VisitWithPatient?>(null) }
    var selectedVisitItems by remember { mutableStateOf<List<VisitItemEntity>>(emptyList()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshTodayIfChanged()
    }

    LaunchedEffect(selectedVisitForAction?.id) {
        val v = selectedVisitForAction
        selectedVisitItems = if (v != null) viewModel.getVisitItems(v.id) else emptyList()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AMedSpacing.ScreenHorizontal, end = 6.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.app_header_title),
                    style = AMedTextStyles.ScreenTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (hasSavedDraft) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                activeSheetDraft = viewModel.loadDraft() ?: VisitDraftPayload()
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_file_pen_line),
                            contentDescription = "Open Draft",
                            tint = AMedColors.WarningAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                HeaderLicenseBadge(
                    state = licenseState,
                    onClick = { showLicenseDialog = true }
                )
                Spacer(modifier = Modifier.width(10.dp))
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = AMedSpacing.ScreenHorizontal, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(AMedSpacing.CardGap)
            ) {
                if (bannerError != null) {
                    item(key = "banner_err") {
                        StatusBanner(
                            message = bannerError.orEmpty(),
                            tone = BannerTone.ERROR,
                            actionLabel = "OK",
                            onActionClick = { viewModel.dismissBannerError() }
                        )
                    }
                }

                // Trial / License Renewal / Read-Only Warning Banner
                when (val ls = licenseState) {
                    is LicenseState.ReadOnlyExpired -> {
                        item(key = "license_expired") {
                            StatusBanner(
                                message = ls.reasonMessage,
                                tone = BannerTone.ERROR,
                                actionLabel = if (ls.isLicenseExpired) "Renew" else "Activate",
                                onActionClick = { showLicenseDialog = true }
                            )
                        }
                    }
                    is LicenseState.Licensed -> if (ls.showRenewalBanner) {
                        val days = ls.daysLeft ?: 0
                        val renewalMsg = when (days) {
                            0 -> "License expires today."
                            1 -> "1 day left in license."
                            else -> "$days days left in license."
                        }
                        item(key = "license_renewal_warn") {
                            StatusBanner(
                                message = renewalMsg,
                                tone = BannerTone.WARNING,
                                actionLabel = "Renew",
                                onActionClick = { showLicenseDialog = true }
                            )
                        }
                    }
                    is LicenseState.Trial -> if (ls.showWarningBanner) {
                        val trialMsg = if (ls.daysLeft == 1) {
                            "1 day left in trial."
                        } else {
                            "${ls.daysLeft} days left in trial."
                        }
                        item(key = "license_warn") {
                            StatusBanner(
                                message = trialMsg,
                                tone = BannerTone.WARNING,
                                actionLabel = "Activate",
                                onActionClick = { showLicenseDialog = true }
                            )
                        }
                    }
                    else -> Unit
                }

                // Smart external backup nudge: only after real clinic entries exist, and snoozable.
                if (showBackupReminder && !isHelperLocked && data.realVisitCount > 0) {
                    item(key = "backup_reminder") {
                        StatusBanner(
                            message = "Back up your clinic data safely.",
                            tone = BannerTone.INFO,
                            actionLabel = "Back up",
                            onActionClick = onOpenBackup,
                            onDismissClick = onDismissBackupReminder
                        )
                    }
                }

                // 1-Tap Sample Data Cleanup Banner
                if (data.samplePatientCount > 0) {
                    item(key = "sample_banner") {
                        StatusBanner(
                            message = "Viewing sample data.",
                            tone = BannerTone.INFO,
                            actionLabel = "Remove",
                            onActionClick = { showSampleConfirm = true }
                        )
                    }
                }

                // Bento 2x2 Summary Grid
                item(key = "bento_1") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AMedSpacing.CardGap)
                    ) {
                        BentoCard(
                            modifier = Modifier.weight(1f),
                            containerColor = AMedColors.PrimaryTealSoft,
                            borderColor = AMedColors.PrimaryTeal.copy(alpha = 0.25f),
                            onClick = if (isHelperLocked) onRequestOwnerUnlock else null
                        ) {
                            Text(
                                text = stringResource(R.string.label_aaj_ki_kamai),
                                style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            AmountText(
                                text = if (isHelperLocked) "PIN" else CurrencyFormatter.formatPaise(data.totals.totalEarningsPaise),
                                color = AMedColors.PrimaryTealDark,
                                style = AMedTextStyles.HeroKpi
                            )
                        }
                        BentoCard(
                            modifier = Modifier.weight(1f),
                            onClick = if (isHelperLocked) onRequestOwnerUnlock else null
                        ) {
                            Text(
                                text = stringResource(R.string.label_cash_upi),
                                style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            AmountText(
                                text = if (isHelperLocked) "PIN" else "${CurrencyFormatter.formatPaise(data.totals.cashCollectedPaise)} / ${CurrencyFormatter.formatPaise(data.totals.upiCollectedPaise)}",
                                color = AMedColors.TextPrimary,
                                style = AMedTextStyles.NumericAmount
                            )
                        }
                    }
                }

                item(key = "bento_2") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AMedSpacing.CardGap)
                    ) {
                        BentoCard(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_aaj_ka_udhaar),
                                style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            AmountText(
                                text = CurrencyFormatter.formatPaise(data.totals.udhaarGivenPaise),
                                color = if (data.totals.udhaarGivenPaise > 0L) AMedColors.AlertRed else AMedColors.TextPrimary,
                                style = AMedTextStyles.HeroKpi
                            )
                        }
                        BentoCard(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_aaj_ke_patient),
                                style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            AmountText(
                                text = data.totals.visitCount.toString(),
                                color = AMedColors.TextPrimary,
                                style = AMedTextStyles.HeroKpi
                            )
                        }
                    }
                }

                // Quick 1-Tap Combo Kits Row
                if (data.comboKits.isNotEmpty()) {
                    item(key = "kits_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            data.comboKits.forEach { kit ->
                                QuickChip(
                                    label = kit.name,
                                    selected = false,
                                    onClick = {
                                        if (!licenseState.canWriteData) {
                                            showLicenseDialog = true
                                            return@QuickChip
                                        }
                                        if (hasSavedDraft) {
                                            pendingKitOverwrite = kit
                                        } else {
                                            scope.launch {
                                                val preload = viewModel.loadKitItems(kit)
                                                activeSheetDraft = VisitDraftPayload(
                                                    complaintNote = kit.name,
                                                    items = preload.items
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                item(key = "visits_header") {
                    SectionHeader(
                        title = stringResource(R.string.label_aaj_ke_visits),
                        trailingText = if (hasSavedDraft) "Resume Draft" else null,
                        onTrailingClick = {
                            scope.launch {
                                activeSheetDraft = viewModel.loadDraft() ?: VisitDraftPayload()
                            }
                        },
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (data.visits.isEmpty()) {
                    item(key = "visits_empty") {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_lucide_file_pen_line,
                            title = stringResource(R.string.empty_visits_title),
                            subtitle = stringResource(R.string.empty_visits_subtitle)
                        )
                    }
                } else {
                    items(items = data.visits, key = { it.id }) { visit ->
                        VisitRowCard(
                            visit = visit,
                            onClick = { selectedVisitForAction = visit },
                            onShareClick = {
                                scope.launch {
                                    val parchi = viewModel.getParchiText(visit)
                                    val phone = data.patients.firstOrNull { it.id == visit.patientId }?.phone
                                    ShareHelper.shareToPatient(context, phone, parchi)
                                }
                            }
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }

        // Floating Undo Snackbar + Thumb-friendly Bottom CTA
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(AMedColors.Background)
                .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            undoState?.let { undo ->
                Surface(
                    shape = AMedCardShape,
                    color = AMedColors.TextPrimary,
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = undo.message,
                                style = AMedTextStyles.Label.copy(color = Color.White, fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (undo.warningNote != null) {
                                Text(
                                    text = undo.warningNote,
                                    style = AMedTextStyles.Caption.copy(color = AMedColors.WarningAmberSoft),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Undo",
                            style = AMedTextStyles.Label.copy(
                                color = AMedColors.PrimaryTealSoft,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier
                                .clip(AMedControlShape)
                                .clickable {
                                    viewModel.undoVisit(
                                        visitId = undo.visitId,
                                        removePatientIfOrphan = undo.createdNewPatient
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            PrimaryFlatButton(
                text = if (hasSavedDraft) "Resume Draft / New Bill" else stringResource(R.string.action_new_patient_bill),
                iconRes = R.drawable.ic_lucide_plus,
                onClick = {
                    if (!licenseState.canWriteData) {
                        showLicenseDialog = true
                        return@PrimaryFlatButton
                    }
                    scope.launch {
                        activeSheetDraft = viewModel.loadDraft() ?: VisitDraftPayload()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    activeSheetDraft?.let { draft ->
        BillEntrySheet(
            initialDraft = draft,
            patients = data.patients,
            medicines = data.medicines,
            quickServices = data.quickServices,
            comboKits = data.comboKits,
            isSaving = isSaving,
            onLoadKit = { kit -> viewModel.loadKitItems(kit) },
            onSaveDraft = { updated -> viewModel.saveDraftAsync(updated) },
            onDiscardDraft = { viewModel.clearDraftAsync() },
            onSaveVisit = { payload, shareAfterSave, onError ->
                viewModel.saveVisit(
                    draft = payload,
                    shareAfterSave = shareAfterSave,
                    onSaved = { saved, shouldShare ->
                        activeSheetDraft = null
                        if (shouldShare) {
                            ShareHelper.shareToPatient(context, saved.patientPhone, saved.parchiText)
                        }
                    },
                    onError = onError
                )
            },
            onDismiss = { activeSheetDraft = null }
        )
    }

    if (showSampleConfirm) {
        AMedConfirmDialog(
            title = "Remove Sample Data?",
            message = "Only sample patients and sample visits will be removed. Your medicines and real entries remain safe.",
            confirmLabel = "Remove",
            onConfirm = {
                showSampleConfirm = false
                viewModel.removeSampleData()
            },
            onDismiss = { showSampleConfirm = false }
        )
    }

    pendingKitOverwrite?.let { kit ->
        AMedConfirmDialog(
            title = "Saved Draft Found",
            message = "You have an unsaved draft bill. Resume it or start a new bill with ${kit.name}?",
            confirmLabel = "Replace",
            cancelLabel = "Resume Draft",
            iconRes = R.drawable.ic_lucide_file_pen_line,
            isDestructive = true,
            onConfirm = {
                pendingKitOverwrite = null
                scope.launch {
                    val preload = viewModel.loadKitItems(kit)
                    activeSheetDraft = VisitDraftPayload(
                        complaintNote = kit.name,
                        items = preload.items
                    )
                }
            },
            onDismiss = {
                pendingKitOverwrite = null
                scope.launch {
                    activeSheetDraft = viewModel.loadDraft() ?: VisitDraftPayload()
                }
            }
        )
    }

    selectedVisitForAction?.let { visit ->
        AMedFormDialog(
            title = visit.patientName,
            subtitle = DateFormatters.formatDateTime(visit.visitTimestamp),
            iconRes = R.drawable.ic_lucide_file_pen_line,
            onDismiss = { selectedVisitForAction = null },
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedFlatButton(
                        text = if (isHelperLocked) "PIN (Delete)" else "Delete",
                        iconRes = R.drawable.ic_lucide_trash_2,
                        borderColor = AMedColors.AlertRed.copy(alpha = 0.4f),
                        contentColor = AMedColors.AlertRed,
                        onClick = {
                            if (isHelperLocked) {
                                selectedVisitForAction = null
                                onRequestOwnerUnlock()
                            } else {
                                val id = visit.id
                                selectedVisitForAction = null
                                viewModel.undoVisit(id, reasonNote = "Deleted from Today list")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryFlatButton(
                        text = "Share",
                        iconRes = R.drawable.ic_lucide_share_2,
                        onClick = {
                            val v = visit
                            selectedVisitForAction = null
                            scope.launch {
                                val parchi = viewModel.getParchiText(v)
                                val phone = data.patients.firstOrNull { it.id == v.patientId }?.phone
                                ShareHelper.shareToPatient(context, phone, parchi)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        ) {
            Surface(
                shape = AMedControlShape,
                color = AMedColors.Background,
                border = BorderStroke(1.dp, AMedColors.Border),
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = visit.complaintNote.orEmpty().ifEmpty { "OPD Visit" },
                        style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted)
                    )
                    Text(
                        text = "Bill: ${if (visit.isFree) "Free" else CurrencyFormatter.formatPaise(visit.netAmountPaise)} (${PaymentModes.displayLabel(visit.paymentSummaryMode)})",
                        style = AMedTextStyles.NumericAmount
                    )
                    if (visit.discountPaise > 0L && !visit.isFree) {
                        Text(
                            text = "Discount: ${CurrencyFormatter.formatPaise(visit.discountPaise)}",
                            style = AMedTextStyles.Caption
                        )
                    }
                }
            }
            if (selectedVisitItems.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Items",
                        style = AMedTextStyles.Label.copy(color = AMedColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    )
                    selectedVisitItems.forEach { item ->
                        val dose = item.dosageNote?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        Text(
                            text = "- ${item.itemNameSnapshot} x${item.qtyUnits} ${item.unitLabelSnapshot}$dose",
                            style = AMedTextStyles.Caption.copy(color = AMedColors.TextPrimary)
                        )
                    }
                }
            }
        }
    }

    if (showLicenseDialog) {
        LicenseActivationDialog(
            state = licenseState,
            clinicName = data.clinicProfile.clinicName,
            onActivateKey = onActivateLicenseKey,
            onDismiss = { showLicenseDialog = false }
        )
    }
}

@Composable
private fun VisitRowCard(
    visit: VisitWithPatient,
    onClick: () -> Unit,
    onShareClick: () -> Unit
) {
    val badgeBg: Color
    val badgeFg: Color
    val badgeText: String
    when (visit.paymentSummaryMode) {
        PaymentModes.CASH -> {
            badgeBg = AMedColors.PaidGreenSoft
            badgeFg = AMedColors.PaidGreen
            badgeText = "Cash"
        }
        PaymentModes.UPI -> {
            badgeBg = AMedColors.PrimaryTealSoft
            badgeFg = AMedColors.PrimaryTealDark
            badgeText = "UPI"
        }
        PaymentModes.UDHAAR -> {
            badgeBg = AMedColors.AlertRedSoft
            badgeFg = AMedColors.AlertRed
            badgeText = "Due"
        }
        PaymentModes.MUFT -> {
            badgeBg = AMedColors.Background
            badgeFg = AMedColors.TextMuted
            badgeText = "Free"
        }
        else -> {
            badgeBg = AMedColors.WarningAmberSoft
            badgeFg = AMedColors.WarningAmber
            badgeText = "Split"
        }
    }

    BentoCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = visit.patientName,
                    style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val meta = listOfNotNull(
                    visit.complaintNote?.takeIf { it.isNotBlank() },
                    DateFormatters.formatTime(visit.visitTimestamp)
                ).joinToString(" - ")
                Text(
                    text = meta,
                    style = AMedTextStyles.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                AmountText(
                    text = if (visit.isFree) "Free" else CurrencyFormatter.formatPaise(visit.netAmountPaise),
                    color = if (visit.paymentSummaryMode == PaymentModes.UDHAAR) AMedColors.AlertRed else AMedColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = AMedChipShape,
                    color = badgeBg,
                    border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.25f)),
                    shadowElevation = 0.dp
                ) {
                    Text(
                        text = badgeText,
                        style = AMedTextStyles.Caption.copy(color = badgeFg, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            IconButton(
                onClick = onShareClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_share_2),
                    contentDescription = "Share",
                    tint = AMedColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun HeaderLicenseBadge(
    state: LicenseState,
    onClick: () -> Unit
) {
    val label: String
    val iconRes: Int
    val bg: Color
    val fg: Color
    val border: Color

    when (state) {
        is LicenseState.Licensed -> {
            iconRes = R.drawable.ic_lucide_shield_check
            if (state.showRenewalBanner) {
                val days = state.daysLeft ?: 0
                label = if (days == 0) "Today" else "${days}d left"
                bg = AMedColors.WarningAmberSoft
                fg = AMedColors.WarningAmber
                border = AMedColors.WarningAmber.copy(alpha = 0.35f)
            } else {
                label = if (state.plan == LicensePlan.LIFETIME) "Lifetime" else "Active"
                bg = AMedColors.PaidGreenSoft
                fg = AMedColors.PaidGreen
                border = AMedColors.PaidGreen.copy(alpha = 0.30f)
            }
        }
        is LicenseState.Trial -> {
            iconRes = R.drawable.ic_lucide_key_round
            label = "Trial ${state.daysLeft}d"
            if (state.showWarningBanner) {
                bg = AMedColors.WarningAmberSoft
                fg = AMedColors.WarningAmber
                border = AMedColors.WarningAmber.copy(alpha = 0.35f)
            } else {
                bg = AMedColors.SurfaceCard
                fg = AMedColors.TextMuted
                border = AMedColors.Border
            }
        }
        is LicenseState.ReadOnlyExpired -> {
            iconRes = R.drawable.ic_lucide_key_round
            label = "Expired"
            bg = AMedColors.AlertRedSoft
            fg = AMedColors.AlertRed
            border = AMedColors.AlertRed.copy(alpha = 0.30f)
        }
        is LicenseState.ClockTampered -> {
            iconRes = R.drawable.ic_lucide_calendar
            label = "Fix Date"
            bg = AMedColors.WarningAmberSoft
            fg = AMedColors.WarningAmber
            border = AMedColors.WarningAmber.copy(alpha = 0.35f)
        }
    }

    Surface(
        shape = AMedChipShape,
        color = bg,
        border = BorderStroke(1.dp, border),
        shadowElevation = 0.dp,
        modifier = Modifier
            .clip(AMedChipShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = "License status",
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = AMedTextStyles.Caption.copy(
                    color = fg,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}
