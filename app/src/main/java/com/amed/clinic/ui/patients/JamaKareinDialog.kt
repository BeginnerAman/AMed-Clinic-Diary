package com.amed.clinic.ui.patients

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.ui.aaj.QuickChip
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedTextStyles

@Composable
fun JamaKareinDialog(
    patientName: String,
    currentDuePaise: Long,
    isSaving: Boolean,
    onSave: (amountPaise: Long, paymentMode: String, note: String, shareReceipt: Boolean, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember {
        mutableStateOf(
            if (currentDuePaise > 0L) {
                CurrencyFormatter.formatPaise(currentDuePaise, includeSymbol = false).replace(",", "")
            } else {
                ""
            }
        )
    }
    var paymentMode by remember { mutableStateOf(PaymentModes.CASH) }
    var noteText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AMedColors.SurfaceCard,
        shape = AMedCardShape,
        title = {
            Text(text = "+ Jama Karein", style = AMedTextStyles.ScreenTitle)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = patientName,
                    style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold)
                )
                StatusBanner(
                    message = if (currentDuePaise > 0L) {
                        "Baaki Udhaar: ${CurrencyFormatter.formatPaise(currentDuePaise)}"
                    } else {
                        "Abhi koi udhaar baaki nahi hai (Saaf)."
                    },
                    tone = if (currentDuePaise > 0L) BannerTone.ERROR else BannerTone.SUCCESS
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMsg = null
                    },
                    label = { Text("Jama Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AMedColors.PrimaryTeal,
                        unfocusedBorderColor = AMedColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (currentDuePaise > 0L) {
                        QuickChip(
                            label = "Poora",
                            selected = CurrencyFormatter.parseRupeesToPaise(amountText) == currentDuePaise,
                            onClick = {
                                amountText = CurrencyFormatter.formatPaise(currentDuePaise, includeSymbol = false).replace(",", "")
                                errorMsg = null
                            }
                        )
                    }
                    listOf(50L, 100L, 200L, 500L).forEach { r ->
                        QuickChip(
                            label = "₹$r",
                            selected = CurrencyFormatter.parseRupeesToPaise(amountText) == r * 100L,
                            onClick = {
                                amountText = r.toString()
                                errorMsg = null
                            }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickChip(
                        label = "Cash",
                        selected = paymentMode == PaymentModes.CASH,
                        onClick = { paymentMode = PaymentModes.CASH },
                        modifier = Modifier.weight(1f)
                    )
                    QuickChip(
                        label = "UPI",
                        selected = paymentMode == PaymentModes.UPI,
                        onClick = { paymentMode = PaymentModes.UPI },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (Optional)") },
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AMedColors.PrimaryTeal,
                        unfocusedBorderColor = AMedColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    StatusBanner(message = errorMsg.orEmpty(), tone = BannerTone.ERROR)
                }

                Spacer(modifier = Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedFlatButton(
                        text = "Save & Share",
                        iconRes = R.drawable.ic_lucide_share_2,
                        enabled = !isSaving,
                        borderColor = AMedColors.PrimaryTeal,
                        contentColor = AMedColors.PrimaryTealDark,
                        onClick = {
                            val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                            if (paise == null || paise <= 0L) {
                                errorMsg = "Sahi amount dalein."
                                return@OutlinedFlatButton
                            }
                            onSave(paise, paymentMode, noteText, true) { err -> errorMsg = err }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryFlatButton(
                        text = if (isSaving) "..." else "Save",
                        enabled = !isSaving,
                        onClick = {
                            val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                            if (paise == null || paise <= 0L) {
                                errorMsg = "Sahi amount dalein."
                                return@PrimaryFlatButton
                            }
                            onSave(paise, paymentMode, noteText, false) { err -> errorMsg = err }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Band Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
            }
        }
    )
}
