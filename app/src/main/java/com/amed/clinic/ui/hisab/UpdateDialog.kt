package com.amed.clinic.ui.hisab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amed.clinic.data.update.GitHubUpdater
import com.amed.clinic.data.update.RemoteVersionInfo
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch

@Composable
fun UpdateAvailableDialog(
    info: RemoteVersionInfo,
    updater: GitHubUpdater,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<Pair<String, BannerTone>?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AMedColors.SurfaceCard,
        shape = AMedCardShape,
        title = { Text("Update Available: v${info.versionName}", style = AMedTextStyles.ScreenTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Installs directly over your current app without losing any clinic data.",
                    style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted)
                )
                if (info.changelog.isNotBlank()) {
                    Text(info.changelog, style = AMedTextStyles.Caption)
                }
                statusMsg?.let { (msg, tone) -> StatusBanner(msg, tone) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Later", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    if (!updater.canInstallUnknownApps()) {
                        statusMsg = "Enable 'Install unknown apps' permission first." to BannerTone.WARNING
                        updater.openInstallPermissionSettings(context)
                        return@TextButton
                    }
                    downloading = true
                    statusMsg = "Downloading update..." to BannerTone.INFO
                    scope.launch {
                        when (val res = updater.downloadAndVerifyApk(info)) {
                            is AppResult.Success -> {
                                updater.launchApkInstaller(context, res.data)
                                onDismiss()
                            }
                            is AppResult.Error -> {
                                statusMsg = res.message to BannerTone.ERROR
                            }
                        }
                        downloading = false
                    }
                }
            ) {
                Text(
                    text = if (downloading) "Downloading..." else "Update Now",
                    style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold)
                )
            }
        }
    )
}
