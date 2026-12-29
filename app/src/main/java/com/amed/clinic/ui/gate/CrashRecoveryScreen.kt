package com.amed.clinic.ui.gate

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.amed.clinic.R
import com.amed.clinic.core.share.ShareHelper
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles

@Composable
fun CrashRecoveryScreen(
    crashReport: String,
    onContinueToApp: () -> Unit
) {
    val context = LocalContext.current
    var showDetails by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AMedColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(AMedSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(AMedCardShape)
                .background(AMedColors.AlertRedSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_lucide_bug),
                contentDescription = null,
                tint = AMedColors.AlertRed,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "App achanak band ho gaya tha",
            style = AMedTextStyles.ScreenTitle,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Aapka clinic data surakshit hai. Error report WhatsApp par bhej dein taaki ise jaldi theek kiya ja sake.",
            style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))
        PrimaryFlatButton(
            text = "WhatsApp par Error Bhejein",
            iconRes = R.drawable.ic_lucide_message_circle,
            onClick = { ShareHelper.shareCrashReport(context, crashReport) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedFlatButton(
            text = "App Kholein",
            iconRes = R.drawable.ic_lucide_home,
            onClick = onContinueToApp,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedFlatButton(
            text = if (showDetails) "Error Chhupayein" else "Error Details Dekhein",
            onClick = { showDetails = !showDetails },
            modifier = Modifier.fillMaxWidth()
        )

        if (showDetails) {
            Spacer(modifier = Modifier.height(12.dp))
            BentoCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = crashReport.take(1500),
                    style = AMedTextStyles.Caption.copy(color = AMedColors.TextPrimary)
                )
            }
        }
    }
}
