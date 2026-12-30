package com.amed.clinic.ui.hisab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.amed.clinic.R
import com.amed.clinic.data.local.prefs.ClinicProfile
import com.amed.clinic.ui.components.AMedFormDialog
import com.amed.clinic.ui.components.PrimaryFlatButton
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

    AMedFormDialog(
        title = "Clinic Profile",
        subtitle = "Shown on receipts & WhatsApp shares",
        iconRes = R.drawable.ic_lucide_home,
        onDismiss = onDismiss,
        footer = {
            PrimaryFlatButton(
                text = "Save Profile",
                iconRes = R.drawable.ic_lucide_check_circle_2,
                onClick = {
                    onSave(
                        ClinicProfile(
                            clinicName = clinicName,
                            doctorName = doctorName,
                            clinicPhone = clinicPhone,
                            clinicAddress = clinicAddress
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        if (clinicName.isNotBlank() || doctorName.isNotBlank()) {
            Surface(
                shape = AMedControlShape,
                color = AMedColors.Background,
                border = BorderStroke(1.dp, AMedColors.Border),
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("Receipt Header Preview", style = AMedTextStyles.Caption)
                    Text(
                        text = listOfNotNull(
                            clinicName.trim().takeIf { it.isNotEmpty() },
                            doctorName.trim().takeIf { it.isNotEmpty() }?.let { "Dr. $it" }
                        ).joinToString(" - "),
                        style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
        OutlinedTextField(
            value = clinicName,
            onValueChange = { clinicName = it },
            label = { Text("Clinic Name") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            shape = AMedControlShape,
            colors = colors,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = doctorName,
            onValueChange = { doctorName = it },
            label = { Text("Doctor Name") },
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
            label = { Text("Address (Optional)") },
            singleLine = true,
            shape = AMedControlShape,
            colors = colors,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
