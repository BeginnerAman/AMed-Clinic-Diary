package com.amed.clinic.ui.hisab

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.AppContainer
import com.amed.clinic.R
import com.amed.clinic.core.security.PinSecurity
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EnterPinDialog
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.SectionHeader
import com.amed.clinic.ui.components.SetOwnerPinDialog
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.gate.LicenseActivationDialog
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch

/**
 * Layer 3 Settings Toggles & Tools screen (all toggles default OFF).
 * Phase 9 plugs Period Reports, Clinic Profile editor, Recycle Bin & enhanced sharing into this tab.
 */
@Composable
fun HisabScreen(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val toggles by container.prefs.featureToggles.collectAsStateWithLifecycle(
        initialValue = com.amed.clinic.data.local.prefs.FeatureToggles()
    )
    val currentRole by container.sessionRoleManager.currentRole.collectAsStateWithLifecycle()
    val licenseState by container.licenseManager.state.collectAsStateWithLifecycle()
    val clinicProfile by container.prefs.clinicProfile.collectAsStateWithLifecycle(
        initialValue = com.amed.clinic.data.local.prefs.ClinicProfile()
    )

    val isHelperLocked = toggles.helperModeEnabled && currentRole == ActorRoles.HELPER

    var showSetPinDialog by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showVerifyPinDialog by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showExpenseSheet by remember { mutableStateOf(false) }
    var showWholesalerSheet by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }

    fun requireOwner(action: () -> Unit) {
        if (!isHelperLocked) {
            action()
        } else {
            showVerifyPinDialog = action
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Hisab & Settings", style = AMedTextStyles.ScreenTitle, modifier = Modifier.weight(1f))
            if (toggles.helperModeEnabled) {
                OutlinedFlatButton(
                    text = if (isHelperLocked) "Owner Unlock" else "Helper Lock",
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
                        message = "Helper Mode active hai - kamai, rate edit, settings aur delete Owner PIN se locked hain.",
                        tone = BannerTone.WARNING,
                        actionLabel = "Unlock",
                        onActionClick = {
                            showVerifyPinDialog = { container.sessionRoleManager.unlockAsOwner() }
                        }
                    )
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
                                Text("Daily Kharcha", style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold))
                                Text("- Kharcha Likhein", style = AMedTextStyles.Caption)
                            }
                        }
                        if (toggles.wholesalerEnabled) {
                            BentoCard(modifier = Modifier.weight(1f), onClick = { requireOwner { showWholesalerSheet = true } }) {
                                Icon(painter = painterResource(id = R.drawable.ic_lucide_truck), contentDescription = null, tint = AMedColors.PrimaryTealDark, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Wholesaler", style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold))
                                Text("Agency Udhaar", style = AMedTextStyles.Caption)
                            }
                        }
                    }
                }
            }

            // Layer 3 On/Off Toggles (Default OFF)
            item(key = "toggles_hdr") {
                SectionHeader(title = "Extra Features (Default OFF)")
            }

            item(key = "toggles_card") {
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    ToggleRow(
                        iconRes = R.drawable.ic_lucide_lock,
                        title = "Compounder / Helper Mode",
                        subtitle = "Totals, rate edit aur delete par Owner PIN lagayein",
                        checked = toggles.helperModeEnabled,
                        onCheckedChange = { wantOn ->
                            if (wantOn) {
                                scope.launch {
                                    val pinPair = container.prefs.getOwnerPinHashPair()
                                    if (pinPair == null) {
                                        showSetPinDialog = {
                                            scope.launch {
                                                container.prefs.setHelperMode(true)
                                                container.sessionRoleManager.lockToHelper()
                                            }
                                        }
                                    } else {
                                        container.prefs.setHelperMode(true)
                                        container.sessionRoleManager.lockToHelper()
                                    }
                                }
                            } else {
                                requireOwner {
                                    scope.launch {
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
                            text = "Owner PIN Badlein",
                            style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier
                                .clickable {
                                    requireOwner {
                                        showSetPinDialog = {}
                                    }
                                }
                                .padding(vertical = 4.dp)
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    ToggleRow(
                        iconRes = R.drawable.ic_lucide_truck,
                        title = "Wholesaler / Agency Udhaar",
                        subtitle = "Medical agency bills aur payment passbook",
                        checked = toggles.wholesalerEnabled,
                        onCheckedChange = { wantOn ->
                            requireOwner { scope.launch { container.prefs.setWholesalerEnabled(wantOn) } }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    ToggleRow(
                        iconRes = R.drawable.ic_lucide_minus_circle,
                        title = "Daily Kharcha Log",
                        subtitle = "Chai, spirit, bijli aur staff advance ka hisab",
                        checked = toggles.expenseLogEnabled,
                        onCheckedChange = { wantOn ->
                            requireOwner { scope.launch { container.prefs.setExpenseLogEnabled(wantOn) } }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = AMedColors.Border)
                    ToggleRow(
                        iconRes = R.drawable.ic_lucide_calendar,
                        title = "Batch / Expiry Dikhaayein",
                        subtitle = "Dawa detail me manually batch aur expiry rows dikhayein",
                        checked = toggles.batchExpiryVisible,
                        onCheckedChange = { wantOn ->
                            requireOwner { scope.launch { container.prefs.setBatchExpiryVisible(wantOn) } }
                        }
                    )
                }
            }

            // License shortcut
            item(key = "license_row") {
                BentoCard(modifier = Modifier.fillMaxWidth(), onClick = { showLicenseDialog = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painter = painterResource(id = R.drawable.ic_lucide_key_round), contentDescription = null, tint = AMedColors.PrimaryTealDark, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("License & Plan", style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold))
                            Text("Device ID: ${licenseState.deviceId}", style = AMedTextStyles.Caption)
                        }
                        Icon(painter = painterResource(id = R.drawable.ic_lucide_chevron_right), contentDescription = null, tint = AMedColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    showSetPinDialog?.let { afterSave ->
        SetOwnerPinDialog(
            onSavePin = { pin ->
                val (hash, salt) = PinSecurity.hashPin(pin)
                container.prefs.saveOwnerPinHash(hash, salt)
            },
            onDone = {
                showSetPinDialog = null
                afterSave()
            },
            onDismiss = { showSetPinDialog = null }
        )
    }

    showVerifyPinDialog?.let { afterUnlock ->
        EnterPinDialog(
            onVerify = { pin ->
                val pair = container.prefs.getOwnerPinHashPair() ?: return@EnterPinDialog false
                PinSecurity.verifyPin(pin, pair.first, pair.second)
            },
            onSuccess = {
                showVerifyPinDialog = null
                afterUnlock()
            },
            onDismiss = { showVerifyPinDialog = null }
        )
    }

    if (showExpenseSheet) {
        ExpenseSheet(
            accountRepo = container.accountRepository,
            canWrite = licenseState.canWriteData,
            actorRole = currentRole,
            onDismiss = { showExpenseSheet = false }
        )
    }

    if (showWholesalerSheet) {
        WholesalerSheet(
            accountRepo = container.accountRepository,
            canWrite = licenseState.canWriteData,
            onDismiss = { showWholesalerSheet = false }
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
private fun ToggleRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AMedColors.PrimaryTeal
            )
        )
    }
}
