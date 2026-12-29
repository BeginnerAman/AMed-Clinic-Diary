package com.amed.clinic.ui.hisab

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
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

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                when (val res = backupManager.saveSafFolderUri(uri)) {
                    is AppResult.Success -> statusMsg = "External backup folder set ho gaya." to BannerTone.SUCCESS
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
                Text("3-Layer Backup & Restore", style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(AMedSpacing.ScreenHorizontal),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                statusMsg?.let { (msg, tone) ->
                    item(key = "status") { StatusBanner(msg, tone) }
                }

                if (externalOverdue) {
                    item(key = "overdue") {
                        StatusBanner("3 din se external backup nahi hua - abhi backup lein.", BannerTone.WARNING)
                    }
                }

                // Layer 1: Internal rolling 7-day
                item(key = "layer1") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Layer 1 - Auto Internal Backup (7 Din)", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (lastInternalMs > 0L) {
                                "$internalCount rolling backups saved - Last: ${DateFormatters.formatDateTime(lastInternalMs)}"
                            } else {
                                "Automatic daily internal backup active hai."
                            },
                            style = AMedTextStyles.Caption
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedFlatButton(
                            text = "Abhi Internal Backup Lein",
                            iconRes = R.drawable.ic_lucide_hard_drive,
                            enabled = !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    when (val res = backupManager.runInternalBackupIfDue(force = true)) {
                                        is AppResult.Success -> statusMsg = "Internal backup save ho gaya." to BannerTone.SUCCESS
                                        is AppResult.Error -> statusMsg = res.message to BannerTone.ERROR
                                    }
                                    busy = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Layer 2: External SAF folder
                item(key = "layer2") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Layer 2 - External Folder (Uninstall Safe)", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                safUriStr.isNullOrBlank() -> "Koi folder nahi chuna gaya."
                                !hasValidSaf -> "Folder permission hat gayi - dubara chunein."
                                lastExternalMs > 0L -> "Last external backup: ${DateFormatters.formatDateTime(lastExternalMs)}"
                                else -> "Folder ready hai - backup lein."
                            },
                            style = AMedTextStyles.Caption.copy(
                                color = if (!safUriStr.isNullOrBlank() && !hasValidSaf) AMedColors.AlertRed else AMedColors.TextMuted
                            )
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedFlatButton(
                                text = if (hasValidSaf) "Folder Badlein" else "Folder Chunein",
                                iconRes = R.drawable.ic_lucide_download,
                                onClick = { runCatching { folderPicker.launch(null) } },
                                modifier = Modifier.weight(1f)
                            )
                            PrimaryFlatButton(
                                text = "Save Backup",
                                enabled = hasValidSaf && !busy,
                                onClick = {
                                    busy = true
                                    scope.launch {
                                        when (val res = backupManager.writeExternalSafBackup(includePhotos)) {
                                            is AppResult.Success -> statusMsg = "Saved: ${res.data}" to BannerTone.SUCCESS
                                            is AppResult.Error -> statusMsg = res.message to BannerTone.ERROR
                                        }
                                        busy = false
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Layer 3: PIN-Encrypted Export to WhatsApp / Drive
                item(key = "layer3") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Layer 3 - Encrypted Backup Share (.amedbak)", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("WhatsApp ya Google Drive par bhejne ke liye PIN se lock karein.", style = AMedTextStyles.Caption)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (includePhotos) "Mode: Data + Photos" else "Mode: Data Only (Chhota file)",
                                style = AMedTextStyles.Label
                            )
                            Switch(
                                checked = includePhotos,
                                onCheckedChange = { includePhotos = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AMedColors.PrimaryTeal)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        PrimaryFlatButton(
                            text = "Encrypted Export & Share",
                            iconRes = R.drawable.ic_lucide_shield_check,
                            enabled = !busy,
                            onClick = { showExportPinDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Safe Restore
                item(key = "restore") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Safe Restore", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Restore se pehle file check aur record preview dikhega, aur live data ka safety snapshot banega.",
                            style = AMedTextStyles.Caption
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedFlatButton(
                            text = "Backup File Chunein (.amedbak / .zip)",
                            iconRes = R.drawable.ic_lucide_upload,
                            enabled = !busy,
                            borderColor = AMedColors.PrimaryTeal,
                            contentColor = AMedColors.PrimaryTealDark,
                            onClick = { runCatching { restoreFilePicker.launch(arrayOf("*/*")) } },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showExportPinDialog) {
        var pin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showExportPinDialog = false },
            containerColor = AMedColors.SurfaceCard,
            shape = AMedCardShape,
            title = { Text("Backup PIN Set Karein", style = AMedTextStyles.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ye PIN restore karte waqt zaroori hoga - ise yaad rakhein.", style = AMedTextStyles.Caption)
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8); err = null },
                        label = { Text("PIN (4-8 digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = AMedControlShape,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AMedColors.PrimaryTeal, unfocusedBorderColor = AMedColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (err != null) StatusBanner(err.orEmpty(), BannerTone.ERROR)
                }
            },
            dismissButton = { TextButton(onClick = { showExportPinDialog = false }) { Text("Radd Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted)) } },
            confirmButton = {
                TextButton(onClick = {
                    if (pin.length < 4) { err = "Kam se kam 4 digit ka PIN dalein."; return@TextButton }
                    showExportPinDialog = false
                    busy = true
                    scope.launch {
                        when (val res = backupManager.exportEncryptedBackup(pin, includePhotos)) {
                            is AppResult.Success -> {
                                statusMsg = "Encrypted backup ready - share karein." to BannerTone.SUCCESS
                                backupManager.shareExportFile(context, res.data)
                            }
                            is AppResult.Error -> statusMsg = res.message to BannerTone.ERROR
                        }
                        busy = false
                    }
                }) { Text("Export & Share", style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold)) }
            }
        )
    }

    if (showRestorePinDialog) {
        var pin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showRestorePinDialog = false },
            containerColor = AMedColors.SurfaceCard,
            shape = AMedCardShape,
            title = { Text("Backup PIN Dalein", style = AMedTextStyles.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8); err = null },
                        label = { Text("Encrypted Backup PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = AMedControlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (err != null) StatusBanner(err.orEmpty(), BannerTone.ERROR)
                }
            },
            dismissButton = { TextButton(onClick = { showRestorePinDialog = false }) { Text("Radd Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted)) } },
            confirmButton = {
                TextButton(onClick = {
                    val uri = pendingRestoreUri ?: return@TextButton
                    scope.launch {
                        when (val res = backupManager.inspectBackupUri(uri, pin)) {
                            is AppResult.Success -> {
                                showRestorePinDialog = false
                                restorePreview = res.data
                            }
                            is AppResult.Error -> err = res.message
                        }
                    }
                }) { Text("Check Backup", style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold)) }
            }
        )
    }

    restorePreview?.let { preview ->
        val m = preview.manifest
        AlertDialog(
            onDismissRequest = { restorePreview = null },
            containerColor = AMedColors.SurfaceCard,
            shape = AMedCardShape,
            title = { Text("Restore se pehle check karein", style = AMedTextStyles.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Date: ${DateFormatters.formatDateTime(m.createdAtMs)}", style = AMedTextStyles.Body)
                    Text("Patients: ${m.patientsCount}", style = AMedTextStyles.Body)
                    Text("Visits / Bills: ${m.visitsCount}", style = AMedTextStyles.Body)
                    Text("Dawa: ${m.medicinesCount}", style = AMedTextStyles.Body)
                    Text("Photos: ${m.photosCount}", style = AMedTextStyles.Body)
                    Spacer(modifier = Modifier.height(6.dp))
                    StatusBanner("Integrity check OK - current data ka safety snapshot banega.", BannerTone.SUCCESS)
                }
            },
            dismissButton = { TextButton(onClick = { restorePreview = null }) { Text("Radd Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted)) } },
            confirmButton = {
                TextButton(onClick = {
                    val staged = preview.stagedDir
                    restorePreview = null
                    busy = true
                    scope.launch {
                        when (val res = backupManager.applyStagedRestore(staged)) {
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
                }) { Text("Haan, Restore Karein", style = AMedTextStyles.Label.copy(color = AMedColors.AlertRed, fontWeight = FontWeight.SemiBold)) }
            }
        )
    }
}
