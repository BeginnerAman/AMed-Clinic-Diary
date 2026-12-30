package com.amed.clinic.ui.dawa

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.ComboKitItemEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.repository.KitItemDraft
import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.UnitTypes
import com.amed.clinic.ui.aaj.QuickChip
import com.amed.clinic.ui.components.AMedFormDialog
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedTextStyles
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicineFormDialog(
    existing: MedicineWithStock?,
    isSaving: Boolean,
    onSave: (
        name: String,
        generic: String,
        unitType: String,
        unitsPerStrip: Int,
        stripSellPaise: Long,
        stripBuyPaise: Long,
        lowThresholdUnits: Int,
        openingStrips: Int,
        onError: (String) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var generic by remember { mutableStateOf(existing?.genericName.orEmpty()) }
    val existingUnit = existing?.unitType ?: UnitTypes.TABLET
    val existingIsCustom = existing != null && !UnitTypes.isStandard(existingUnit)
    var unitType by remember { mutableStateOf(if (existingIsCustom) UnitTypes.OTHER else existingUnit) }
    var customUnitText by remember { mutableStateOf(if (existingIsCustom) existingUnit else "") }
    var showAllUnits by remember {
        mutableStateOf(existingIsCustom || (existingUnit !in UnitTypes.COMMON))
    }
    var perStripText by remember { mutableStateOf((existing?.unitsPerStrip ?: 10).toString()) }
    var sellText by remember {
        mutableStateOf(
            if (existing != null && existing.stripSellPricePaise > 0L) {
                CurrencyFormatter.formatPaise(existing.stripSellPricePaise, false).replace(",", "")
            } else ""
        )
    }
    var buyText by remember {
        mutableStateOf(
            if (existing != null && existing.stripBuyPricePaise > 0L) {
                CurrencyFormatter.formatPaise(existing.stripBuyPricePaise, false).replace(",", "")
            } else ""
        )
    }
    var lowText by remember { mutableStateOf((existing?.lowStockThresholdUnits ?: 20).toString()) }
    var openingStripsText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AMedColors.PrimaryTeal,
        unfocusedBorderColor = AMedColors.Border
    )

    val perStripPreview = perStripText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val effectiveUnitType = if (unitType == UnitTypes.OTHER) {
        customUnitText.trim().ifEmpty { UnitTypes.OTHER }
    } else {
        unitType
    }
    val packHintWord = UnitTypes.packLabel(effectiveUnitType, perStripPreview)
    val pluralPackHintWord = UnitTypes.pluralPackLabel(effectiveUnitType, perStripPreview)

    AMedFormDialog(
        title = if (existing == null) "Add Medicine" else "Edit Medicine",
        subtitle = if (existing == null) "Add new medicine to catalog" else existing.name,
        iconRes = R.drawable.ic_lucide_pill,
        onDismiss = onDismiss,
        footer = {
            PrimaryFlatButton(
                text = if (isSaving) "Saving..." else "Save Medicine",
                iconRes = R.drawable.ic_lucide_check_circle_2,
                enabled = !isSaving,
                onClick = {
                    if (unitType == UnitTypes.OTHER && customUnitText.trim().isEmpty()) {
                        errorMsg = "Enter a custom unit name (e.g. Jar, Box)."
                        return@PrimaryFlatButton
                    }
                    val sellPaise = if (sellText.isBlank()) {
                        0L
                    } else {
                        CurrencyFormatter.parseRupeesToPaise(sellText) ?: run {
                            errorMsg = "Enter a valid sell price."
                            return@PrimaryFlatButton
                        }
                    }
                    val buyPaise = if (buyText.isBlank()) {
                        0L
                    } else {
                        CurrencyFormatter.parseRupeesToPaise(buyText) ?: run {
                            errorMsg = "Enter a valid purchase price."
                            return@PrimaryFlatButton
                        }
                    }
                    onSave(
                        name,
                        generic,
                        effectiveUnitType,
                        perStripPreview,
                        sellPaise,
                        buyPaise,
                        lowText.toIntOrNull() ?: 20,
                        openingStripsText.toIntOrNull() ?: 0
                    ) { err -> errorMsg = err }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = { Text("Medicine Name") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            shape = AMedControlShape,
            colors = colors,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = generic,
            onValueChange = { generic = it },
            label = { Text("Salt / Generic (Optional)") },
            singleLine = true,
            shape = AMedControlShape,
            colors = colors,
            modifier = Modifier.fillMaxWidth()
        )
        Text(text = "Unit Type", style = AMedTextStyles.Caption)
        val visibleUnits = if (showAllUnits) UnitTypes.ALL else UnitTypes.COMMON
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            visibleUnits.forEach { t ->
                QuickChip(
                    label = UnitTypes.displayLabel(t),
                    selected = unitType == t,
                    onClick = {
                        unitType = t
                        errorMsg = null
                    }
                )
            }
            if (!showAllUnits) {
                QuickChip(
                    label = "More / Other",
                    selected = false,
                    onClick = { showAllUnits = true }
                )
            } else {
                QuickChip(
                    label = "Less",
                    selected = false,
                    onClick = {
                        if (unitType in UnitTypes.COMMON) {
                            showAllUnits = false
                        } else {
                            unitType = UnitTypes.TABLET
                            showAllUnits = false
                        }
                    }
                )
            }
        }
        if (unitType == UnitTypes.OTHER) {
            OutlinedTextField(
                value = customUnitText,
                onValueChange = { customUnitText = it.take(20); errorMsg = null },
                label = { Text("Custom Unit") },
                placeholder = { Text("e.g. Jar, Tin, Kit, Roll") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = perStripText,
                onValueChange = { perStripText = it.filter { c -> c.isDigit() }.take(5) },
                label = { Text("Units / Pack", maxLines = 1) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = lowText,
                onValueChange = { lowText = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text("Low Alert", maxLines = 1) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "${StripUnitCalculator.formatStripHint(perStripPreview, effectiveUnitType)} - Price per $packHintWord (₹)",
            style = AMedTextStyles.Caption.copy(color = AMedColors.PrimaryTealDark)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = sellText,
                onValueChange = { sellText = it; errorMsg = null },
                label = { Text("Sell (₹)", maxLines = 1) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = buyText,
                onValueChange = { buyText = it; errorMsg = null },
                label = { Text("Buy (₹)", maxLines = 1) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.weight(1f)
            )
        }
        if (existing == null) {
            OutlinedTextField(
                value = openingStripsText,
                onValueChange = { openingStripsText = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text("Opening Stock ($pluralPackHintWord)", maxLines = 1) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (errorMsg != null) {
            StatusBanner(message = errorMsg.orEmpty(), tone = BannerTone.ERROR)
        }
    }
}

@Composable
fun StockInwardDialog(
    medicine: MedicineWithStock,
    isSaving: Boolean,
    onSave: (
        strips: Int,
        looseUnits: Int,
        batchNumber: String,
        expiryEpochDay: Long?,
        buyPricePerStripPaise: Long,
        note: String,
        onError: (String) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var stripsText by remember { mutableStateOf("") }
    var looseText by remember { mutableStateOf("") }
    var batchText by remember { mutableStateOf("") }
    var expiryText by remember { mutableStateOf("") } // MM/YYYY
    var buyText by remember {
        mutableStateOf(
            if (medicine.stripBuyPricePaise > 0L) {
                CurrencyFormatter.formatPaise(medicine.stripBuyPricePaise, false).replace(",", "")
            } else ""
        )
    }
    var noteText by remember { mutableStateOf("") }
    var showBatchDetails by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val totalUnits = StripUnitCalculator.toTotalUnits(
        stripsText.toIntOrNull() ?: 0,
        looseText.toIntOrNull() ?: 0,
        medicine.unitsPerStrip
    )
    val newTotalUnits = medicine.totalUnitsRemaining + totalUnits

    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AMedColors.PrimaryTeal,
        unfocusedBorderColor = AMedColors.Border
    )

    AMedFormDialog(
        title = "Add Stock",
        subtitle = "${medicine.name} - ${StripUnitCalculator.formatStripHint(medicine.unitsPerStrip, medicine.unitType)}",
        iconRes = R.drawable.ic_lucide_plus,
        onDismiss = onDismiss,
        footer = {
            PrimaryFlatButton(
                text = if (isSaving) "Saving..." else "Add Stock",
                iconRes = R.drawable.ic_lucide_check_circle_2,
                enabled = !isSaving,
                onClick = {
                    val expiryDay = if (expiryText.isBlank()) {
                        null
                    } else {
                        parseMonthYearToEpochDay(expiryText) ?: run {
                            showBatchDetails = true
                            errorMsg = "Invalid expiry format. Use MM/YYYY (e.g. 08/2027)."
                            return@PrimaryFlatButton
                        }
                    }
                    val buyPaise = if (buyText.isBlank()) {
                        0L
                    } else {
                        CurrencyFormatter.parseRupeesToPaise(buyText) ?: run {
                            showBatchDetails = true
                            errorMsg = "Enter a valid purchase price."
                            return@PrimaryFlatButton
                        }
                    }
                    onSave(
                        stripsText.toIntOrNull() ?: 0,
                        looseText.toIntOrNull() ?: 0,
                        batchText,
                        expiryDay,
                        buyPaise,
                        noteText
                    ) { err -> errorMsg = err }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        // Quick strip/pack preset chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(1, 2, 5, 10).forEach { preset ->
                QuickChip(
                    label = "+$preset",
                    selected = stripsText == preset.toString(),
                    onClick = {
                        stripsText = preset.toString()
                        errorMsg = null
                    }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = stripsText,
                onValueChange = { stripsText = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
                label = { Text(if (medicine.unitsPerStrip > 1) "Strips / Boxes" else "Quantity") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.weight(1f)
            )
            if (medicine.unitsPerStrip > 1) {
                OutlinedTextField(
                    value = looseText,
                    onValueChange = { looseText = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
                    label = { Text("Loose ${UnitTypes.singularLabel(medicine.unitType)}", maxLines = 1) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        StatusBanner(
            message = if (totalUnits > 0) {
                "New stock: ${medicine.totalUnitsRemaining} -> $newTotalUnits (+$totalUnits ${UnitTypes.singularLabel(medicine.unitType)})"
            } else {
                "Current stock: ${StripUnitCalculator.formatStockUnits(medicine.totalUnitsRemaining, medicine.unitsPerStrip, medicine.unitType)}"
            },
            tone = if (totalUnits > 0) BannerTone.SUCCESS else BannerTone.INFO
        )

        // Collapsible optional batch, expiry & purchase details
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AMedControlShape)
                .background(AMedColors.Background)
                .clickable { showBatchDetails = !showBatchDetails }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Batch, Expiry & Supplier (Optional)",
                style = AMedTextStyles.Label.copy(color = AMedColors.TextPrimary, fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f)
            )
            Icon(
                painter = painterResource(
                    id = if (showBatchDetails) R.drawable.ic_lucide_chevron_up else R.drawable.ic_lucide_chevron_down
                ),
                contentDescription = null,
                tint = AMedColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        if (showBatchDetails) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = batchText,
                    onValueChange = { batchText = it.uppercase() },
                    label = { Text("Batch No.", maxLines = 1) },
                    placeholder = { Text("Optional") },
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = expiryText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(6)
                        expiryText = if (digits.length > 2) "${digits.substring(0, 2)}/${digits.substring(2)}" else digits
                        errorMsg = null
                    },
                    label = { Text("Expiry", maxLines = 1) },
                    placeholder = { Text("MM/YYYY") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = buyText,
                onValueChange = { buyText = it; errorMsg = null },
                label = { Text("Purchase Price / Pack (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Supplier / Note (Optional)") },
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (errorMsg != null) {
            StatusBanner(message = errorMsg.orEmpty(), tone = BannerTone.ERROR)
        }
    }
}

@Composable
fun AdjustStockDialog(
    medicine: MedicineWithStock,
    isSaving: Boolean,
    onSave: (targetUnits: Int, note: String, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val initStrips = if (medicine.unitsPerStrip > 1) medicine.totalUnitsRemaining / medicine.unitsPerStrip else medicine.totalUnitsRemaining
    val initLoose = if (medicine.unitsPerStrip > 1) medicine.totalUnitsRemaining % medicine.unitsPerStrip else 0

    var stripsText by remember { mutableStateOf(initStrips.toString()) }
    var looseText by remember { mutableStateOf(if (initLoose > 0) initLoose.toString() else "") }
    var noteText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val targetUnits = StripUnitCalculator.toTotalUnits(
        stripsText.toIntOrNull() ?: 0,
        looseText.toIntOrNull() ?: 0,
        medicine.unitsPerStrip
    )
    val delta = targetUnits - medicine.totalUnitsRemaining
    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AMedColors.PrimaryTeal,
        unfocusedBorderColor = AMedColors.Border
    )

    AMedFormDialog(
        title = "Adjust Stock",
        subtitle = "${medicine.name} - Current: ${StripUnitCalculator.formatStockUnits(medicine.totalUnitsRemaining, medicine.unitsPerStrip, medicine.unitType)}",
        iconRes = R.drawable.ic_lucide_sliders_horizontal,
        onDismiss = onDismiss,
        footer = {
            PrimaryFlatButton(
                text = if (isSaving) "Updating..." else "Update Stock",
                iconRes = R.drawable.ic_lucide_check_circle_2,
                enabled = !isSaving,
                onClick = { onSave(targetUnits, noteText) { err -> errorMsg = err } },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = stripsText,
                onValueChange = { stripsText = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
                label = { Text(if (medicine.unitsPerStrip > 1) "Strips / Boxes" else "Exact Count") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.weight(1f)
            )
            if (medicine.unitsPerStrip > 1) {
                OutlinedTextField(
                    value = looseText,
                    onValueChange = { looseText = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
                    label = { Text("Loose ${UnitTypes.singularLabel(medicine.unitType)}", maxLines = 1) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = AMedControlShape,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickChip(
                label = "Set to 0",
                selected = targetUnits == 0,
                selectedBg = AMedColors.AlertRedSoft,
                selectedFg = AMedColors.AlertRed,
                onClick = {
                    stripsText = "0"
                    looseText = ""
                    errorMsg = null
                }
            )
        }
        val diffLabel = when {
            delta > 0 -> "+$delta units"
            delta < 0 -> "$delta units"
            else -> "No change"
        }
        StatusBanner(
            message = "New stock: ${medicine.totalUnitsRemaining} -> $targetUnits ($diffLabel)",
            tone = if (delta == 0) BannerTone.INFO else BannerTone.WARNING
        )
        OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("Reason (Optional)") },
            placeholder = { Text("e.g. Stock recount, damaged") },
            singleLine = true,
            shape = AMedControlShape,
            colors = colors,
            modifier = Modifier.fillMaxWidth()
        )
        if (errorMsg != null) {
            StatusBanner(message = errorMsg.orEmpty(), tone = BannerTone.ERROR)
        }
    }
}

@Composable
fun QuickServiceDialog(
    existing: QuickServiceEntity?,
    onSave: (name: String, amountPaise: Long, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var amtText by remember {
        mutableStateOf(
            if (existing != null) CurrencyFormatter.formatPaise(existing.defaultAmountPaise, false).replace(",", "") else ""
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AMedColors.PrimaryTeal,
        unfocusedBorderColor = AMedColors.Border
    )

    AMedFormDialog(
        title = if (existing == null) "New Service" else "Edit Service",
        subtitle = "Does not affect medicine stock",
        iconRes = R.drawable.ic_lucide_check_circle_2,
        onDismiss = onDismiss,
        footer = {
            PrimaryFlatButton(
                text = "Save Service",
                iconRes = R.drawable.ic_lucide_check_circle_2,
                onClick = {
                    val amt = if (amtText.isBlank()) {
                        0L
                    } else {
                        CurrencyFormatter.parseRupeesToPaise(amtText) ?: run {
                            errorMsg = "Enter a valid charge amount."
                            return@PrimaryFlatButton
                        }
                    }
                    onSave(name, amt) { err -> errorMsg = err }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = { Text("Service Name") },
            singleLine = true,
            shape = AMedControlShape,
            colors = colors,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = amtText,
            onValueChange = { amtText = it; errorMsg = null },
            label = { Text("Default Charge (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = AMedControlShape,
            colors = colors,
            modifier = Modifier.fillMaxWidth()
        )
        if (errorMsg != null) {
            StatusBanner(message = errorMsg.orEmpty(), tone = BannerTone.ERROR)
        }
    }
}

@Composable
fun ComboKitDialog(
    existing: ComboKitEntity?,
    initialItems: List<ComboKitItemEntity>,
    medicines: List<MedicineWithStock>,
    services: List<QuickServiceEntity>,
    onSave: (name: String, items: List<KitItemDraft>, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var search by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedItems = remember {
        mutableStateListOf<KitItemDraft>().apply {
            initialItems.forEach {
                add(KitItemDraft(it.medicineId, it.serviceId, it.defaultQtyUnits, it.dosageNote))
            }
        }
    }

    val medMap = remember(medicines) { medicines.associateBy { it.id } }
    val svcMap = remember(services) { services.associateBy { it.id } }
    val filteredMeds = remember(search, medicines) {
        if (search.isBlank()) emptyList()
        else medicines.filter { FuzzySearchMatcher.matches(search, it.name, it.genericName) }.take(5)
    }

    AMedFormDialog(
        title = if (existing == null) "New Quick Kit" else "Edit Quick Kit",
        subtitle = "Group medicines & services for 1-tap billing",
        iconRes = R.drawable.ic_lucide_pill,
        onDismiss = onDismiss,
        footer = {
            PrimaryFlatButton(
                text = "Save Kit",
                iconRes = R.drawable.ic_lucide_check_circle_2,
                onClick = { onSave(name, selectedItems.toList()) { err -> errorMsg = err } },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = { Text("Kit Name (e.g. Fever Kit)") },
            singleLine = true,
            shape = AMedControlShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AMedColors.PrimaryTeal,
                unfocusedBorderColor = AMedColors.Border
            ),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search and add medicine...") },
            singleLine = true,
            shape = AMedControlShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AMedColors.PrimaryTeal,
                unfocusedBorderColor = AMedColors.Border
            ),
            modifier = Modifier.fillMaxWidth()
        )
        filteredMeds.forEach { med ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AMedControlShape)
                    .background(AMedColors.Background)
                    .clickable {
                        if (selectedItems.none { it.medicineId == med.id }) {
                            selectedItems.add(KitItemDraft(medicineId = med.id, qtyUnits = 4))
                        }
                        search = ""
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(med.name, style = AMedTextStyles.Body, modifier = Modifier.weight(1f))
                Text("+", style = AMedTextStyles.SectionTitle.copy(color = AMedColors.PrimaryTealDark))
            }
        }
        Text("Add Services", style = AMedTextStyles.Caption)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            services.forEach { svc ->
                val active = selectedItems.any { it.serviceId == svc.id }
                QuickChip(
                    label = svc.name,
                    selected = active,
                    onClick = {
                        if (active) {
                            selectedItems.removeAll { it.serviceId == svc.id }
                        } else {
                            selectedItems.add(KitItemDraft(serviceId = svc.id, qtyUnits = 1))
                        }
                    }
                )
            }
        }
        if (selectedItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text("Selected Items (${selectedItems.size})", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
            selectedItems.forEachIndexed { idx, item ->
                val label = item.medicineId?.let { medMap[it]?.name }
                    ?: item.serviceId?.let { svcMap[it]?.name }
                    ?: "Item"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AMedControlShape)
                        .background(AMedColors.Background)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, style = AMedTextStyles.Label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clickable {
                                if (item.qtyUnits <= 1) selectedItems.removeAt(idx)
                                else selectedItems[idx] = item.copy(qtyUnits = item.qtyUnits - 1)
                            },
                        contentAlignment = Alignment.Center
                    ) { Text("-", style = AMedTextStyles.SectionTitle) }
                    Text("${item.qtyUnits}", style = AMedTextStyles.Label.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clickable {
                                selectedItems[idx] = item.copy(qtyUnits = item.qtyUnits + 1)
                            },
                        contentAlignment = Alignment.Center
                    ) { Text("+", style = AMedTextStyles.SectionTitle.copy(color = AMedColors.PrimaryTealDark)) }
                }
            }
        }
        if (errorMsg != null) {
            StatusBanner(message = errorMsg.orEmpty(), tone = BannerTone.ERROR)
        }
    }
}

private fun parseMonthYearToEpochDay(raw: String): Long? {
    val clean = raw.trim().replace("-", "/")
    val parts = clean.split('/')
    if (parts.size != 2) return null
    val month = parts[0].toIntOrNull() ?: return null
    val year = parts[1].toIntOrNull() ?: return null
    if (month !in 1..12 || year !in 2020..2100) return null
    return runCatching {
        val ym = YearMonth.of(year, month)
        LocalDate.of(year, month, ym.lengthOfMonth()).toEpochDay()
    }.getOrNull()
}
