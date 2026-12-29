package com.amed.clinic.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch

@Composable
fun EnterPinDialog(
    title: String = "Owner PIN Dalein",
    subtitle: String = "Ye action sirf Doctor / Owner ke liye locked hai.",
    onVerify: suspend (String) -> Boolean,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AMedColors.SurfaceCard,
        shape = AMedCardShape,
        title = { Text(title, style = AMedTextStyles.SectionTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(subtitle, style = AMedTextStyles.Caption)
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = it.filter { c -> c.isDigit() }.take(6)
                        errorMsg = null
                    },
                    label = { Text("PIN (4-6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AMedColors.PrimaryTeal,
                        unfocusedBorderColor = AMedColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    StatusBanner(errorMsg.orEmpty(), BannerTone.ERROR)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Radd Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
            }
        },
        confirmButton = {
            TextButton(
                enabled = pin.length >= 4 && !checking,
                onClick = {
                    checking = true
                    scope.launch {
                        val ok = onVerify(pin)
                        checking = false
                        if (ok) {
                            onSuccess()
                        } else {
                            errorMsg = "Galat PIN - dubara koshish karein."
                            pin = ""
                        }
                    }
                }
            ) {
                Text("Unlock", style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold))
            }
        }
    )
}

@Composable
fun SetOwnerPinDialog(
    title: String = "Owner PIN Set Karein",
    onSavePin: suspend (String) -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AMedColors.PrimaryTeal,
        unfocusedBorderColor = AMedColors.Border
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AMedColors.SurfaceCard,
        shape = AMedCardShape,
        title = { Text(title, style = AMedTextStyles.SectionTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Helper Mode me kamai, rate edit, settings aur delete is PIN se surakshit rahenge.",
                    style = AMedTextStyles.Caption
                )
                OutlinedTextField(
                    value = pin1,
                    onValueChange = { pin1 = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
                    label = { Text("Naya PIN (4-6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin2,
                    onValueChange = { pin2 = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
                    label = { Text("PIN Dubara Dalein") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    StatusBanner(errorMsg.orEmpty(), BannerTone.ERROR)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Radd Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    when {
                        pin1.length < 4 -> errorMsg = "Kam se kam 4 digit ka PIN dalein."
                        pin1 != pin2 -> errorMsg = "Dono PIN match nahi kar rahe."
                        else -> {
                            saving = true
                            scope.launch {
                                onSavePin(pin1)
                                saving = false
                                onDone()
                            }
                        }
                    }
                }
            ) {
                Text("Save PIN", style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold))
            }
        }
    )
}
