package com.amed.clinic.ui.aaj

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.dao.PatientWithBalance
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.repository.DraftBillItem
import com.amed.clinic.data.repository.KitPreloadData
import com.amed.clinic.data.repository.VisitDraftPayload
import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.domain.model.UnitTypes
import com.amed.clinic.domain.model.VisitItemTypes
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedChipShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen flat modal for sub-10-second 3-tap patient & bill entry.
 * Auto-saves drafts continuously so phone calls or interruptions never lose data.
 */
@Composable
fun BillEntrySheet(
    initialDraft: VisitDraftPayload,
    patients: List<PatientWithBalance>,
    medicines: List<MedicineWithStock>,
    quickServices: List<QuickServiceEntity>,
    comboKits: List<ComboKitEntity>,
    isSaving: Boolean,
    onLoadKit: suspend (ComboKitEntity) -> KitPreloadData,
    onSaveDraft: (VisitDraftPayload) -> Unit,
    onDiscardDraft: () -> Unit,
    onSaveVisit: (VisitDraftPayload, shareAfterSave: Boolean, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val today = remember { DateFormatters.todayEpochDay() }

    var draft by remember { mutableStateOf(initialDraft) }
    var patientQuery by remember { mutableStateOf(initialDraft.patientName) }
    var showPatientDropdown by remember { mutableStateOf(false) }
    var showExtraPatientFields by remember {
        mutableStateOf(
            initialDraft.guardianName.isNotBlank() ||
                initialDraft.villageArea.isNotBlank() ||
                initialDraft.ageText.isNotBlank()
        )
    }

    var medQuery by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var shouldFlushDraft by remember { mutableStateOf(true) }

    // Auto-save draft cleanly whenever user pauses typing (400ms debounce).
    LaunchedEffect(draft, shouldFlushDraft) {
        if (shouldFlushDraft) {
            delay(400L)
            onSaveDraft(draft)
        }
    }

    // Flush draft immediately if user leaves screen via call/back.
    DisposableEffect(Unit) {
        onDispose {
            if (shouldFlushDraft) {
                onSaveDraft(draft)
            }
        }
    }

    val matchingPatients by remember(patientQuery, patients) {
        derivedStateOf {
            if (patientQuery.isBlank() || draft.selectedPatientId != null) {
                emptyList()
            } else {
                patients
                    .map { it to FuzzySearchMatcher.scoreMatch(patientQuery, it.name, it.phone, it.guardianName, it.villageArea) }
                    .filter { it.second > 0 }
                    .sortedByDescending { it.second }
                    .take(5)
                    .map { it.first }
            }
        }
    }

    val matchingMedicines by remember(medQuery, medicines) {
        derivedStateOf {
            if (medQuery.isBlank()) {
                emptyList()
            } else {
                medicines
                    .map { it to FuzzySearchMatcher.scoreMatch(medQuery, it.name, it.genericName) }
                    .filter { it.second > 0 }
                    .sortedByDescending { it.second }
                    .take(6)
                    .map { it.first }
            }
        }
    }

    val medById = remember(medicines) { medicines.associateBy { it.id } }

    val itemsTotalPaise = remember(draft.items) {
        draft.items.sumOf { StripUnitCalculator.calculateLineTotalPaise(it.unitPricePaise, it.qtyUnits) }
    }
    val effectiveTotalPaise = draft.manualTotalOverridePaise ?: itemsTotalPaise
    var amountText by remember(effectiveTotalPaise) {
        mutableStateOf(
            if (effectiveTotalPaise == 0L) "" else CurrencyFormatter.formatPaise(effectiveTotalPaise, includeSymbol = false).replace(",", "")
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AMedColors.Background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AMedColors.SurfaceCard)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_x),
                        contentDescription = "Band Karein",
                        tint = AMedColors.TextPrimary
                    )
                }
                Text(
                    text = "Naya Patient / Bill",
                    style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Clear",
                    style = AMedTextStyles.Label.copy(color = AMedColors.AlertRed, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier
                        .clip(AMedControlShape)
                        .clickable {
                            shouldFlushDraft = false
                            draft = VisitDraftPayload()
                            patientQuery = ""
                            medQuery = ""
                            amountText = ""
                            errorMessage = null
                            onDiscardDraft()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = AMedSpacing.ScreenHorizontal,
                    vertical = 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (errorMessage != null) {
                    item(key = "err") {
                        StatusBanner(message = errorMessage.orEmpty(), tone = BannerTone.ERROR)
                    }
                }

                // 1. Patient Block
                item(key = "patient_block") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Patient", style = AMedTextStyles.SectionTitle)
                            Text(
                                text = if (showExtraPatientFields) "Kam Fields" else "+ Pita / Gaon / Umar",
                                style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark),
                                modifier = Modifier
                                    .clip(AMedControlShape)
                                    .clickable { showExtraPatientFields = !showExtraPatientFields }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = patientQuery,
                            onValueChange = { input ->
                                patientQuery = input
                                errorMessage = null
                                draft = draft.copy(selectedPatientId = null, patientName = input)
                                showPatientDropdown = true
                            },
                            label = { Text("Patient ka Naam") },
                            placeholder = { Text("Naam ya mobile likhein / bol kar type karein") },
                            trailingIcon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_mic),
                                    contentDescription = null,
                                    tint = AMedColors.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            singleLine = true,
                            shape = AMedControlShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AMedColors.PrimaryTeal,
                                unfocusedBorderColor = AMedColors.Border
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (draft.selectedPatientId != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusBanner(
                                message = "Purana patient chuna gaya: ${draft.patientName}",
                                tone = BannerTone.INFO,
                                actionLabel = "Change",
                                onActionClick = {
                                    draft = draft.copy(selectedPatientId = null)
                                    showPatientDropdown = true
                                }
                            )
                        }

                        if (showPatientDropdown && matchingPatients.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(AMedControlShape)
                                    .background(AMedColors.Background)
                                    .padding(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                matchingPatients.forEach { p ->
                                    val sub = listOfNotNull(
                                        p.guardianName,
                                        p.villageArea,
                                        p.age?.let { "$it saal" },
                                        p.phone
                                    ).joinToString(" - ")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(AMedControlShape)
                                            .background(AMedColors.SurfaceCard)
                                            .clickable {
                                                patientQuery = p.name
                                                showPatientDropdown = false
                                                draft = draft.copy(
                                                    selectedPatientId = p.id,
                                                    patientName = p.name,
                                                    patientPhone = p.phone.orEmpty(),
                                                    guardianName = p.guardianName.orEmpty(),
                                                    villageArea = p.villageArea.orEmpty(),
                                                    ageText = p.age?.toString().orEmpty()
                                                )
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = p.name, style = AMedTextStyles.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (sub.isNotBlank()) {
                                                Text(text = sub, style = AMedTextStyles.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (p.udhaarBalancePaise > 0L) {
                                            AmountText(
                                                text = "Due ${CurrencyFormatter.formatPaise(p.udhaarBalancePaise)}",
                                                color = AMedColors.AlertRed,
                                                style = AMedTextStyles.Label.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (draft.selectedPatientId == null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = draft.patientPhone,
                                onValueChange = { input ->
                                    val digits = input.filter { it.isDigit() }.take(10)
                                    draft = draft.copy(patientPhone = digits)
                                },
                                label = { Text("Phone (Optional)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = AMedControlShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AMedColors.PrimaryTeal,
                                    unfocusedBorderColor = AMedColors.Border
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (showExtraPatientFields && draft.selectedPatientId == null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = draft.guardianName,
                                onValueChange = { draft = draft.copy(guardianName = it) },
                                label = { Text("Pita / Pati ka Naam") },
                                singleLine = true,
                                shape = AMedControlShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AMedColors.PrimaryTeal,
                                    unfocusedBorderColor = AMedColors.Border
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = draft.villageArea,
                                    onValueChange = { draft = draft.copy(villageArea = it) },
                                    label = { Text("Gaon / Mohalla") },
                                    singleLine = true,
                                    shape = AMedControlShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AMedColors.PrimaryTeal,
                                        unfocusedBorderColor = AMedColors.Border
                                    ),
                                    modifier = Modifier.weight(1.4f)
                                )
                                OutlinedTextField(
                                    value = draft.ageText,
                                    onValueChange = { draft = draft.copy(ageText = it.filter { c -> c.isDigit() }.take(3)) },
                                    label = { Text("Umar") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = AMedControlShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AMedColors.PrimaryTeal,
                                        unfocusedBorderColor = AMedColors.Border
                                    ),
                                    modifier = Modifier.weight(0.6f)
                                )
                            }
                        }
                    }
                }

                // 2. Quick Combo Kits & Services (1-tap)
                item(key = "quick_add") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text(text = "Combo Kits (1-Tap)", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            comboKits.forEach { kit ->
                                QuickChip(
                                    label = kit.name,
                                    selected = false,
                                    onClick = {
                                        scope.launch {
                                            val preload = onLoadKit(kit)
                                            val merged = mergeBillItems(draft.items, preload.items)
                                            draft = draft.copy(
                                                items = merged,
                                                complaintNote = if (draft.complaintNote.isBlank()) kit.name else draft.complaintNote,
                                                manualTotalOverridePaise = null
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = "Services (Stock nahi ghatta)", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickServices.forEach { svc ->
                                val label = "${svc.name} ${CurrencyFormatter.formatPaise(svc.defaultAmountPaise)}"
                                QuickChip(
                                    label = label,
                                    selected = draft.items.any { it.key == "svc_${svc.id}" },
                                    onClick = {
                                        val svcItem = DraftBillItem(
                                            key = "svc_${svc.id}",
                                            itemType = VisitItemTypes.SERVICE,
                                            serviceId = svc.id,
                                            name = svc.name,
                                            qtyUnits = 1,
                                            unitLabel = "service",
                                            unitPricePaise = svc.defaultAmountPaise
                                        )
                                        draft = draft.copy(
                                            items = mergeBillItems(draft.items, listOf(svcItem)),
                                            manualTotalOverridePaise = null
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // 3. Medicines Picker (fuzzy search + zero/expired warning)
                item(key = "med_picker") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text(text = "Dawa Jodein", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = medQuery,
                            onValueChange = { medQuery = it },
                            placeholder = { Text("Dawa ka naam (typo chalega)") },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_search),
                                    contentDescription = null,
                                    tint = AMedColors.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (medQuery.isNotEmpty()) {
                                    IconButton(onClick = { medQuery = "" }) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_lucide_x),
                                            contentDescription = "Clear",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = AMedControlShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AMedColors.PrimaryTeal,
                                unfocusedBorderColor = AMedColors.Border
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (matchingMedicines.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                matchingMedicines.forEach { med ->
                                    val stockText = StripUnitCalculator.formatStockUnits(med.totalUnitsRemaining, med.unitsPerStrip, med.unitType)
                                    val isOut = med.totalUnitsRemaining <= 0
                                    val isExpired = med.hasExpiredStock
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(AMedControlShape)
                                            .background(AMedColors.Background)
                                            .clickable {
                                                val item = DraftBillItem(
                                                    key = "med_${med.id}",
                                                    itemType = VisitItemTypes.MEDICINE,
                                                    medicineId = med.id,
                                                    name = med.name,
                                                    qtyUnits = 1,
                                                    unitLabel = UnitTypes.singularLabel(med.unitType),
                                                    unitPricePaise = med.unitSellPricePaise
                                                )
                                                draft = draft.copy(
                                                    items = mergeBillItems(draft.items, listOf(item)),
                                                    manualTotalOverridePaise = null
                                                )
                                                medQuery = ""
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = med.name, style = AMedTextStyles.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "$stockText - ${StripUnitCalculator.formatStripHint(med.unitsPerStrip, med.unitType)}",
                                                style = AMedTextStyles.Caption.copy(
                                                    color = if (isOut || isExpired) AMedColors.AlertRed else AMedColors.TextMuted
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        AmountText(
                                            text = CurrencyFormatter.formatPaise(med.unitSellPricePaise),
                                            style = AMedTextStyles.Label.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }
                        }

                        if (draft.items.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                draft.items.forEach { item ->
                                    val medInfo = item.medicineId?.let { medById[it] }
                                    val warningTag = when {
                                        medInfo == null -> null
                                        medInfo.totalUnitsRemaining <= 0 -> "Stock khatam hai"
                                        medInfo.hasExpiredStock -> "Expire dawa check karein"
                                        medInfo.earliestExpiryDate != null && medInfo.earliestExpiryDate < today -> "Expire dawa"
                                        item.qtyUnits > medInfo.totalUnitsRemaining -> "Stock kam hai"
                                        else -> null
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val lineAmt = StripUnitCalculator.calculateLineTotalPaise(item.unitPricePaise, item.qtyUnits)
                                            Text(
                                                text = "${CurrencyFormatter.formatPaise(item.unitPricePaise)} x ${item.qtyUnits} ${item.unitLabel} = ${CurrencyFormatter.formatPaise(lineAmt)}",
                                                style = AMedTextStyles.Caption.copy(fontFeatureSettings = "tnum")
                                            )
                                            if (warningTag != null) {
                                                Text(
                                                    text = warningTag,
                                                    style = AMedTextStyles.Caption.copy(
                                                        color = AMedColors.AlertRed,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                )
                                            }
                                        }
                                        QtyStepper(
                                            qty = item.qtyUnits,
                                            onDecrement = {
                                                val updated = if (item.qtyUnits <= 1) {
                                                    draft.items.filterNot { it.key == item.key }
                                                } else {
                                                    draft.items.map { if (it.key == item.key) it.copy(qtyUnits = it.qtyUnits - 1) else it }
                                                }
                                                draft = draft.copy(items = updated, manualTotalOverridePaise = null)
                                            },
                                            onIncrement = {
                                                val updated = draft.items.map {
                                                    if (it.key == item.key) it.copy(qtyUnits = it.qtyUnits + 1) else it
                                                }
                                                draft = draft.copy(items = updated, manualTotalOverridePaise = null)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Amount Presets & Payment Modes
                item(key = "payment_block") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text(text = "Bill Amount & Payment", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { input ->
                                amountText = input
                                val parsed = CurrencyFormatter.parseRupeesToPaise(input)
                                if (parsed != null) {
                                    draft = draft.copy(manualTotalOverridePaise = parsed)
                                }
                            },
                            label = { Text("Kul Bill (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = AMedControlShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AMedColors.PrimaryTeal,
                                unfocusedBorderColor = AMedColors.Border
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(50L, 100L, 150L, 200L).forEach { rupee ->
                                val paise = rupee * 100L
                                QuickChip(
                                    label = "₹$rupee",
                                    selected = effectiveTotalPaise == paise,
                                    onClick = {
                                        amountText = rupee.toString()
                                        draft = draft.copy(manualTotalOverridePaise = paise)
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                PaymentModes.CASH to "Cash",
                                PaymentModes.UPI to "UPI",
                                PaymentModes.UDHAAR to "Udhaar",
                                PaymentModes.MUFT to "Muft"
                            ).forEach { (mode, label) ->
                                QuickChip(
                                    label = label,
                                    selected = !draft.isSplitMode && draft.paymentMode == mode,
                                    selectedBg = if (mode == PaymentModes.UDHAAR) AMedColors.AlertRedSoft else AMedColors.PrimaryTealSoft,
                                    selectedFg = if (mode == PaymentModes.UDHAAR) AMedColors.AlertRed else AMedColors.PrimaryTealDark,
                                    onClick = {
                                        draft = draft.copy(paymentMode = mode, isSplitMode = false)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Layer 2: Expandable "Aur Options" Drawer (hidden by default)
                item(key = "aur_options") {
                    AurOptionsDrawer(
                        draft = draft,
                        effectiveTotalPaise = effectiveTotalPaise,
                        onDraftChange = { updated -> draft = updated }
                    )
                }
            }

            // Sticky thumb-friendly Save Bar
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AMedColors.SurfaceCard)
                    .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedFlatButton(
                    text = "Save & Share",
                    iconRes = R.drawable.ic_lucide_share_2,
                    enabled = !isSaving,
                    borderColor = AMedColors.PrimaryTeal,
                    contentColor = AMedColors.PrimaryTealDark,
                    onClick = {
                        shouldFlushDraft = false
                        onSaveVisit(draft, true) { err ->
                            shouldFlushDraft = true
                            errorMessage = err
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                PrimaryFlatButton(
                    text = if (isSaving) "Saving..." else "Save Karein",
                    iconRes = R.drawable.ic_lucide_check_circle_2,
                    enabled = !isSaving,
                    onClick = {
                        shouldFlushDraft = false
                        onSaveVisit(draft, false) { err ->
                            shouldFlushDraft = true
                            errorMessage = err
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun QuickChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedBg: Color = AMedColors.PrimaryTealSoft,
    selectedFg: Color = AMedColors.PrimaryTealDark
) {
    Surface(
        shape = AMedChipShape,
        color = if (selected) selectedBg else AMedColors.SurfaceCard,
        border = BorderStroke(1.dp, if (selected) selectedFg.copy(alpha = 0.45f) else AMedColors.Border),
        shadowElevation = 0.dp,
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(AMedChipShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = AMedTextStyles.Label.copy(
                    color = if (selected) selectedFg else AMedColors.TextPrimary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QtyStepper(
    qty: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(AMedControlShape)
            .background(AMedColors.Background)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(onClick = onDecrement),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "-", style = AMedTextStyles.SectionTitle)
        }
        Text(
            text = qty.toString(),
            style = AMedTextStyles.Label.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(onClick = onIncrement),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "+", style = AMedTextStyles.SectionTitle.copy(color = AMedColors.PrimaryTealDark))
        }
    }
}

private fun mergeBillItems(existing: List<DraftBillItem>, added: List<DraftBillItem>): List<DraftBillItem> {
    val map = LinkedHashMap<String, DraftBillItem>()
    existing.forEach { map[it.key] = it }
    added.forEach { incoming ->
        val prev = map[incoming.key]
        map[incoming.key] = if (prev != null) {
            prev.copy(qtyUnits = prev.qtyUnits + incoming.qtyUnits)
        } else {
            incoming
        }
    }
    return map.values.toList()
}
