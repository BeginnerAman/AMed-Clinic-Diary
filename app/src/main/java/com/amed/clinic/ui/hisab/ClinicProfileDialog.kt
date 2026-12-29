package com.amed.clinic.ui.hisab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.amed.clinic.data.local.prefs.ClinicProfile
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedTextStyles

@Composable
fun ClinicProfileDialog(
    current: ClinicProfile,
    onSave: (ClinicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var clinicName by remember { mutableStateOf(current.clinicName) }
    var doctorName by remember { mutableStateOf(current.doctorName) }
    var clinicPhone by remember { mutableStateOf(current.clinicPhone) }
    var clinicAddress by remember { mutableStateOf(current.clinicAddress) }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AMedColors.PrimaryTeal,
        unfocusedBorderColor = AMedColors.Border
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AMedColors.SurfaceCard,
        shape = AMedCardShape,
        title = { Text("Clinic Details", style = AMedTextStyles.ScreenTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Ye naam har WhatsApp aur SMS Parchi ke upar dikhega.",
                    style = AMedTextStyles.Caption
                )
                OutlinedTextField(
                    value = clinicName,
                    onValueChange = { clinicName = it },
                    label = { Text("Clinic ka Naam") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = doctorName,
                    onValueChange = { doctorName = it },
                    label = { Text("Doctor ka Naam (bina Dr. ke)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = clinicPhone,
                    onValueChange = { clinicPhone = it.filter { c -> c.isDigit() }.take(10) },
                    label = { Text("Clinic Phone (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = clinicAddress,
                    onValueChange = { clinicAddress = it },
                    label = { Text("Pata / Address (Optional)") },
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Radd Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        ClinicProfile(
                            clinicName = clinicName,
                            doctorName = doctorName,
                            clinicPhone = clinicPhone,
                            clinicAddress = clinicAddress
                        )
                    )
                }
            ) {
                Text("Save", style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold))
            }
        }
    )
}
