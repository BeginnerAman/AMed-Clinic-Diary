package com.amed.clinic.ui.gate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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
import com.amed.clinic.ui.theme.AMedChipShape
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
            text = "Correct Device Date",
            style = AMedTextStyles.ScreenTitle,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Your device date appears to be set in the past. Your clinic data is safe. Fix the date or enter an offline reset code.",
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
            text = "Open Date Settings",
            iconRes = R.drawable.ic_lucide_calendar,
            onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_DATE_SETTINGS))
                }.onFailure {
                    Toast.makeText(context, "Open Settings > Date & Time.", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedFlatButton(
            text = "I Have Fixed the Date",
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
                text = "Verify Reset Code",
                iconRes = R.drawable.ic_lucide_key_round,
                enabled = resetCode.isNotBlank() && !busy,
                onClick = {
                    busy = true
                    errorMsg = null
                    scope.launch {
                        val ok = onApplyResetCode(resetCode)
                        busy = false
                        if (!ok) errorMsg = "Invalid reset code for this Device ID."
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
    var justActivated by remember { mutableStateOf<KeyVerificationResult.Valid?>(null) }
    var busy by remember { mutableStateOf(false) }

    val isLicensedActive = state is LicenseState.Licensed
    val isRenewalDue = state is LicenseState.Licensed && state.showRenewalBanner
    var showKeyForm by remember(isLicensedActive, isRenewalDue) {
        mutableStateOf(!isLicensedActive || isRenewalDue)
    }

    val statusText = when (state) {
        is LicenseState.Trial -> if (state.daysLeft == 1) "Trial - 1 day left" else "Trial - ${state.daysLeft} days left"
        is LicenseState.Licensed -> {
            if (state.plan == LicensePlan.LIFETIME) {
                "Lifetime Active"
            } else if (state.showRenewalBanner) {
                when (val days = state.daysLeft ?: 0) {
                    0 -> "${state.plan.label} - expires today"
                    1 -> "${state.plan.label} - 1 day left"
                    else -> "${state.plan.label} - $days days left"
                }
            } else {
                "${state.plan.label} - till ${DateFormatters.formatEpochDay(state.expiryEpochDay)}"
            }
        }
        is LicenseState.ReadOnlyExpired -> if (state.isLicenseExpired) "License Expired" else "Trial Expired"
        is LicenseState.ClockTampered -> "Clock fix required"
    }

    val pillBg = when (state) {
        is LicenseState.Licensed -> if (state.showRenewalBanner) AMedColors.WarningAmberSoft else AMedColors.PaidGreenSoft
        is LicenseState.Trial -> if (state.showWarningBanner) AMedColors.WarningAmberSoft else AMedColors.PrimaryTealSoft
        else -> AMedColors.AlertRedSoft
    }
    val pillFg = when (state) {
        is LicenseState.Licensed -> if (state.showRenewalBanner) AMedColors.WarningAmber else AMedColors.PaidGreen
        is LicenseState.Trial -> if (state.showWarningBanner) AMedColors.WarningAmber else AMedColors.PrimaryTealDark
        else -> AMedColors.AlertRed
    }

    Dialog(onDismissRequest = onDismiss) {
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
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val activated = justActivated
                if (activated != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(AMedColors.PaidGreenSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_shield_check),
                                contentDescription = null,
                                tint = AMedColors.PaidGreen,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = "License Activated",
                            style = AMedTextStyles.ScreenTitle.copy(fontSize = 20.sp),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (activated.plan == LicensePlan.LIFETIME) {
                                "Your clinic is now activated on the Lifetime plan."
                            } else {
                                "Your clinic is now activated on the ${activated.plan.label} plan."
                            },
                            style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted),
                            textAlign = TextAlign.Center
                        )
                        Surface(
                            shape = AMedControlShape,
                            color = AMedColors.PaidGreenSoft,
                            border = BorderStroke(1.dp, AMedColors.PaidGreen.copy(alpha = 0.25f)),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MembershipMetaRow("Plan", activated.plan.label)
                                MembershipMetaRow(
                                    "Validity",
                                    if (activated.plan == LicensePlan.LIFETIME) {
                                        "Active forever"
                                    } else {
                                        "Till ${DateFormatters.formatEpochDay(activated.expiryEpochDay)}"
                                    }
                                )
                                MembershipMetaRow("Device ID", state.deviceId)
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        PrimaryFlatButton(
                            text = "Done",
                            iconRes = R.drawable.ic_lucide_check_circle_2,
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    return@Column
                }

                // Header: icon circle + title + status pill + top-right X
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(pillBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(
                                id = if (isLicensedActive) R.drawable.ic_lucide_shield_check else R.drawable.ic_lucide_key_round
                            ),
                            contentDescription = null,
                            tint = pillFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AMed License",
                            style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Surface(
                            shape = AMedChipShape,
                            color = pillBg,
                            border = BorderStroke(1.dp, pillFg.copy(alpha = 0.25f)),
                            shadowElevation = 0.dp
                        ) {
                            Text(
                                text = statusText,
                                style = AMedTextStyles.Caption.copy(
                                    color = pillFg,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_x),
                            contentDescription = "Close",
                            tint = AMedColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (state is LicenseState.ReadOnlyExpired) {
                    StatusBanner(
                        message = state.reasonMessage,
                        tone = BannerTone.ERROR
                    )
                } else if (state is LicenseState.Licensed && state.showRenewalBanner) {
                    val days = state.daysLeft ?: 0
                    val msg = when (days) {
                        0 -> "Your ${state.plan.label} plan expires today. Renew now to avoid interruption."
                        1 -> "Your ${state.plan.label} plan expires tomorrow. Renew now to avoid interruption."
                        else -> "Your ${state.plan.label} plan expires in $days days (${DateFormatters.formatEpochDay(state.expiryEpochDay)})."
                    }
                    StatusBanner(
                        message = msg,
                        tone = BannerTone.WARNING
                    )
                }

                // Compact Device ID strip
                Surface(
                    shape = AMedControlShape,
                    color = AMedColors.Background,
                    border = BorderStroke(1.dp, AMedColors.Border),
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Device ID", style = AMedTextStyles.Caption)
                            Text(
                                text = state.deviceId,
                                style = AMedTextStyles.CardTitle.copy(
                                    color = AMedColors.PrimaryTealDark,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(AMedControlShape)
                                .clickable { copyToClipboard(context, "AMed Device ID", state.deviceId) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Copy",
                                style = AMedTextStyles.Label.copy(
                                    color = AMedColors.PrimaryTealDark,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }

                if (state is LicenseState.Licensed && !showKeyForm) {
                    Surface(
                        shape = AMedControlShape,
                        color = AMedColors.PaidGreenSoft,
                        border = BorderStroke(1.dp, AMedColors.PaidGreen.copy(alpha = 0.25f)),
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MembershipMetaRow("Plan", state.plan.label)
                            MembershipMetaRow("Status", "Active")
                            MembershipMetaRow(
                                "Valid Till",
                                if (state.plan == LicensePlan.LIFETIME) {
                                    "Lifetime"
                                } else {
                                    DateFormatters.formatEpochDay(state.expiryEpochDay)
                                }
                            )
                            if (state.daysLeft != null) {
                                MembershipMetaRow("Remaining", "${state.daysLeft} days")
                            }
                        }
                    }
                }

                if (isLicensedActive && !showKeyForm) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Renew or enter another key",
                            style = AMedTextStyles.Label.copy(
                                color = AMedColors.PrimaryTealDark,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = Modifier
                                .clip(AMedControlShape)
                                .clickable { showKeyForm = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                if (showKeyForm) {
                    // Step 1: Request key via WhatsApp (developer phone is never shown visibly)
                    Text(
                        text = "1. Get your activation key",
                        style = AMedTextStyles.Label.copy(
                            color = AMedColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    PrimaryFlatButton(
                        text = "Activate via WhatsApp",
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

                    Spacer(modifier = Modifier.height(2.dp))

                    // Step 2: Enter & verify offline key
                    Text(
                        text = "2. Enter your key",
                        style = AMedTextStyles.Label.copy(
                            color = AMedColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = {
                            keyInput = it.uppercase()
                            feedbackMessage = null
                        },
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
                        text = if (busy) "Verifying..." else "Verify & Activate",
                        iconRes = R.drawable.ic_lucide_key_round,
                        enabled = keyInput.isNotBlank() && !busy,
                        borderColor = AMedColors.PrimaryTeal,
                        contentColor = AMedColors.PrimaryTealDark,
                        onClick = {
                            busy = true
                            scope.launch {
                                when (val res = onActivateKey(keyInput)) {
                                    is KeyVerificationResult.Valid -> {
                                        justActivated = res
                                        feedbackMessage = null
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
            }
        }
    }
}

@Composable
private fun MembershipMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted)
        )
        Text(
            text = value,
            style = AMedTextStyles.Label.copy(
                color = AMedColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Device ID copied", Toast.LENGTH_SHORT).show()
    }
}
