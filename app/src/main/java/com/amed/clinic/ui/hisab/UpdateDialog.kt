package com.amed.clinic.ui.hisab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.amed.clinic.BuildConfig
import com.amed.clinic.R
import com.amed.clinic.data.update.GitHubUpdater
import com.amed.clinic.data.update.RemoteVersionInfo
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedChipShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun UpdateAvailableDialog(
    info: RemoteVersionInfo,
    updater: GitHubUpdater,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var waitingForPermission by remember { mutableStateOf(false) }
    var cachedApk by remember { mutableStateOf<File?>(null) }
    var statusMsg by remember { mutableStateOf<Pair<String, BannerTone>?>(null) }

    LaunchedEffect(info.versionName, info.sha256) {
        cachedApk = updater.getCachedApkIfValid(info)
    }

    // Smoothly notify when user returns from "Install unknown apps" Settings screen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (waitingForPermission && updater.canInstallUnknownApps()) {
            waitingForPermission = false
            val btn = if (cachedApk != null) "Install Now" else "Update Now"
            statusMsg = "Permission enabled. Tap $btn to continue." to BannerTone.SUCCESS
        }
    }

    val changelogLines = remember(info.changelog) {
        info.changelog
            .split('\n')
            .map { it.trim().removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotEmpty() }
    }

    Dialog(onDismissRequest = { if (!downloading) onDismiss() }) {
        Surface(
            shape = AMedCardShape,
            color = AMedColors.SurfaceCard,
            border = BorderStroke(1.dp, AMedColors.Border),
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header with icon badge & version transition pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(AMedColors.PrimaryTealSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_download),
                            contentDescription = null,
                            tint = AMedColors.PrimaryTealDark,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Ready",
                            style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = AMedChipShape,
                            color = AMedColors.PrimaryTealSoft,
                            border = BorderStroke(1.dp, AMedColors.PrimaryTeal.copy(alpha = 0.25f)),
                            shadowElevation = 0.dp
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} -> v${info.versionName}",
                                style = AMedTextStyles.Caption.copy(
                                    color = AMedColors.PrimaryTealDark,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Formatted changelog card
                if (changelogLines.isNotEmpty()) {
                    Surface(
                        shape = AMedControlShape,
                        color = AMedColors.Background,
                        border = BorderStroke(1.dp, AMedColors.Border),
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "What's New",
                                style = AMedTextStyles.Label.copy(
                                    color = AMedColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            changelogLines.forEach { line ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "-",
                                        style = AMedTextStyles.Caption.copy(
                                            color = AMedColors.PrimaryTealDark,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Text(
                                        text = line,
                                        style = AMedTextStyles.Caption.copy(color = AMedColors.TextPrimary),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Data safety assurance line
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AMedControlShape)
                        .background(AMedColors.PaidGreenSoft)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_shield_check),
                        contentDescription = null,
                        tint = AMedColors.PaidGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Installs over your app. All clinic data stays safe.",
                        style = AMedTextStyles.Caption.copy(
                            color = AMedColors.PaidGreen,
                            fontWeight = FontWeight.Medium
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Real download progress bar
                if (downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val hasTotal = totalBytes > 0L
                        if (hasTotal) {
                            val fraction = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            val pct = (fraction * 100f).toInt()
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = AMedColors.PrimaryTeal,
                                trackColor = AMedColors.PrimaryTealSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(AMedChipShape)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Downloading... $pct%",
                                    style = AMedTextStyles.Caption.copy(
                                        color = AMedColors.PrimaryTealDark,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                Text(
                                    text = "${formatMb(downloadedBytes)} / ${formatMb(totalBytes)} MB",
                                    style = AMedTextStyles.Caption.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                color = AMedColors.PrimaryTeal,
                                trackColor = AMedColors.PrimaryTealSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(AMedChipShape)
                            )
                            Text(
                                text = "Downloading update...",
                                style = AMedTextStyles.Caption.copy(color = AMedColors.PrimaryTealDark)
                            )
                        }
                    }
                }

                statusMsg?.let { (msg, tone) -> StatusBanner(msg, tone) }

                if (cachedApk != null && !downloading && statusMsg == null) {
                    StatusBanner(
                        message = "Ready to install. Tap below to update.",
                        tone = BannerTone.INFO
                    )
                }

                // Actions
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PrimaryFlatButton(
                        text = when {
                            downloading -> "Downloading..."
                            cachedApk != null -> "Install Now"
                            else -> "Update Now"
                        },
                        iconRes = if (cachedApk != null) R.drawable.ic_lucide_check_circle_2 else R.drawable.ic_lucide_download,
                        enabled = !downloading,
                        onClick = {
                            if (!updater.canInstallUnknownApps()) {
                                waitingForPermission = true
                                statusMsg = "Enable 'Install unknown apps' for AMed, then return here." to BannerTone.WARNING
                                updater.openInstallPermissionSettings(context)
                                return@PrimaryFlatButton
                            }
                            val readyFile = cachedApk
                            if (readyFile != null && readyFile.exists()) {
                                updater.launchApkInstaller(context, readyFile)
                                onDismiss()
                                return@PrimaryFlatButton
                            }
                            downloading = true
                            downloadedBytes = 0L
                            totalBytes = 0L
                            statusMsg = null
                            scope.launch {
                                val res = updater.downloadAndVerifyApk(info) { read, total ->
                                    downloadedBytes = read
                                    totalBytes = total
                                }
                                when (res) {
                                    is AppResult.Success -> {
                                        cachedApk = res.data
                                        updater.launchApkInstaller(context, res.data)
                                        onDismiss()
                                    }
                                    is AppResult.Error -> {
                                        statusMsg = res.message to BannerTone.ERROR
                                    }
                                }
                                downloading = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!downloading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AMedControlShape)
                                .clickable(onClick = onDismiss)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Later",
                                style = AMedTextStyles.Label.copy(
                                    color = AMedColors.TextMuted,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.ENGLISH, "%.1f", mb)
}
