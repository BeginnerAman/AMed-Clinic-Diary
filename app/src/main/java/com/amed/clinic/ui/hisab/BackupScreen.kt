package com.amed.clinic.ui.hisab

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.R
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.data.backup.BackupManager
import com.amed.clinic.data.backup.BackupPreview
import com.amed.clinic.data.local.prefs.AppPrefs
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.ui.components.AMedFormDialog
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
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
fun BackupSheet(
    backupManager: BackupManager,
    prefs: AppPrefs,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val safUriStr by prefs.safBackupTreeUri.collectAsStateWithLifecycle(initialValue = null)
    val lastInternalMs by prefs.lastInternalBackupMs.collectAsStateWithLifecycle(initialValue = 0L)
    val lastExternalMs by prefs.lastExternalBackupMs.collectAsStateWithLifecycle(initialValue = 0L)

    var includePhotos by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<Pair<String, BannerTone>?>(null) }

    var showExportPinDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showRestorePinDialog by remember { mutableStateOf(false) }
    var restorePreview by remember { mutableStateOf<BackupPreview?>(null) }

    val internalCount = remember(lastInternalMs) { backupManager.listInternalBackups().size }
    val hasValidSaf = remember(safUriStr) { backupManager.hasValidSafPermission(safUriStr) }
    val externalOverdue = backupManager.isExternalBackupOverdue(lastExternalMs)
    val isProtected = !externalOverdue && lastExternalMs > 0L

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                when (val res = backupManager.saveSafFolderUri(uri)) {
                    is AppResult.Success -> statusMsg = "Backup folder selected." to BannerTone.SUCCESS
                    is AppResult.Error -> statusMsg = res.message to BannerTone.ERROR
                }
            }
        }
    }

    val restoreFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            busy = true
            scope.launch {
                when (val res = backupManager.inspectBackupUri(uri, pin = null)) {
                    is AppResult.Success -> restorePreview = res.data
                    is AppResult.Error -> {
                        if (res.message == "NEED_PIN") {
                            showRestorePinDialog = true
                        } else {
                            statusMsg = res.message to BannerTone.ERROR
                        }
                    }
                }
                busy = false
            }
        }
    }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AMedColors.SurfaceCard)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(painter = painterResource(id = R.drawable.ic_lucide_x), contentDescription = "Close")
                }
                Text("Backup & Restore", style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(AMedSpacing.ScreenHorizontal),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                statusMsg?.let { (msg, tone) ->
                    item(key = "status") {
                        StatusBanner(
                            message = msg,
                            tone = tone,
                            onDismissClick = { statusMsg = null }
                        )
                    }
                }

                // 1. Single Clean Backup Status Hero Card
                item(key = "hero") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (isProtected) AMedColors.PaidGreenSoft else AMedColors.PrimaryTealSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        id = if (isProtected) R.drawable.ic_lucide_shield_check else R.drawable.ic_lucide_hard_drive
                                    ),
                                    contentDescription = null,
                                    tint = if (isProtected) AMedColors.PaidGreen else AMedColors.PrimaryTealDark,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isProtected) "Data Protected" else "Backup Recommended",
                                    style = AMedTextStyles.SectionTitle.copy(
                                        color = if (isProtected) AMedColors.PaidGreen else AMedColors.TextPrimary
                                    )
                                )
                                Text(
                                    text = when {
                                        lastExternalMs > 0L -> "Last external: ${DateFormatters.formatDateTime(lastExternalMs)}"
                                        lastInternalMs > 0L -> "Auto backup active ($internalCount saved)"
                                        else -> "Save a copy outside the app for safety"
                                    },
                                    style = AMedTextStyles.Caption
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "7-day auto backup: On",
                                style = AMedTextStyles.Caption.copy(color = AMedColors.TextMuted)
                            )
                            if (lastInternalMs > 0L) {
                                Text(
                                    text = "Last: ${DateFormatters.formatDateTime(lastInternalMs)}",
                                    style = AMedTextStyles.Caption.copy(color = AMedColors.TextMuted)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        PrimaryFlatButton(
                            text = if (busy) "Backing up..." else "Back Up Now",
                            iconRes = R.drawable.ic_lucide_shield_check,
                            enabled = !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    val internalRes = backupManager.runInternalBackupIfDue(force = true)
                                    if (hasValidSaf) {
                                        when (val extRes = backupManager.writeExternalSafBackup(includePhotos)) {
                                            is AppResult.Success -> statusMsg = "Backup saved: ${extRes.data}" to BannerTone.SUCCESS
                                            is AppResult.Error -> statusMsg = extRes.message to BannerTone.ERROR
                                        }
                                    } else {
                                        when (internalRes) {
                                            is AppResult.Success -> statusMsg = "Internal backup saved. Choose a folder or share for extra safety." to BannerTone.SUCCESS
                                            is AppResult.Error -> statusMsg = internalRes.message to BannerTone.ERROR
                                        }
                                    }
                                    busy = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 2. Single Compact Grouped Actions Card
                item(key = "actions") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        BackupActionRow(
                            iconRes = R.drawable.ic_lucide_hard_drive,
                            title = "Phone Folder Backup",
                            subtitle = when {
                                safUriStr.isNullOrBlank() -> "Save backups to a folder on this phone"
                                !hasValidSaf -> "Folder permission expired - select again"
                                else -> "Tap to change folder"
                            },
                            subtitleColor = if (!safUriStr.isNullOrBlank() && !hasValidSaf) AMedColors.AlertRed else AMedColors.TextMuted,
                            badgeText = if (hasValidSaf) "Ready" else "Not set",
                            badgeIsPositive = hasValidSaf,
                            onClick = { runCatching { folderPicker.launch(null) } }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), thickness = 1.dp, color = AMedColors.Border)

                        BackupActionRow(
                            iconRes = R.drawable.ic_lucide_share_2,
                            title = "Encrypted Backup (Share)",
                            subtitle = "PIN-protected file for WhatsApp or Drive",
                            onClick = { if (!busy) showExportPinDialog = true }
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AMedControlShape)
                                .background(AMedColors.Background)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Include bill photos",
                                style = AMedTextStyles.Caption.copy(color = AMedColors.TextPrimary, fontWeight = FontWeight.Medium)
                            )
                            Switch(
                                checked = includePhotos,
                                onCheckedChange = { includePhotos = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AMedColors.PrimaryTeal)
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), thickness = 1.dp, color = AMedColors.Border)

                        BackupActionRow(
                            iconRes = R.drawable.ic_lucide_upload,
                            title = "Restore from Backup",
                            subtitle = "Preview before restoring (.amedbak / .zip)",
                            onClick = { if (!busy) runCatching { restoreFilePicker.launch(arrayOf("*/*")) } }
                        )
                    }
                }

                item(key = "note") {
                    Text(
                        text = "Tip: Share an encrypted backup to your own WhatsApp or Google Drive once a week so data survives phone loss or app uninstall.",
                        style = AMedTextStyles.Caption,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }

    if (showExportPinDialog) {
        var pin by remember { mutableStateOf("") }
        var showPin by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }
        AMedFormDialog(
            title = "Set Backup PIN",
            subtitle = "Required to restore this encrypted file",
            iconRes = R.drawable.ic_lucide_shield_check,
            onDismiss = { showExportPinDialog = false },
            footer = {
                PrimaryFlatButton(
                    text = "Export & Share",
                    iconRes = R.drawable.ic_lucide_share_2,
                    onClick = {
                        if (pin.length < 4) { err = "Enter at least 4 digits."; return@PrimaryFlatButton }
                        showExportPinDialog = false
                        busy = true
                        scope.launch {
                            when (val res = backupManager.exportEncryptedBackup(pin, includePhotos)) {
                                is AppResult.Success -> {
                                    statusMsg = "Encrypted backup ready to share." to BannerTone.SUCCESS
                                    backupManager.shareExportFile(context, res.data)
                                }
                                is AppResult.Error -> statusMsg = res.message to BannerTone.ERROR
                            }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        ) {
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8); err = null },
                label = { Text("PIN (4-8 digits)") },
                visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPin = !showPin }) {
                        Icon(
                            painter = painterResource(id = if (showPin) R.drawable.ic_lucide_eye_off else R.drawable.ic_lucide_eye),
                            contentDescription = if (showPin) "Hide PIN" else "Show PIN",
                            tint = AMedColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                shape = AMedControlShape,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AMedColors.PrimaryTeal, unfocusedBorderColor = AMedColors.Border),
                modifier = Modifier.fillMaxWidth()
            )
            if (err != null) StatusBanner(err.orEmpty(), BannerTone.ERROR)
        }
    }

    if (showRestorePinDialog) {
        var pin by remember { mutableStateOf("") }
        var showPin by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }
        AMedFormDialog(
            title = "Enter Backup PIN",
            subtitle = "Unlock encrypted backup file",
            iconRes = R.drawable.ic_lucide_lock,
            onDismiss = { showRestorePinDialog = false },
            footer = {
                PrimaryFlatButton(
                    text = "Verify Backup",
                    iconRes = R.drawable.ic_lucide_check_circle_2,
                    onClick = {
                        val uri = pendingRestoreUri ?: return@PrimaryFlatButton
                        scope.launch {
                            when (val res = backupManager.inspectBackupUri(uri, pin)) {
                                is AppResult.Success -> {
                                    showRestorePinDialog = false
                                    restorePreview = res.data
                                }
                                is AppResult.Error -> err = res.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        ) {
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8); err = null },
                label = { Text("Encrypted Backup PIN") },
                visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPin = !showPin }) {
                        Icon(
                            painter = painterResource(id = if (showPin) R.drawable.ic_lucide_eye_off else R.drawable.ic_lucide_eye),
                            contentDescription = if (showPin) "Hide PIN" else "Show PIN",
                            tint = AMedColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                shape = AMedControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            if (err != null) StatusBanner(err.orEmpty(), BannerTone.ERROR)
        }
    }

    restorePreview?.let { preview ->
        val m = preview.manifest
        AMedFormDialog(
            title = "Confirm Restore",
            subtitle = DateFormatters.formatDateTime(m.createdAtMs),
            iconRes = R.drawable.ic_lucide_upload,
            iconBgColor = AMedColors.AlertRedSoft,
            iconTint = AMedColors.AlertRed,
            onDismiss = { restorePreview = null },
            footer = {
                PrimaryFlatButton(
                    text = "Restore Now",
                    iconRes = R.drawable.ic_lucide_check_circle_2,
                    onClick = {
                        val staged = preview.stagedDir
                        val manifestTrialStart = preview.manifest.trialStartEpochDay
                        restorePreview = null
                        busy = true
                        scope.launch {
                            when (val res = backupManager.applyStagedRestore(staged, manifestTrialStart)) {
                                is AppResult.Success -> {
                                    // Restart app cleanly to reopen fresh restored Room database.
                                    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                                    if (launch != null) {
                                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                        context.startActivity(launch)
                                    }
                                    kotlin.system.exitProcess(0)
                                }
                                is AppResult.Error -> statusMsg = res.message to BannerTone.ERROR
                            }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        ) {
            Surface(
                shape = AMedControlShape,
                color = AMedColors.Background,
                border = BorderStroke(1.dp, AMedColors.Border),
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Patients: ${m.patientsCount}", style = AMedTextStyles.Body)
                    Text("Visits / Bills: ${m.visitsCount}", style = AMedTextStyles.Body)
                    Text("Medicines: ${m.medicinesCount}", style = AMedTextStyles.Body)
                    Text("Photos: ${m.photosCount}", style = AMedTextStyles.Body)
                }
            }
            StatusBanner("Integrity check passed. Current data will be snapshotted first.", BannerTone.SUCCESS)
        }
    }
}

@Composable
private fun BackupActionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    subtitleColor: Color = AMedColors.TextMuted,
    badgeText: String? = null,
    badgeIsPositive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AMedControlShape)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = AMedColors.PrimaryTealDark,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = AMedTextStyles.Caption.copy(color = subtitleColor))
        }
        if (badgeText != null) {
            Surface(
                shape = AMedChipShape,
                color = if (badgeIsPositive) AMedColors.PaidGreenSoft else AMedColors.Background,
                border = BorderStroke(1.dp, if (badgeIsPositive) AMedColors.PaidGreen.copy(alpha = 0.25f) else AMedColors.Border),
                shadowElevation = 0.dp
            ) {
                Text(
                    text = badgeText,
                    style = AMedTextStyles.Caption.copy(
                        color = if (badgeIsPositive) AMedColors.PaidGreen else AMedColors.TextMuted,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            painter = painterResource(id = R.drawable.ic_lucide_chevron_right),
            contentDescription = null,
            tint = AMedColors.TextMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}
