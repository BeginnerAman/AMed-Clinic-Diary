package com.amed.clinic.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.amed.clinic.R
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import kotlinx.coroutines.launch

@Composable
fun EnterPinDialog(
    title: String = "Enter Owner PIN",
    subtitle: String = "This action is locked to Owner mode.",
    onVerify: suspend (String) -> Boolean,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    AMedFormDialog(
        title = title,
        subtitle = subtitle,
        iconRes = R.drawable.ic_lucide_lock,
        onDismiss = onDismiss,
        footer = {
            PrimaryFlatButton(
                text = if (checking) "Checking..." else "Unlock",
                iconRes = R.drawable.ic_lucide_unlock,
                enabled = pin.length >= 4 && !checking,
                onClick = {
                    checking = true
                    scope.launch {
                        val ok = onVerify(pin)
                        checking = false
                        if (ok) {
                            onSuccess()
                        } else {
                            errorMsg = "Incorrect PIN. Please try again."
                            pin = ""
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        OutlinedTextField(
            value = pin,
            onValueChange = {
                pin = it.filter { c -> c.isDigit() }.take(6)
                errorMsg = null
            },
            label = { Text("PIN (4-6 digits)") },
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
}

@Composable
fun SetOwnerPinDialog(
    title: String = "Set Owner PIN",
    onSavePin: suspend (String) -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AMedColors.PrimaryTeal,
        unfocusedBorderColor = AMedColors.Border
    )

    AMedFormDialog(
        title = title,
        subtitle = "Protects reports, prices & deletes in Staff Mode",
        iconRes = R.drawable.ic_lucide_shield_check,
        onDismiss = onDismiss,
        footer = {
            PrimaryFlatButton(
                text = if (saving) "Saving..." else "Save PIN",
                iconRes = R.drawable.ic_lucide_check_circle_2,
                enabled = !saving,
                onClick = {
                    when {
                        pin1.length < 4 -> errorMsg = "Enter at least 4 digits."
                        pin1 != pin2 -> errorMsg = "PINs do not match."
                        else -> {
                            saving = true
                            scope.launch {
                                onSavePin(pin1)
                                saving = false
                                onDone()
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        OutlinedTextField(
            value = pin1,
            onValueChange = { pin1 = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
            label = { Text("New PIN (4-6 digits)") },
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
            colors = colors,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pin2,
            onValueChange = { pin2 = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
            label = { Text("Confirm PIN") },
            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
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
}
