package com.amed.clinic.ui.hisab

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.AppContainer
import com.amed.clinic.R
import com.amed.clinic.core.crash.LocalCrashLogger
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.security.PinSecurity
import com.amed.clinic.core.share.ShareHelper
import com.amed.clinic.data.local.db.dao.PeriodTotals
import com.amed.clinic.data.local.prefs.ClinicProfile
import com.amed.clinic.data.local.prefs.FeatureToggles
import com.amed.clinic.data.update.UpdateCheckResult
import com.amed.clinic.domain.licensing.LicensePlan
import com.amed.clinic.domain.licensing.LicenseState
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.ui.aaj.QuickChip
import com.amed.clinic.ui.components.AMedConfirmDialog
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EnterPinDialog
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.SectionHeader
import com.amed.clinic.ui.components.SetOwnerPinDialog
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.gate.LicenseActivationDialog
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedChipShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Full Tab 4: Hisab Period Reports + Clinic Profile + Recycle Bin + Layer 3 Toggles + License.
 * Phase 10 adds Backup & Restore + GitHub In-App Update rows.
 */
@Composable
fun HisabScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var today by remember { mutableLongStateOf(DateFormatters.todayEpochDay()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val current = DateFormatters.todayEpochDay()
        if (today != current) today = current
    }

    val toggles by container.prefs.featureToggles.collectAsStateWithLifecycle(initialValue = FeatureToggles())
    val currentRole by container.sessionRoleManager.currentRole.collectAsStateWithLifecycle()
    val licenseState by container.licenseManager.state.collectAsStateWithLifecycle()
    val clinicProfile by container.prefs.clinicProfile.collectAsStateWithLifecycle(initialValue = ClinicProfile())
    val sampleCount by container.maintenanceRepository.observeSamplePatientCount().collectAsStateWithLifecycle(initialValue = 0)

    val isHelperLocked = toggles.helperModeEnabled && currentRole == ActorRoles.HELPER

    var periodTab by remember { mutableIntStateOf(0) } // 0=Aaj, 1=7 Din, 2=Mahina, 3=Custom
    var customStartDay by remember { mutableLongStateOf(today - 6L) }
    var customEndDay by remember { mutableLongStateOf(today) }

    val startDay = when (periodTab) {
        0 -> today
        1 -> today - 6L
        2 -> today - 29L
        else -> minOf(customStartDay, customEndDay)
    }
    val endDay = when (periodTab) {
        3 -> maxOf(customStartDay, customEndDay)
        else -> today
    }

    val totals by remember(startDay, endDay) {
        container.accountRepository.observePeriodTotals(startDay, endDay)
    }.collectAsStateWithLifecycle(initialValue = PeriodTotals(0L, 0L, 0L, 0L, 0))
    val repayments by remember(startDay, endDay) {
        container.accountRepository.observeRepaymentsForPeriod(startDay, endDay)
    }.collectAsStateWithLifecycle(initialValue = 0L)
    val expenseTotal by remember(startDay, endDay) {
        container.accountRepository.observeExpenseTotalForPeriod(startDay, endDay)
    }.collectAsStateWithLifecycle(initialValue = 0L)

    var showSetPinDialog by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showVerifyPinDialog by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showExpenseSheet by remember { mutableStateOf(false) }
    var showWholesalerSheet by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var showClinicProfileDialog by remember { mutableStateOf(false) }
    var showRecycleBin by remember { mutableStateOf(false) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var showSampleConfirm by remember { mutableStateOf(false) }
    val pendingUpdate by container.githubUpdater.availableUpdate.collectAsStateWithLifecycle()
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateCheckMessage by remember { mutableStateOf<String?>(null) }

    fun requireOwner(action: () -> Unit) {
        if (!isHelperLocked) action() else showVerifyPinDialog = action
    }

    fun pickDate(initialDay: Long, onPicked: (Long) -> Unit) {
        val ld = LocalDate.ofEpochDay(initialDay)
        DatePickerDialog(
            context,
            { _, y, m, d -> onPicked(LocalDate.of(y, m + 1, d).toEpochDay()) },
            ld.year,
            ld.monthValue - 1,
            ld.dayOfMonth
        ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Accounts & Settings", style = AMedTextStyles.ScreenTitle, modifier = Modifier.weight(1f))
            if (toggles.helperModeEnabled) {
                OutlinedFlatButton(
                    text = if (isHelperLocked) "Owner Unlock" else "Staff Lock",
                    iconRes = if (isHelperLocked) R.drawable.ic_lucide_lock else R.drawable.ic_lucide_unlock,
                    borderColor = if (isHelperLocked) AMedColors.WarningAmber else AMedColors.PrimaryTeal,
                    contentColor = if (isHelperLocked) AMedColors.WarningAmber else AMedColors.PrimaryTealDark,
                    onClick = {
                        if (isHelperLocked) {
                            showVerifyPinDialog = { container.sessionRoleManager.unlockAsOwner() }
                        } else {
                            container.sessionRoleManager.lockToHelper()
                        }
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = AMedSpacing.ScreenHorizontal, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isHelperLocked) {
                item(key = "helper_banner") {
                    StatusBanner(
                        message = "Staff Mode active. Earnings, reports, and settings require Owner PIN.",
                        tone = BannerTone.WARNING,
                        actionLabel = "Unlock",
                        onActionClick = { showVerifyPinDialog = { container.sessionRoleManager.unlockAsOwner() } }
                    )
                }
            }

            // Period Switcher + Bento Report
            item(key = "period_tabs") {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickChip("Today", periodTab == 0, { periodTab = 0 })
                    QuickChip("7 Days", periodTab == 1, { periodTab = 1 })
                    QuickChip("30 Days", periodTab == 2, { periodTab = 2 })
                    QuickChip("Custom", periodTab == 3, { periodTab = 3 })
                }
            }

            if (periodTab == 3) {
                item(key = "custom_dates") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedFlatButton(
                            text = "From: ${DateFormatters.formatShortEpochDay(customStartDay)}",
                            iconRes = R.drawable.ic_lucide_calendar,
                            onClick = { pickDate(customStartDay) { customStartDay = it } },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedFlatButton(
                            text = "To: ${DateFormatters.formatShortEpochDay(customEndDay)}",
                            iconRes = R.drawable.ic_lucide_calendar,
                            onClick = { pickDate(customEndDay) { customEndDay = it } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item(key = "report_bento") {
                if (isHelperLocked) {
                    BentoCard(modifier = Modifier.fillMaxWidth(), onClick = { showVerifyPinDialog = { container.sessionRoleManager.unlockAsOwner() } }) {
                        Text("Reports Locked", style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold))
                        Text("Tap to enter Owner PIN.", style = AMedTextStyles.Caption)
                    }
                } else {
                    val netBachat = totals.totalEarningsPaise - expenseTotal
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BentoCard(
                                modifier = Modifier.weight(1f),
                                containerColor = AMedColors.PrimaryTealSoft,
                                borderColor = AMedColors.PrimaryTeal.copy(alpha = 0.25f)
                            ) {
                                Text("Earnings (${totals.visitCount} bills)", style = AMedTextStyles.Caption.copy(color = AMedColors.PrimaryTealDark))
                                Spacer(modifier = Modifier.height(4.dp))
                                AmountText(CurrencyFormatter.formatPaise(totals.totalEarningsPaise), color = AMedColors.PrimaryTealDark, style = AMedTextStyles.HeroKpi)
                            }
                            BentoCard(modifier = Modifier.weight(1f)) {
                                Text("Cash / UPI", style = AMedTextStyles.Caption)
                                Spacer(modifier = Modifier.height(4.dp))
                                AmountText(
                                    "${CurrencyFormatter.formatPaise(totals.cashCollectedPaise)} / ${CurrencyFormatter.formatPaise(totals.upiCollectedPaise)}",
                                    style = AMedTextStyles.NumericAmount
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BentoCard(modifier = Modifier.weight(1f)) {
                                Text("Due Issued", style = AMedTextStyles.Caption)
                                Spacer(modifier = Modifier.height(4.dp))
                                AmountText(CurrencyFormatter.formatPaise(totals.udhaarGivenPaise), color = if (totals.udhaarGivenPaise > 0L) AMedColors.AlertRed else AMedColors.TextPrimary)
                            }
                            BentoCard(modifier = Modifier.weight(1f)) {
                                Text("Due Collected", style = AMedTextStyles.Caption)
                                Spacer(modifier = Modifier.height(4.dp))
                                AmountText(CurrencyFormatter.formatPaise(repayments), color = AMedColors.PaidGreen)
                            }
                        }
                        if (toggles.expenseLogEnabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BentoCard(modifier = Modifier.weight(1f), onClick = { showExpenseSheet = true }) {
                                    Text("Expenses", style = AMedTextStyles.Caption)
                                    AmountText(CurrencyFormatter.formatPaise(expenseTotal), color = AMedColors.WarningAmber)
                                }
                                BentoCard(modifier = Modifier.weight(1f)) {
                                    Text("Net Profit", style = AMedTextStyles.Caption)
                                    AmountText(CurrencyFormatter.formatPaise(netBachat), color = if (netBachat >= 0L) AMedColors.PaidGreen else AMedColors.AlertRed)
                                }
                            }
                        }
                        OutlinedFlatButton(
                            text = "Share Summary Report",
                            iconRes = R.drawable.ic_lucide_share_2,
                            borderColor = AMedColors.PrimaryTeal,
                            contentColor = AMedColors.PrimaryTealDark,
                            onClick = {
                                val summary = buildString {
                                    appendLine("AMed - Clinic Diary")
                                    if (clinicProfile.clinicName.isNotBlank()) appendLine(clinicProfile.clinicName)
                                    if (clinicProfile.doctorName.isNotBlank()) appendLine("Dr. ${clinicProfile.doctorName}")
                                    appendLine("------------------------")
                                    appendLine("Report: ${DateFormatters.formatEpochDay(startDay)} to ${DateFormatters.formatEpochDay(endDay)}")
                                    appendLine("Bills: ${totals.visitCount}")
                                    appendLine("Total Earnings: ${CurrencyFormatter.formatPaise(totals.totalEarningsPaise)}")
                                    appendLine("Cash: ${CurrencyFormatter.formatPaise(totals.cashCollectedPaise)}")
                                    appendLine("UPI: ${CurrencyFormatter.formatPaise(totals.upiCollectedPaise)}")
                                    appendLine("Due Issued: ${CurrencyFormatter.formatPaise(totals.udhaarGivenPaise)}")
                                    appendLine("Due Collected: ${CurrencyFormatter.formatPaise(repayments)}")
                                    if (toggles.expenseLogEnabled) {
                                        appendLine("Expenses: ${CurrencyFormatter.formatPaise(expenseTotal)}")
                                        appendLine("Net Profit: ${CurrencyFormatter.formatPaise(netBachat)}")
                                    }
                                }.trimEnd()
                                ShareHelper.shareToPatient(context, null, summary, "Share Summary")
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Conditional quick shortcuts for active Layer 3 features
            if (toggles.expenseLogEnabled || toggles.wholesalerEnabled) {
                item(key = "shortcuts") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (toggles.expenseLogEnabled) {
                            BentoCard(modifier = Modifier.weight(1f), onClick = { showExpenseSheet = true }) {
                                Icon(painter = painterResource(id = R.drawable.ic_lucide_minus_circle), contentDescription = null, tint = AMedColors.WarningAmber, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Expenses", style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold))
                                Text("Track daily costs", style = AMedTextStyles.Caption)
                            }
                        }
                        if (toggles.wholesalerEnabled) {
                            BentoCard(modifier = Modifier.weight(1f), onClick = { requireOwner { showWholesalerSheet = true } }) {
                                Icon(painter = painterResource(id = R.drawable.ic_lucide_truck), contentDescription = null, tint = AMedColors.PrimaryTealDark, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Suppliers", style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold))
                                Text("Distributor dues", style = AMedTextStyles.Caption)
                            }
                        }
                    }
                }
            }

            // Clinic & Diary
            item(key = "clinic_hdr") { SectionHeader(title = "Clinic") }
            item(key = "clinic_card") {
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    NavRow(
                        iconRes = R.drawable.ic_lucide_file_pen_line,
                        title = "Clinic Profile",
                        subtitle = clinicProfile.clinicName.ifBlank { "Set clinic and doctor name" },
                        onClick = { requireOwner { showClinicProfileDialog = true } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    NavRow(
                        iconRes = R.drawable.ic_lucide_archive_restore,
                        title = "Recycle Bin (30 Days)",
                        subtitle = "Restore recently deleted records",
                        onClick = { requireOwner { showRecycleBin = true } }
                    )
                    if (sampleCount > 0) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                        NavRow(
                            iconRes = R.drawable.ic_lucide_trash_2,
                            title = "Remove Sample Data",
                            subtitle = "Removes $sampleCount sample entries only",
                            tint = AMedColors.AlertRed,
                            onClick = { requireOwner { showSampleConfirm = true } }
                        )
                    }
                }
            }

            // Optional Features
            item(key = "toggles_hdr") { SectionHeader(title = "Optional Features") }
            item(key = "toggles_card") {
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    ToggleRow(
                        iconRes = R.drawable.ic_lucide_lock,
                        title = "Staff / Helper Mode",
                        subtitle = "Lock reports, prices, settings, and deletes with Owner PIN",
                        checked = toggles.helperModeEnabled,
                        onCheckedChange = { wantOn ->
                            if (wantOn) {
                                // Always ask for a fresh PIN when enabling Staff Mode so forgotten old PINs never lock out the owner.
                                showSetPinDialog = {
                                    scope.launch {
                                        container.prefs.setHelperMode(true)
                                        container.sessionRoleManager.lockToHelper()
                                    }
                                }
                            } else {
                                requireOwner {
                                    scope.launch {
                                        container.prefs.clearOwnerPin()
                                        container.prefs.setHelperMode(false)
                                        container.sessionRoleManager.unlockAsOwner()
                                    }
                                }
                            }
                        }
                    )
                    if (toggles.helperModeEnabled) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Change Owner PIN",
                            style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.clickable { requireOwner { showSetPinDialog = {} } }.padding(vertical = 4.dp)
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    ToggleRow(
                        iconRes = R.drawable.ic_lucide_truck,
                        title = "Supplier / Distributor Ledger",
                        subtitle = "Track agency bills and payments",
                        checked = toggles.wholesalerEnabled,
                        onCheckedChange = { wantOn -> requireOwner { scope.launch { container.prefs.setWholesalerEnabled(wantOn) } } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    ToggleRow(
                        iconRes = R.drawable.ic_lucide_minus_circle,
                        title = "Clinic Expense Log",
                        subtitle = "Track daily tea, supplies, rent, and advances",
                        checked = toggles.expenseLogEnabled,
                        onCheckedChange = { wantOn -> requireOwner { scope.launch { container.prefs.setExpenseLogEnabled(wantOn) } } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    ToggleRow(
                        iconRes = R.drawable.ic_lucide_calendar,
                        title = "Show Batch & Expiry Details",
                        subtitle = "Display manual batch rows inside medicine details",
                        checked = toggles.batchExpiryVisible,
                        onCheckedChange = { wantOn -> requireOwner { scope.launch { container.prefs.setBatchExpiryVisible(wantOn) } } }
                    )
                }
            }

            // Data Safety & App License
            item(key = "app_card") {
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    NavRow(
                        iconRes = R.drawable.ic_lucide_shield_check,
                        title = "Backup & Restore",
                        subtitle = "Auto backup, folder backup, encrypted export",
                        onClick = { requireOwner { showBackupSheet = true } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    val hasUpdate = pendingUpdate != null
                    NavRow(
                        iconRes = if (hasUpdate) R.drawable.ic_lucide_download else R.drawable.ic_lucide_refresh_cw,
                        title = "Check for Updates",
                        subtitle = when {
                            isCheckingUpdate -> "Checking for updates..."
                            hasUpdate -> "New version ready - Tap to update"
                            else -> updateCheckMessage ?: "Version ${com.amed.clinic.BuildConfig.VERSION_NAME}"
                        },
                        tint = if (hasUpdate) AMedColors.PrimaryTeal else AMedColors.PrimaryTealDark,
                        badgeText = pendingUpdate?.let { "Update v${it.versionName}" },
                        onClick = {
                            if (hasUpdate) {
                                showUpdateDialog = true
                            } else if (!isCheckingUpdate) {
                                isCheckingUpdate = true
                                updateCheckMessage = null
                                scope.launch {
                                    when (val res = container.githubUpdater.checkForUpdate(forceManual = true)) {
                                        is UpdateCheckResult.Available -> {
                                            showUpdateDialog = true
                                        }
                                        UpdateCheckResult.UpToDate -> {
                                            updateCheckMessage = "You are on the latest version (v${com.amed.clinic.BuildConfig.VERSION_NAME})"
                                        }
                                        UpdateCheckResult.Offline -> {
                                            updateCheckMessage = "No internet connection"
                                        }
                                        is UpdateCheckResult.Error -> {
                                            updateCheckMessage = res.message
                                        }
                                        UpdateCheckResult.SkippedRateLimit -> Unit
                                    }
                                    isCheckingUpdate = false
                                }
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    val licenseIcon = if (licenseState is LicenseState.Licensed) {
                        R.drawable.ic_lucide_shield_check
                    } else {
                        R.drawable.ic_lucide_key_round
                    }
                    val licenseTint = when (val ls = licenseState) {
                        is LicenseState.Licensed -> if (ls.showRenewalBanner) AMedColors.WarningAmber else AMedColors.PaidGreen
                        is LicenseState.Trial -> if (ls.showWarningBanner) AMedColors.WarningAmber else AMedColors.PrimaryTealDark
                        is LicenseState.ReadOnlyExpired -> AMedColors.AlertRed
                        is LicenseState.ClockTampered -> AMedColors.WarningAmber
                    }
                    val licenseSubtitle = when (val ls = licenseState) {
                        is LicenseState.Licensed -> if (ls.plan == LicensePlan.LIFETIME) {
                            "Lifetime Plan - Active forever"
                        } else {
                            "${ls.plan.label} Plan - till ${DateFormatters.formatEpochDay(ls.expiryEpochDay)}"
                        }
                        is LicenseState.Trial -> if (ls.daysLeft == 1) {
                            "Free Trial - 1 day left"
                        } else {
                            "Free Trial - ${ls.daysLeft} days left"
                        }
                        is LicenseState.ReadOnlyExpired -> if (ls.isLicenseExpired) {
                            "License expired - Read-only mode"
                        } else {
                            "Trial expired - Read-only mode"
                        }
                        is LicenseState.ClockTampered -> "Device date check required"
                    }
                    val licenseBadge = when (val ls = licenseState) {
                        is LicenseState.Licensed -> if (ls.showRenewalBanner) "Renew" else "Active"
                        is LicenseState.Trial -> "Trial"
                        is LicenseState.ReadOnlyExpired -> "Expired"
                        is LicenseState.ClockTampered -> "Fix"
                    }
                    val licenseBadgeBg = when (val ls = licenseState) {
                        is LicenseState.Licensed -> if (ls.showRenewalBanner) AMedColors.WarningAmberSoft else AMedColors.PaidGreenSoft
                        is LicenseState.Trial -> if (ls.showWarningBanner) AMedColors.WarningAmberSoft else AMedColors.PrimaryTealSoft
                        is LicenseState.ReadOnlyExpired -> AMedColors.AlertRedSoft
                        is LicenseState.ClockTampered -> AMedColors.WarningAmberSoft
                    }
                    NavRow(
                        iconRes = licenseIcon,
                        title = "License & Plan",
                        subtitle = licenseSubtitle,
                        tint = licenseTint,
                        badgeText = licenseBadge,
                        badgeBgColor = licenseBadgeBg,
                        badgeTextColor = licenseTint,
                        badgeBorderColor = licenseTint.copy(alpha = 0.30f),
                        onClick = { showLicenseDialog = true }
                    )
                    val lastCrash = LocalCrashLogger.readCrashReport(context)
                    if (!lastCrash.isNullOrBlank()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                        NavRow(
                            iconRes = R.drawable.ic_lucide_bug,
                            title = "Share Crash Report",
                            subtitle = "Send diagnostic log on WhatsApp",
                            tint = AMedColors.AlertRed,
                            onClick = { ShareHelper.shareCrashReport(context, lastCrash) }
                        )
                    }
                }
            }

            item(key = "pad") { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    showSetPinDialog?.let { afterSave ->
        SetOwnerPinDialog(
            onSavePin = { pin ->
                val (hash, salt) = PinSecurity.hashPin(pin)
                container.prefs.saveOwnerPinHash(hash, salt)
            },
            onDone = { showSetPinDialog = null; afterSave() },
            onDismiss = { showSetPinDialog = null }
        )
    }

    showVerifyPinDialog?.let { afterUnlock ->
        EnterPinDialog(
            onVerify = { pin ->
                val pair = container.prefs.getOwnerPinHashPair() ?: return@EnterPinDialog false
                PinSecurity.verifyPin(pin, pair.first, pair.second)
            },
            onSuccess = { showVerifyPinDialog = null; afterUnlock() },
            onDismiss = { showVerifyPinDialog = null }
        )
    }

    if (showExpenseSheet) {
        ExpenseSheet(container.accountRepository, licenseState.canWriteData, currentRole) { showExpenseSheet = false }
    }
    if (showWholesalerSheet) {
        WholesalerSheet(container.accountRepository, licenseState.canWriteData) { showWholesalerSheet = false }
    }
    if (showClinicProfileDialog) {
        ClinicProfileDialog(
            current = clinicProfile,
            onSave = { updated ->
                scope.launch { container.prefs.saveClinicProfile(updated) }
                showClinicProfileDialog = false
            },
            onDismiss = { showClinicProfileDialog = false }
        )
    }
    if (showRecycleBin) {
        RecycleBinSheet(container.maintenanceRepository, currentRole) { showRecycleBin = false }
    }
    if (showBackupSheet) {
        BackupSheet(container.backupManager, container.prefs) { showBackupSheet = false }
    }
    if (showUpdateDialog) {
        pendingUpdate?.let { info ->
            UpdateAvailableDialog(info = info, updater = container.githubUpdater) {
                showUpdateDialog = false
            }
        }
    }
    if (showSampleConfirm) {
        AMedConfirmDialog(
            title = "Remove Sample Data?",
            message = "Only sample entries will be removed. Your medicines and real data remain safe.",
            confirmLabel = "Remove",
            onConfirm = {
                showSampleConfirm = false
                scope.launch { container.maintenanceRepository.removeSampleDataOnly(currentRole) }
            },
            onDismiss = { showSampleConfirm = false }
        )
    }
    if (showLicenseDialog) {
        LicenseActivationDialog(
            state = licenseState,
            clinicName = clinicProfile.clinicName,
            onActivateKey = { key -> container.licenseManager.activateKey(key) },
            onDismiss = { showLicenseDialog = false }
        )
    }
}

@Composable
private fun NavRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    tint: Color = AMedColors.PrimaryTealDark,
    badgeText: String? = null,
    badgeBgColor: Color = AMedColors.PrimaryTealSoft,
    badgeTextColor: Color = AMedColors.PrimaryTealDark,
    badgeBorderColor: Color = AMedColors.PrimaryTeal.copy(alpha = 0.35f),
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painter = painterResource(id = iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.Medium))
            Text(
                text = subtitle,
                style = AMedTextStyles.Caption.copy(
                    color = if (badgeText != null) badgeTextColor else AMedColors.TextMuted
                )
            )
        }
        if (badgeText != null) {
            Surface(
                shape = AMedChipShape,
                color = badgeBgColor,
                border = BorderStroke(1.dp, badgeBorderColor),
                shadowElevation = 0.dp
            ) {
                Text(
                    text = badgeText,
                    style = AMedTextStyles.Caption.copy(
                        color = badgeTextColor,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(painter = painterResource(id = R.drawable.ic_lucide_chevron_right), contentDescription = null, tint = AMedColors.TextMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ToggleRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = if (checked) AMedColors.PrimaryTealDark else AMedColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = AMedTextStyles.Caption)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AMedColors.PrimaryTeal)
        )
    }
}
