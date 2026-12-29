package com.amed.clinic.ui.patients

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.data.local.db.entities.VisitItemEntity
import com.amed.clinic.data.repository.ReturnItemSelection
import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.ui.aaj.QuickChip
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedTextStyles

@Composable
fun ReturnExchangeDialog(
    items: List<VisitItemEntity>,
    onConfirmReturn: (selections: List<ReturnItemSelection>, refundMode: String, note: String, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val qtyMap = remember { mutableStateMapOf<Long, Int>() }
    var refundMode by remember { mutableStateOf(PaymentModes.CASH) }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val totalRefundPaise = items.sumOf { item ->
        val q = qtyMap[item.id] ?: 0
        StripUnitCalculator.calculateLineTotalPaise(item.unitPricePaise, q)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AMedColors.SurfaceCard,
        shape = AMedCardShape,
        title = { Text("Dawa Return / Badle", style = AMedTextStyles.ScreenTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Wapas ki gayi dawa stock me automatically wapas jud jayegi.",
                    style = AMedTextStyles.Caption
                )

                val returnableItems = items.filter { it.qtyUnits > it.returnedQtyUnits }
                if (returnableItems.isEmpty()) {
                    StatusBanner(message = "Is bill ke sabhi items pehle hi return ho chuke hain.", tone = BannerTone.INFO)
                } else {
                    returnableItems.forEach { item ->
                        val maxQty = item.qtyUnits - item.returnedQtyUnits
                        val chosen = qtyMap[item.id] ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AMedControlShape)
                                .background(AMedColors.Background)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.itemNameSnapshot,
                                    style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Max $maxQty ${item.unitLabelSnapshot} (${CurrencyFormatter.formatPaise(item.unitPricePaise)}/unit)",
                                    style = AMedTextStyles.Caption.copy(fontFeatureSettings = "tnum")
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clickable {
                                        if (chosen > 0) qtyMap[item.id] = chosen - 1
                                        errorMsg = null
                                    },
                                contentAlignment = Alignment.Center
                            ) { Text("-", style = AMedTextStyles.SectionTitle) }
                            Text(
                                text = chosen.toString(),
                                style = AMedTextStyles.Label.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clickable {
                                        if (chosen < maxQty) qtyMap[item.id] = chosen + 1
                                        errorMsg = null
                                    },
                                contentAlignment = Alignment.Center
                            ) { Text("+", style = AMedTextStyles.SectionTitle.copy(color = AMedColors.PrimaryTealDark)) }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text("Wapsi ka Tareeka", style = AMedTextStyles.Caption)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickChip("Cash", refundMode == PaymentModes.CASH, { refundMode = PaymentModes.CASH }, Modifier.weight(1f))
                    QuickChip("UPI", refundMode == PaymentModes.UPI, { refundMode = PaymentModes.UPI }, Modifier.weight(1f))
                    QuickChip("Udhaar Kam", refundMode == PaymentModes.UDHAAR, { refundMode = PaymentModes.UDHAAR }, Modifier.weight(1f))
                }

                if (totalRefundPaise > 0L) {
                    StatusBanner(
                        message = "Wapsi amount: ${CurrencyFormatter.formatPaise(totalRefundPaise)}",
                        tone = BannerTone.WARNING
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Kaaran / Note (Optional)") },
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
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Radd Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
            }
        },
        confirmButton = {
            TextButton(
                enabled = totalRefundPaise > 0L,
                onClick = {
                    val selections = qtyMap.entries
                        .filter { it.value > 0 }
                        .map { ReturnItemSelection(it.key, it.value) }
                    onConfirmReturn(selections, refundMode, note) { err -> errorMsg = err }
                }
            ) {
                Text("Return Save", style = AMedTextStyles.Label.copy(color = AMedColors.AlertRed, fontWeight = FontWeight.SemiBold))
            }
        }
    )
}
