package com.amed.clinic.ui.gate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.amed.clinic.R
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.share.ShareHelper
import com.amed.clinic.domain.licensing.KeyVerificationResult
import com.amed.clinic.domain.licensing.LicensePlan
import com.amed.clinic.domain.licensing.LicenseState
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

/**
 * Non-destructive warning screen when device clock jumps backward (e.g. dead battery).
 * Data is never corrupted or deleted; user can fix system date or apply an offline reset code.
 */
@Composable
fun ClockTamperedScreen(
    state: LicenseState.ClockTampered,
    onApplyResetCode: suspend (String) -> Boolean,
    onRecheckClock: suspend () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var resetCode by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AMedColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(AMedSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(AMedCardShape)
                .background(AMedColors.WarningAmberSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_lucide_calendar),
                contentDescription = null,
                tint = AMedColors.WarningAmber,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Phone ki Date Theek Karein",
            style = AMedTextStyles.ScreenTitle,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Phone ki date peeche chali gayi hai - aapka saara clinic data safe hai. Date sahi karke dubara check karein ya offline reset code dalein.",
            style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))
        BentoCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Device ID",
                style = AMedTextStyles.Caption
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = state.deviceId,
                style = AMedTextStyles.HeroKpi.copy(color = AMedColors.PrimaryTealDark)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Last active: ${DateFormatters.formatDateTime(state.lastSeenTimestampMs)}",
                style = AMedTextStyles.Caption
            )
            Text(
                text = "Current clock: ${DateFormatters.formatDateTime(state.currentTimestampMs)}",
                style = AMedTextStyles.Caption
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        PrimaryFlatButton(
            text = "Date Settings Kholein",
            iconRes = R.drawable.ic_lucide_calendar,
            onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_DATE_SETTINGS))
                }.onFailure {
                    Toast.makeText(context, "Phone Settings > Date & Time kholein.", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedFlatButton(
            text = "Maine Date Theek Kar Di",
            iconRes = R.drawable.ic_lucide_refresh_cw,
            onClick = {
                if (busy) return@OutlinedFlatButton
                busy = true
                errorMsg = null
                scope.launch {
                    onRecheckClock()
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(20.dp))
        BentoCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Offline Reset Code (Optional)",
                style = AMedTextStyles.SectionTitle
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = resetCode,
                onValueChange = {
                    resetCode = it.uppercase()
                    errorMsg = null
                },
                placeholder = { Text("RST-XXXX-XXXXXX", style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted)) },
                singleLine = true,
                shape = AMedControlShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AMedColors.PrimaryTeal,
                    unfocusedBorderColor = AMedColors.Border
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (errorMsg != null) {
                Spacer(modifier = Modifier.height(8.dp))
                StatusBanner(message = errorMsg.orEmpty(), tone = BannerTone.ERROR)
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedFlatButton(
                text = "Reset Code Verify Karein",
                iconRes = R.drawable.ic_lucide_key_round,
                enabled = resetCode.isNotBlank() && !busy,
                onClick = {
                    busy = true
                    errorMsg = null
                    scope.launch {
                        val ok = onApplyResetCode(resetCode)
                        busy = false
                        if (!ok) errorMsg = "Reset code galat hai ya is Device ID ke liye nahi hai."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Clean flat dialog for viewing Device ID, requesting WhatsApp activation
 * (developer phone is never displayed visibly), and entering an offline key.
 */
@Composable
fun LicenseActivationDialog(
    state: LicenseState,
    clinicName: String,
    onActivateKey: suspend (String) -> KeyVerificationResult,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keyInput by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackTone by remember { mutableStateOf(BannerTone.ERROR) }
    var busy by remember { mutableStateOf(false) }

    val statusText = when (state) {
        is LicenseState.Trial -> "Trial active - ${state.daysLeft} din baaki"
        is LicenseState.Licensed -> {
            if (state.plan == LicensePlan.LIFETIME) {
                "Lifetime License Active"
            } else {
                "${state.plan.label} Active - ${DateFormatters.formatEpochDay(state.expiryEpochDay)} tak"
            }
        }
        is LicenseState.ReadOnlyExpired -> state.reasonMessage
        is LicenseState.ClockTampered -> "Clock fix required"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AMedColors.SurfaceCard,
        shape = AMedCardShape,
        title = {
            Text(text = "AMed License", style = AMedTextStyles.ScreenTitle)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatusBanner(
                    message = statusText,
                    tone = when (state) {
                        is LicenseState.Licensed -> BannerTone.SUCCESS
                        is LicenseState.Trial -> if (state.showWarningBanner) BannerTone.WARNING else BannerTone.INFO
                        else -> BannerTone.ERROR
                    }
                )

                BentoCard(
                    containerColor = AMedColors.Background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Aapka Device ID", style = AMedTextStyles.Caption)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = state.deviceId,
                                style = AMedTextStyles.SectionTitle.copy(
                                    color = AMedColors.PrimaryTealDark,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedFlatButton(
                            text = "Copy",
                            onClick = { copyToClipboard(context, "AMed Device ID", state.deviceId) }
                        )
                    }
                }

                // Developer phone number is NEVER displayed visibly in the app UI.
                PrimaryFlatButton(
                    text = "WhatsApp par Activate Karein",
                    iconRes = R.drawable.ic_lucide_message_circle,
                    onClick = {
                        ShareHelper.openLicenseActivationWhatsApp(
                            context = context,
                            deviceId = state.deviceId,
                            clinicName = clinicName
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = {
                        keyInput = it.uppercase()
                        feedbackMessage = null
                    },
                    label = { Text("Activation Key Dalein") },
                    placeholder = { Text("1Y-XXXX-XXXXXXXX") },
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AMedColors.PrimaryTeal,
                        unfocusedBorderColor = AMedColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (feedbackMessage != null) {
                    StatusBanner(message = feedbackMessage.orEmpty(), tone = feedbackTone)
                }

                OutlinedFlatButton(
                    text = "Key Activate Karein",
                    iconRes = R.drawable.ic_lucide_key_round,
                    enabled = keyInput.isNotBlank() && !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            when (val res = onActivateKey(keyInput)) {
                                is KeyVerificationResult.Valid -> {
                                    feedbackTone = BannerTone.SUCCESS
                                    feedbackMessage = "AMed activate ho gaya - ${res.plan.label}."
                                    keyInput = ""
                                }
                                is KeyVerificationResult.Invalid -> {
                                    feedbackTone = BannerTone.ERROR
                                    feedbackMessage = res.message
                                }
                            }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Band Karein",
                    style = AMedTextStyles.Label.copy(
                        color = AMedColors.PrimaryTealDark,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Device ID copy ho gaya", Toast.LENGTH_SHORT).show()
    }
}
