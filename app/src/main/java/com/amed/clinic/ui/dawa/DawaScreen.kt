package com.amed.clinic.ui.dawa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.ComboKitItemEntity
import com.amed.clinic.data.local.db.entities.MedicineBatchEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.db.entities.StockLedgerEntity
import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.UnitTypes
import com.amed.clinic.ui.aaj.QuickChip
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EmptyStateCard
import com.amed.clinic.ui.components.FlatSearchBar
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

@Composable
fun DawaScreen(
    viewModel: DawaViewModel,
    isHelperLocked: Boolean = false,
    onRequestOwnerUnlock: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedMedId by viewModel.selectedMedicineId.collectAsStateWithLifecycle()
    val detailBatches by viewModel.detailBatches.collectAsStateWithLifecycle()
    val detailPassbook by viewModel.detailPassbook.collectAsStateWithLifecycle()
    val starterOpeningCount by viewModel.starterOpeningBatchCount.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var subTab by remember { mutableIntStateOf(0) } // 0=Stock, 1=Combo Kits, 2=Services
    var showMedicineForm by remember { mutableStateOf<Pair<Boolean, MedicineWithStock?>>(false to null) }
    var showInwardFor by remember { mutableStateOf<MedicineWithStock?>(null) }
    var showAdjustFor by remember { mutableStateOf<MedicineWithStock?>(null) }
    var showResetStarterConfirm by remember { mutableStateOf(false) }
    var showServiceDialog by remember { mutableStateOf<Pair<Boolean, QuickServiceEntity?>>(false to null) }
    var showKitDialog by remember { mutableStateOf<Triple<Boolean, ComboKitEntity?, List<ComboKitItemEntity>>>(Triple(false, null, emptyList())) }

    val selectedMed = remember(selectedMedId, state.allMedicines) {
        selectedMedId?.let { id -> state.allMedicines.firstOrNull { it.id == id } }
    }
    val today = remember { DateFormatters.todayEpochDay() }
    val soonExpiry = today + 60L

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshTodayIfChanged()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Medicines", style = AMedTextStyles.ScreenTitle, modifier = Modifier.weight(1f))
            OutlinedFlatButton(
                text = when (subTab) {
                    0 -> "+ Add Medicine"
                    1 -> "+ New Kit"
                    else -> "+ Service"
                },
                borderColor = AMedColors.PrimaryTeal,
                contentColor = AMedColors.PrimaryTealDark,
                onClick = {
                    when (subTab) {
                        0 -> showMedicineForm = true to null
                        1 -> showKitDialog = Triple(true, null, emptyList())
                        else -> showServiceDialog = true to null
                    }
                }
            )
        }

        // Segmented sub-tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AMedSpacing.ScreenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChip(label = "Stock (${state.allMedicines.size})", selected = subTab == 0, onClick = { subTab = 0 }, modifier = Modifier.weight(1f))
            QuickChip(label = "Quick Kits", selected = subTab == 1, onClick = { subTab = 1 }, modifier = Modifier.weight(1f))
            QuickChip(label = "Services", selected = subTab == 2, onClick = { subTab = 2 }, modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (subTab == 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AMedSpacing.ScreenHorizontal),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlatSearchBar(
                    value = state.query,
                    onValueChange = { viewModel.onQueryChange(it) },
                    placeholder = "Search medicines..."
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StockFilter.entries.forEach { f ->
                        QuickChip(
                            label = f.label,
                            selected = state.filter == f,
                            selectedBg = if (f == StockFilter.EXPIRY) AMedColors.AlertRedSoft else AMedColors.PrimaryTealSoft,
                            selectedFg = if (f == StockFilter.EXPIRY) AMedColors.AlertRed else AMedColors.PrimaryTealDark,
                            onClick = { viewModel.onFilterChange(f) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = AMedSpacing.ScreenHorizontal, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (errorBanner != null) {
                item(key = "err") {
                    StatusBanner(message = errorBanner.orEmpty(), tone = BannerTone.ERROR, actionLabel = "OK", onActionClick = { viewModel.dismissError() })
                }
            }

            when (subTab) {
                0 -> {
                    if (starterOpeningCount > 0 && !isHelperLocked) {
                        item(key = "reset_starter_banner") {
                            StatusBanner(
                                message = "$starterOpeningCount medicines have preset starter stock.",
                                tone = BannerTone.INFO,
                                actionLabel = "Set to 0",
                                onActionClick = { showResetStarterConfirm = true }
                            )
                        }
                    }
                    if (state.filteredMedicines.isEmpty()) {
                        item(key = "empty_med") {
                            EmptyStateCard(
                                iconRes = R.drawable.ic_lucide_pill,
                                title = "No medicines found",
                                subtitle = "Tap + Add Medicine to add clinic stock."
                            )
                        }
                    } else {
                        items(items = state.filteredMedicines, key = { it.id }) { med ->
                            val isOut = med.totalUnitsRemaining <= 0
                            val isLow = !isOut && med.totalUnitsRemaining <= med.lowStockThresholdUnits
                            val isSoonExp = !med.hasExpiredStock && med.earliestExpiryDate != null && med.earliestExpiryDate <= soonExpiry

                            val badgeText = when {
                                med.hasExpiredStock -> "Expired"
                                isOut -> "Out of Stock"
                                isSoonExp -> "Expiring Soon"
                                isLow -> "Low Stock"
                                else -> null
                            }
                            val badgeColor = if (med.hasExpiredStock || isOut) AMedColors.AlertRed else AMedColors.WarningAmber
                            val badgeBg = if (med.hasExpiredStock || isOut) AMedColors.AlertRedSoft else AMedColors.WarningAmberSoft

                            BentoCard(modifier = Modifier.fillMaxWidth(), onClick = { viewModel.openMedicineDetail(med.id) }) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = med.name,
                                            style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = listOfNotNull(
                                            med.genericName,
                                            StripUnitCalculator.formatStripHint(med.unitsPerStrip, med.unitType)
                                        ).joinToString(" - ")
                                        Text(text = sub, style = AMedTextStyles.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (badgeText != null) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Surface(
                                                shape = AMedChipShape,
                                                color = badgeBg,
                                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.25f)),
                                                shadowElevation = 0.dp
                                            ) {
                                                Text(
                                                    text = badgeText,
                                                    style = AMedTextStyles.Caption.copy(color = badgeColor, fontWeight = FontWeight.SemiBold),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = StripUnitCalculator.formatStockUnits(med.totalUnitsRemaining, med.unitsPerStrip, med.unitType),
                                            style = AMedTextStyles.Label.copy(
                                                color = if (isOut) AMedColors.AlertRed else AMedColors.TextPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            )
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val packLabel = UnitTypes.packLabel(med.unitType, med.unitsPerStrip)
                                        AmountText(
                                            text = "${CurrencyFormatter.formatPaise(med.stripSellPricePaise)}/$packLabel",
                                            color = AMedColors.TextMuted,
                                            style = AMedTextStyles.Caption
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (state.comboKits.isEmpty()) {
                        item(key = "empty_kit") {
                            EmptyStateCard(
                                iconRes = R.drawable.ic_lucide_sliders_horizontal,
                                title = "No quick kits yet",
                                subtitle = "Create 1-tap presets like Fever Kit."
                            )
                        }
                    } else {
                        items(items = state.comboKits, key = { it.id }) { kit ->
                            BentoCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        val items = viewModel.getKitItems(kit.id)
                                        showKitDialog = Triple(true, kit, items)
                                    }
                                }
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = kit.name, style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold))
                                        Text(text = "Tap to edit items", style = AMedTextStyles.Caption)
                                    }
                                    IconButton(onClick = {
                                        if (isHelperLocked) onRequestOwnerUnlock() else viewModel.deleteComboKit(kit.id)
                                    }) {
                                        Icon(painter = painterResource(id = R.drawable.ic_lucide_trash_2), contentDescription = "Delete", tint = AMedColors.AlertRed, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (state.quickServices.isEmpty()) {
                        item(key = "empty_svc") {
                            EmptyStateCard(
                                iconRes = R.drawable.ic_lucide_check_circle_2,
                                title = "No services yet",
                                subtitle = "Add Fees, Injection, Dressing, or Drip."
                            )
                        }
                    } else {
                        items(items = state.quickServices, key = { it.id }) { svc ->
                            BentoCard(modifier = Modifier.fillMaxWidth(), onClick = {
                                if (isHelperLocked) onRequestOwnerUnlock() else showServiceDialog = true to svc
                            }) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = svc.name, style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold))
                                        Text(text = "Does not affect stock", style = AMedTextStyles.Caption)
                                    }
                                    AmountText(text = CurrencyFormatter.formatPaise(svc.defaultAmountPaise))
                                    IconButton(onClick = {
                                        if (isHelperLocked) onRequestOwnerUnlock() else viewModel.deleteQuickService(svc.id)
                                    }) {
                                        Icon(painter = painterResource(id = R.drawable.ic_lucide_trash_2), contentDescription = "Delete", tint = AMedColors.AlertRed, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item(key = "bottom_pad") { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    selectedMed?.let { med ->
        MedicineDetailSheet(
            medicine = med,
            batches = detailBatches,
            passbook = detailPassbook,
            showBatches = state.batchExpiryVisible || med.hasExpiredStock,
            onDismiss = { viewModel.closeMedicineDetail() },
            onAddStock = { showInwardFor = med },
            onAdjustStock = {
                if (isHelperLocked) onRequestOwnerUnlock() else showAdjustFor = med
            },
            onEdit = {
                if (isHelperLocked) onRequestOwnerUnlock() else showMedicineForm = true to med
            },
            onDelete = {
                if (isHelperLocked) onRequestOwnerUnlock() else viewModel.softDeleteMedicine(med.id)
            }
        )
    }

    if (showMedicineForm.first) {
        val editing = showMedicineForm.second
        MedicineFormDialog(
            existing = editing,
            isSaving = isSaving,
            onSave = { name, gen, type, perStrip, sell, buy, low, openStrips, onErr ->
                viewModel.saveMedicine(
                    id = editing?.id,
                    name = name,
                    genericName = gen,
                    unitType = type,
                    unitsPerStrip = perStrip,
                    stripSellPricePaise = sell,
                    stripBuyPricePaise = buy,
                    lowStockThresholdUnits = low,
                    openingStrips = openStrips,
                    onDone = { showMedicineForm = false to null },
                    onError = onErr
                )
            },
            onDismiss = { showMedicineForm = false to null }
        )
    }

    showInwardFor?.let { med ->
        StockInwardDialog(
            medicine = med,
            isSaving = isSaving,
            onSave = { strips, loose, batch, exp, buy, note, onErr ->
                viewModel.addStockBatch(
                    medicineId = med.id,
                    strips = strips,
                    looseUnits = loose,
                    batchNumber = batch,
                    expiryEpochDay = exp,
                    buyPricePerStripPaise = buy,
                    note = note,
                    onDone = { showInwardFor = null },
                    onError = onErr
                )
            },
            onDismiss = { showInwardFor = null }
        )
    }

    showAdjustFor?.let { med ->
        AdjustStockDialog(
            medicine = med,
            isSaving = isSaving,
            onSave = { targetUnits, note, onErr ->
                viewModel.setExactStock(
                    medicineId = med.id,
                    targetUnits = targetUnits,
                    note = note,
                    onDone = { showAdjustFor = null },
                    onError = onErr
                )
            },
            onDismiss = { showAdjustFor = null }
        )
    }

    if (showResetStarterConfirm) {
        AlertDialog(
            onDismissRequest = { showResetStarterConfirm = false },
            containerColor = AMedColors.SurfaceCard,
            shape = AMedCardShape,
            title = { Text("Reset Starter Stock to 0?", style = AMedTextStyles.SectionTitle) },
            text = {
                Text(
                    "Only the preset starter stock on $starterOpeningCount medicines will be set to 0. Any stock you added manually and your sales history remain safe.",
                    style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted)
                )
            },
            dismissButton = {
                TextButton(onClick = { showResetStarterConfirm = false }) {
                    Text("Cancel", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetStarterConfirm = false
                    viewModel.resetStarterOpeningStock()
                }) {
                    Text("Set to 0", style = AMedTextStyles.Label.copy(color = AMedColors.AlertRed, fontWeight = FontWeight.SemiBold))
                }
            }
        )
    }

    if (showServiceDialog.first) {
        val editing = showServiceDialog.second
        QuickServiceDialog(
            existing = editing,
            onSave = { name, amt, onErr ->
                viewModel.saveQuickService(editing?.id, name, amt, { showServiceDialog = false to null }, onErr)
            },
            onDismiss = { showServiceDialog = false to null }
        )
    }

    if (showKitDialog.first) {
        val editing = showKitDialog.second
        ComboKitDialog(
            existing = editing,
            initialItems = showKitDialog.third,
            medicines = state.allMedicines,
            services = state.quickServices,
            onSave = { name, items, onErr ->
                viewModel.saveComboKit(editing?.id, name, items, { showKitDialog = Triple(false, null, emptyList()) }, onErr)
            },
            onDismiss = { showKitDialog = Triple(false, null, emptyList()) }
        )
    }
}

@Composable
private fun MedicineDetailSheet(
    medicine: MedicineWithStock,
    batches: List<MedicineBatchEntity>,
    passbook: List<StockLedgerEntity>,
    showBatches: Boolean,
    onDismiss: () -> Unit,
    onAddStock: () -> Unit,
    onAdjustStock: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val today = remember { DateFormatters.todayEpochDay() }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AMedColors.SurfaceCard)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(painter = painterResource(id = R.drawable.ic_lucide_x), contentDescription = "Close")
                }
                Text(
                    text = medicine.name,
                    style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEdit) {
                    Icon(painter = painterResource(id = R.drawable.ic_lucide_file_pen_line), contentDescription = "Edit", tint = AMedColors.TextMuted, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(painter = painterResource(id = R.drawable.ic_lucide_trash_2), contentDescription = "Delete", tint = AMedColors.AlertRed, modifier = Modifier.size(19.dp))
                }
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(AMedSpacing.ScreenHorizontal),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "summary") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text(text = medicine.genericName.orEmpty().ifEmpty { "Clinic Medicine" }, style = AMedTextStyles.Caption)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = StripUnitCalculator.formatStockUnits(medicine.totalUnitsRemaining, medicine.unitsPerStrip, medicine.unitType),
                            style = AMedTextStyles.HeroKpi.copy(
                                color = if (medicine.totalUnitsRemaining <= 0) AMedColors.AlertRed else AMedColors.PrimaryTealDark
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${StripUnitCalculator.formatStripHint(medicine.unitsPerStrip, medicine.unitType)} | Sell: ${CurrencyFormatter.formatPaise(medicine.stripSellPricePaise)} (${CurrencyFormatter.formatPaise(medicine.unitSellPricePaise)}/unit)",
                            style = AMedTextStyles.Caption.copy(fontFeatureSettings = "tnum")
                        )
                        if (medicine.hasExpiredStock) {
                            Spacer(modifier = Modifier.height(8.dp))
                            StatusBanner(message = "Expired batch in stock. Please verify before dispensing.", tone = BannerTone.ERROR)
                        }
                    }
                }

                item(key = "cta") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedFlatButton(
                            text = "Adjust Stock",
                            iconRes = R.drawable.ic_lucide_sliders_horizontal,
                            onClick = onAdjustStock,
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryFlatButton(
                            text = "Add Stock",
                            iconRes = R.drawable.ic_lucide_plus,
                            onClick = onAddStock,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (showBatches && batches.isNotEmpty()) {
                    item(key = "batch_hdr") {
                        Text("Batches & Expiry", style = AMedTextStyles.SectionTitle)
                    }
                    items(items = batches, key = { "b_${it.id}" }) { batch ->
                        val isExpired = batch.expiryDate != null && batch.expiryDate < today
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = batch.batchNumber ?: "Batch", style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium))
                                    Text(
                                        text = "Exp: ${DateFormatters.formatExpiryEpochDay(batch.expiryDate)}",
                                        style = AMedTextStyles.Caption.copy(color = if (isExpired) AMedColors.AlertRed else AMedColors.TextMuted)
                                    )
                                }
                                AmountText(
                                    text = StripUnitCalculator.formatStockUnits(batch.qtyRemainingUnits, medicine.unitsPerStrip, medicine.unitType),
                                    color = if (isExpired) AMedColors.AlertRed else AMedColors.TextPrimary,
                                    style = AMedTextStyles.Label.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }

                item(key = "pb_hdr") {
                    Text("Stock History (${passbook.size})", style = AMedTextStyles.SectionTitle)
                }
                if (passbook.isEmpty()) {
                    item(key = "pb_empty") {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_lucide_hard_drive,
                            title = "No stock history yet",
                            subtitle = "Stock additions and sales will appear here."
                        )
                    }
                } else {
                    items(items = passbook, key = { "s_${it.id}" }) { row ->
                        val isPlus = row.deltaUnits > 0
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val titleText = row.note?.takeIf { it.isNotBlank() } ?: stockReasonLabel(row.reason)
                                    val reasonBadge = stockReasonLabel(row.reason)
                                    Text(text = titleText, style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "$reasonBadge - ${DateFormatters.formatDateTime(row.entryTimestamp)} - Bal: ${row.balanceAfterUnits}",
                                        style = AMedTextStyles.Caption.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                AmountText(
                                    text = "${if (isPlus) "+" else ""}${row.deltaUnits}",
                                    color = if (isPlus) AMedColors.PaidGreen else AMedColors.AlertRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = AMedColors.SurfaceCard,
            shape = AMedCardShape,
            title = { Text("Delete Medicine?", style = AMedTextStyles.SectionTitle) },
            text = { Text("${medicine.name} will remain in the Recycle Bin for 30 days.", style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted)) },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted)) }
            },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete() }) {
                    Text("Delete", style = AMedTextStyles.Label.copy(color = AMedColors.AlertRed, fontWeight = FontWeight.SemiBold))
                }
            }
        )
    }
}

private fun stockReasonLabel(reason: String): String = when (reason) {
    "OPENING" -> "Opening Stock"
    "PURCHASE" -> "Stock In"
    "SALE" -> "Sale"
    "RETURN" -> "Return"
    "ADJUST" -> "Adjustment"
    "UNDO_REVERT" -> "Undo Revert"
    "SAMPLE_PURGE" -> "Sample Removed"
    else -> reason
}
