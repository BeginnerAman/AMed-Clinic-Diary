package com.amed.clinic.ui.aaj

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.amed.clinic.core.media.PhotoCompressor
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.data.local.db.dao.MedicineWithStock
import com.amed.clinic.data.local.db.dao.PatientWithBalance
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.repository.DraftBillItem
import com.amed.clinic.data.repository.KitPreloadData
import com.amed.clinic.data.repository.VisitDraftPayload
import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.domain.model.UnitTypes
import com.amed.clinic.domain.model.VisitItemTypes
import com.amed.clinic.ui.components.AMedConfirmDialog
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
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
    val context = androidx.compose.ui.platform.LocalContext.current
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
    var nameError by remember { mutableStateOf<String?>(null) }
    var amountError by remember { mutableStateOf<String?>(null) }
    var moreOptionsError by remember { mutableStateOf<String?>(null) }
    var forceExpandMoreOptionsSignal by remember { mutableStateOf(0) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var duplicateMatchPending by remember { mutableStateOf<Pair<PatientWithBalance, Boolean>?>(null) }
    var shouldFlushDraft by remember { mutableStateOf(true) }
    var expandedItemKey by remember { mutableStateOf<String?>(null) }
    var selectedKitIds by remember {
        mutableStateOf(
            comboKits
                .filter { k -> initialDraft.complaintNote.split(", ").any { it.trim().equals(k.name, ignoreCase = true) } }
                .map { it.id }
                .toSet()
        )
    }
    var kitItemKeysById by remember { mutableStateOf<Map<Long, List<String>>>(emptyMap()) }
    var complaintManuallyEdited by remember {
        mutableStateOf(
            initialDraft.complaintNote.isNotBlank() &&
                comboKits.none { initialDraft.complaintNote.split(", ").any { part -> part.trim().equals(it.name, ignoreCase = true) } }
        )
    }
    val listState = rememberLazyListState()
    val patientNameFocus = remember { FocusRequester() }

    // Photo pickers live at sheet root (OUTSIDE LazyColumn) so scrolling/IME resize never cancels callbacks.
    var photoBusy by remember { mutableStateOf(false) }
    var photoFeedback by remember { mutableStateOf<String?>(null) }
    var pendingCameraUriStr by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }

    fun handlePickedPhotoUri(uri: Uri) {
        photoBusy = true
        photoFeedback = null
        scope.launch {
            when (val res = PhotoCompressor.compressFromUri(context, uri, "bill")) {
                is AppResult.Success -> {
                    val oldPath = draft.billPhotoPath
                    if (!oldPath.isNullOrBlank() && oldPath != res.data.absolutePath) {
                        PhotoCompressor.deletePhotoQuietly(oldPath)
                    }
                    draft = draft.copy(billPhotoPath = res.data.absolutePath)
                    photoFeedback = "Photo saved (${(res.data.sizeBytes / 1024L).coerceAtLeast(1L)} KB)"
                }
                is AppResult.Error -> photoFeedback = res.message
            }
            photoBusy = false
        }
    }

    val legacyGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) handlePickedPhotoUri(uri)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedPhotoUri(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uriStr = pendingCameraUriStr
        val tmpPath = pendingCameraFilePath
        pendingCameraUriStr = null
        pendingCameraFilePath = null
        if (success && !uriStr.isNullOrBlank()) {
            photoBusy = true
            photoFeedback = null
            scope.launch {
                val uri = Uri.parse(uriStr)
                when (val res = PhotoCompressor.compressFromUri(context, uri, "bill")) {
                    is AppResult.Success -> {
                        val oldPath = draft.billPhotoPath
                        if (!oldPath.isNullOrBlank() && oldPath != res.data.absolutePath) {
                            PhotoCompressor.deletePhotoQuietly(oldPath)
                        }
                        draft = draft.copy(billPhotoPath = res.data.absolutePath)
                        photoFeedback = "Photo saved (${(res.data.sizeBytes / 1024L).coerceAtLeast(1L)} KB)"
                    }
                    is AppResult.Error -> photoFeedback = res.message
                }
                tmpPath?.let { PhotoCompressor.deletePhotoQuietly(it) }
                photoBusy = false
            }
        } else {
            tmpPath?.let { PhotoCompressor.deletePhotoQuietly(it) }
        }
    }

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
    val isFreeSingleMode = !draft.isSplitMode && draft.paymentMode == PaymentModes.MUFT
    val netPayablePaise = if (isFreeSingleMode) {
        0L
    } else {
        (effectiveTotalPaise - draft.discountPaise).coerceAtLeast(0L)
    }

    var amountText by remember {
        mutableStateOf(
            if (effectiveTotalPaise == 0L) "" else CurrencyFormatter.formatPaise(effectiveTotalPaise, includeSymbol = false).replace(",", "")
        )
    }

    // Sync local text only when effectiveTotalPaise changes externally (item added, preset chip, Clear, Reset).
    // Never overwrites active decimal typing like "100." or "100.0".
    LaunchedEffect(effectiveTotalPaise) {
        if (CurrencyFormatter.parseRupeesToPaise(amountText) != effectiveTotalPaise) {
            amountText = if (effectiveTotalPaise == 0L) {
                ""
            } else {
                CurrencyFormatter.formatPaise(effectiveTotalPaise, includeSymbol = false).replace(",", "")
            }
            amountError = null
        }
    }

    val hasDraftContent = draft.selectedPatientId != null ||
        draft.patientName.isNotBlank() ||
        draft.patientPhone.isNotBlank() ||
        draft.complaintNote.isNotBlank() ||
        draft.items.isNotEmpty() ||
        draft.manualTotalOverridePaise != null ||
        draft.discountPaise > 0L ||
        !draft.billPhotoPath.isNullOrBlank()

    fun performClearAll() {
        PhotoCompressor.deletePhotoQuietly(draft.billPhotoPath)
        draft = VisitDraftPayload()
        patientQuery = ""
        medQuery = ""
        amountText = ""
        nameError = null
        amountError = null
        moreOptionsError = null
        errorMessage = null
        expandedItemKey = null
        selectedKitIds = emptySet()
        kitItemKeysById = emptyMap()
        complaintManuallyEdited = false
        photoFeedback = null
        showPatientDropdown = false
        shouldFlushDraft = true
        onDiscardDraft()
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
                        contentDescription = "Close",
                        tint = AMedColors.TextPrimary
                    )
                }
                Text(
                    text = "New Bill",
                    style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Clear",
                    style = AMedTextStyles.Label.copy(color = AMedColors.AlertRed, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier
                        .clip(AMedControlShape)
                        .clickable {
                            if (hasDraftContent) {
                                showClearConfirm = true
                            } else {
                                performClearAll()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = AMedSpacing.ScreenHorizontal,
                    vertical = 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 0. Patient Block
                item(key = "patient_block") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Patient", style = AMedTextStyles.SectionTitle)
                            Text(
                                text = if (showExtraPatientFields) "Less Fields" else "+ More Details",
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
                                nameError = null
                                errorMessage = null
                                draft = draft.copy(selectedPatientId = null, patientName = input)
                                showPatientDropdown = true
                            },
                            label = { Text("Patient Name") },
                            placeholder = { Text("Name or phone number") },
                            isError = nameError != null,
                            supportingText = nameError?.let { msg -> { Text(msg) } },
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(patientNameFocus)
                        )

                        if (draft.selectedPatientId != null) {
                            val selectedPatient = patients.firstOrNull { it.id == draft.selectedPatientId }
                            val selectedMeta = listOfNotNull(
                                selectedPatient?.guardianName?.takeIf { it.isNotBlank() },
                                selectedPatient?.villageArea?.takeIf { it.isNotBlank() },
                                selectedPatient?.age?.let { "${it}y" },
                                selectedPatient?.phone?.takeIf { it.isNotBlank() }
                            ).joinToString(" - ")
                            val duePaise = selectedPatient?.udhaarBalancePaise ?: 0L
                            val dueSuffix = if (duePaise > 0L) " | Due ${CurrencyFormatter.formatPaise(duePaise)}" else ""
                            val bannerMsg = buildString {
                                append(draft.patientName)
                                if (selectedMeta.isNotBlank()) append(" - $selectedMeta")
                                append(dueSuffix)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusBanner(
                                message = bannerMsg,
                                tone = if (duePaise > 0L) BannerTone.WARNING else BannerTone.INFO,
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
                                        p.age?.let { "${it}y" },
                                        p.phone
                                    ).joinToString(" - ")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(AMedControlShape)
                                            .background(AMedColors.SurfaceCard)
                                            .clickable {
                                                patientQuery = p.name
                                                nameError = null
                                                errorMessage = null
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
                                label = { Text("Father / Husband Name") },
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
                                    label = { Text("Village / Area", maxLines = 1) },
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
                                    label = { Text("Age", maxLines = 1) },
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

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draft.complaintNote,
                            onValueChange = {
                                complaintManuallyEdited = it.isNotBlank()
                                draft = draft.copy(complaintNote = it)
                            },
                            label = { Text("Complaint / Note (Optional)") },
                            placeholder = { Text("e.g. Fever, Cough, Follow-up") },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            singleLine = true,
                            shape = AMedControlShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AMedColors.PrimaryTeal,
                                unfocusedBorderColor = AMedColors.Border
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 2. Quick Combo Kits & Services (1-tap)
                item(key = "quick_add") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text(text = "Quick Kits", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            comboKits.forEach { kit ->
                                val isKitSelected = kit.id in selectedKitIds
                                QuickChip(
                                    label = kit.name,
                                    selected = isKitSelected,
                                    onClick = {
                                        if (isKitSelected) {
                                            // Toggle OFF: remove items added by this kit and update auto-complaint.
                                            scope.launch {
                                                val removeKeys = kitItemKeysById[kit.id]?.toSet()
                                                    ?: onLoadKit(kit).items.map { it.key }.toSet()
                                                val updatedKitIds = selectedKitIds - kit.id
                                                val updatedItems = if (removeKeys.isEmpty()) {
                                                    draft.items
                                                } else {
                                                    draft.items.filterNot { it.key in removeKeys }
                                                }
                                                selectedKitIds = updatedKitIds
                                                kitItemKeysById = kitItemKeysById - kit.id
                                                val nextComplaint = if (!complaintManuallyEdited) {
                                                    comboKits.filter { it.id in updatedKitIds }.joinToString(", ") { it.name }
                                                } else {
                                                    draft.complaintNote
                                                }
                                                draft = draft.copy(
                                                    items = updatedItems,
                                                    complaintNote = nextComplaint,
                                                    manualTotalOverridePaise = null
                                                )
                                            }
                                        } else {
                                            // Toggle ON: add kit items and sync auto-complaint.
                                            scope.launch {
                                                val preload = onLoadKit(kit)
                                                val updatedKitIds = selectedKitIds + kit.id
                                                val addedKeys = preload.items.map { it.key }
                                                val merged = mergeBillItems(draft.items, preload.items)
                                                selectedKitIds = updatedKitIds
                                                kitItemKeysById = kitItemKeysById + (kit.id to addedKeys)
                                                val nextComplaint = if (!complaintManuallyEdited) {
                                                    comboKits.filter { it.id in updatedKitIds }.joinToString(", ") { it.name }
                                                } else {
                                                    draft.complaintNote
                                                }
                                                draft = draft.copy(
                                                    items = merged,
                                                    complaintNote = nextComplaint,
                                                    manualTotalOverridePaise = null
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = "Services (no stock deduction)", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickServices.forEach { svc ->
                                val svcKey = "svc_${svc.id}"
                                val isSvcSelected = draft.items.any { it.key == svcKey }
                                val label = "${svc.name} ${CurrencyFormatter.formatPaise(svc.defaultAmountPaise)}"
                                QuickChip(
                                    label = label,
                                    selected = isSvcSelected,
                                    onClick = {
                                        if (isSvcSelected) {
                                            // Toggle OFF: remove service from bill.
                                            draft = draft.copy(
                                                items = draft.items.filterNot { it.key == svcKey },
                                                manualTotalOverridePaise = null
                                            )
                                        } else {
                                            // Toggle ON: add service once.
                                            val svcItem = DraftBillItem(
                                                key = svcKey,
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
                                    }
                                )
                            }
                        }
                    }
                }

                // 3. Medicines Picker (fuzzy search + zero/expired warning)
                item(key = "med_picker") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text(text = "Add Medicines", style = AMedTextStyles.SectionTitle)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = medQuery,
                            onValueChange = { medQuery = it },
                            placeholder = { Text("Search medicine...") },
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
                                        medInfo.totalUnitsRemaining <= 0 -> "Out of stock"
                                        medInfo.hasExpiredStock -> "Expired batch available"
                                        medInfo.earliestExpiryDate != null && medInfo.earliestExpiryDate < today -> "Expired"
                                        item.qtyUnits > medInfo.totalUnitsRemaining -> "Low stock"
                                        else -> null
                                    }
                                    val isExpanded = expandedItemKey == item.key
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(AMedControlShape)
                                            .clickable {
                                                expandedItemKey = if (isExpanded) null else item.key
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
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
                                                val doseLabel = item.dosageNote?.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                                                Text(
                                                    text = "${CurrencyFormatter.formatPaise(item.unitPricePaise)} x ${item.qtyUnits} ${item.unitLabel} = ${CurrencyFormatter.formatPaise(lineAmt)}$doseLabel",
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
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(AMedControlShape)
                                                    .clickable {
                                                        val updated = draft.items.filterNot { it.key == item.key }
                                                        if (expandedItemKey == item.key) expandedItemKey = null
                                                        draft = draft.copy(items = updated, manualTotalOverridePaise = null)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_lucide_x),
                                                    contentDescription = "Remove",
                                                    tint = AMedColors.TextMuted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        if (isExpanded && item.itemType == VisitItemTypes.MEDICINE) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            val stripSize = medInfo?.unitsPerStrip?.takeIf { it > 1 }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                QuickChip(
                                                    label = "+5",
                                                    selected = false,
                                                    onClick = {
                                                        val updated = draft.items.map {
                                                            if (it.key == item.key) it.copy(qtyUnits = it.qtyUnits + 5) else it
                                                        }
                                                        draft = draft.copy(items = updated, manualTotalOverridePaise = null)
                                                    }
                                                )
                                                if (stripSize != null) {
                                                    QuickChip(
                                                        label = "+1 strip ($stripSize)",
                                                        selected = false,
                                                        onClick = {
                                                            val updated = draft.items.map {
                                                                if (it.key == item.key) it.copy(qtyUnits = it.qtyUnits + stripSize) else it
                                                            }
                                                            draft = draft.copy(items = updated, manualTotalOverridePaise = null)
                                                        }
                                                    )
                                                }
                                                listOf("1-0-1", "1-0-0", "0-0-1", "1-1-1", "SOS").forEach { dose ->
                                                    val active = item.dosageNote == dose
                                                    QuickChip(
                                                        label = dose,
                                                        selected = active,
                                                        onClick = {
                                                            val updated = draft.items.map {
                                                                if (it.key == item.key) it.copy(dosageNote = if (active) null else dose) else it
                                                            }
                                                            draft = draft.copy(items = updated)
                                                        }
                                                    )
                                                }
                                            }
                                        }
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
                                errorMessage = null
                                val parsed = CurrencyFormatter.parseRupeesToPaise(input)
                                if (parsed != null) {
                                    amountError = null
                                    draft = draft.copy(manualTotalOverridePaise = if (input.isBlank() && draft.items.isEmpty()) null else parsed)
                                } else {
                                    amountError = "Enter a valid amount."
                                }
                            },
                            label = { Text("Total Bill (₹)") },
                            isError = amountError != null,
                            supportingText = amountError?.let { msg -> { Text(msg) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = AMedControlShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AMedColors.PrimaryTeal,
                                unfocusedBorderColor = AMedColors.Border
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (draft.manualTotalOverridePaise != null && draft.items.isNotEmpty() && draft.manualTotalOverridePaise != itemsTotalPaise) {
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusBanner(
                                message = "Items subtotal: ${CurrencyFormatter.formatPaise(itemsTotalPaise)} (manual total active)",
                                tone = BannerTone.INFO,
                                actionLabel = "Reset",
                                onActionClick = {
                                    amountError = null
                                    draft = draft.copy(manualTotalOverridePaise = null)
                                }
                            )
                        }

                        if (isFreeSingleMode) {
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusBanner(
                                message = "Net Payable: ₹0 (Free visit)",
                                tone = BannerTone.INFO
                            )
                        } else if (draft.discountPaise > 0L) {
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusBanner(
                                message = "Net Payable: ${CurrencyFormatter.formatPaise(netPayablePaise)} (after ${CurrencyFormatter.formatPaise(draft.discountPaise)} discount)",
                                tone = BannerTone.INFO
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(50L, 100L, 150L, 200L, 300L, 500L).forEach { rupee ->
                                val paise = rupee * 100L
                                val isPresetSelected = !isFreeSingleMode && effectiveTotalPaise == paise
                                QuickChip(
                                    label = "₹$rupee",
                                    selected = isPresetSelected,
                                    onClick = {
                                        amountError = null
                                        if (isPresetSelected) {
                                            // Toggle OFF: revert to item subtotal (or clear if no items).
                                            draft = draft.copy(manualTotalOverridePaise = null)
                                            if (draft.items.isEmpty()) amountText = ""
                                        } else {
                                            amountText = rupee.toString()
                                            draft = draft.copy(
                                                manualTotalOverridePaise = paise,
                                                paymentMode = if (draft.paymentMode == PaymentModes.MUFT) PaymentModes.CASH else draft.paymentMode
                                            )
                                        }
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
                                PaymentModes.UDHAAR to "Due",
                                PaymentModes.MUFT to "Free"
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
                        onDraftChange = { updated -> draft = updated },
                        onInputErrorChange = { err -> moreOptionsError = err },
                        forceExpandSignal = forceExpandMoreOptionsSignal,
                        photoBusy = photoBusy,
                        photoFeedback = photoFeedback,
                        onClearPhotoFeedback = { photoFeedback = null },
                        onPickCamera = {
                            val pair = PhotoCompressor.createTempCameraUri(context)
                            if (pair != null) {
                                pendingCameraUriStr = pair.first.toString()
                                pendingCameraFilePath = pair.second.absolutePath
                                runCatching { cameraLauncher.launch(pair.first) }
                                    .onFailure {
                                        pendingCameraUriStr = null
                                        pendingCameraFilePath = null
                                        photoFeedback = "Unable to open camera."
                                    }
                            } else {
                                photoFeedback = "Unable to create temporary photo file."
                            }
                        },
                        onPickGallery = {
                            runCatching {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }.onFailure {
                                runCatching { legacyGalleryLauncher.launch("image/*") }
                                    .onFailure { photoFeedback = "Unable to open gallery." }
                            }
                        }
                    )
                }
            }

            // Sticky error strip + thumb-friendly Save Bar (always visible regardless of scroll position)
            val saveButtonLabel = when {
                isSaving -> "Saving..."
                isFreeSingleMode -> "Save Free"
                netPayablePaise > 0L -> "Save ${CurrencyFormatter.formatPaise(netPayablePaise)}"
                else -> "Save"
            }

            fun validateAndSubmit(shareAfterSave: Boolean) {
                // 1. Patient name missing -> scroll to top & focus Patient Name
                if (draft.selectedPatientId == null && draft.patientName.trim().isEmpty()) {
                    val msg = "Enter patient name."
                    nameError = msg
                    errorMessage = msg
                    scope.launch {
                        listState.animateScrollToItem(0)
                        runCatching { patientNameFocus.requestFocus() }
                    }
                    return
                }
                // 2. Malformed Total input -> scroll to Payment card (index 3)
                if (amountError != null) {
                    errorMessage = amountError
                    scope.launch { listState.animateScrollToItem(3) }
                    return
                }
                // 3. Non-free Rs.0 bill -> highlight Total & scroll to Payment card (index 3)
                if (effectiveTotalPaise == 0L && !isFreeSingleMode) {
                    val msg = if (draft.isSplitMode) {
                        "Enter bill amount (or turn off Split and select Free)."
                    } else {
                        "Enter bill amount (or select Free)."
                    }
                    amountError = msg
                    errorMessage = msg
                    scope.launch { listState.animateScrollToItem(3) }
                    return
                }
                // 4. Discount > total or Split mismatch/error -> auto-expand More Options & scroll (index 4)
                if (moreOptionsError != null || draft.discountPaise > effectiveTotalPaise) {
                    errorMessage = moreOptionsError ?: "Discount cannot exceed total bill."
                    forceExpandMoreOptionsSignal++
                    scope.launch { listState.animateScrollToItem(4) }
                    return
                }
                if (draft.isSplitMode) {
                    val net = effectiveTotalPaise - draft.discountPaise
                    if (draft.splitCashPaise + draft.splitUpiPaise + draft.splitUdhaarPaise != net) {
                        val diff = net - (draft.splitCashPaise + draft.splitUpiPaise + draft.splitUdhaarPaise)
                        val hint = if (diff > 0L) {
                            "${CurrencyFormatter.formatPaise(diff)} remaining"
                        } else {
                            "${CurrencyFormatter.formatPaise(-diff)} over total"
                        }
                        errorMessage = "Split mismatch: $hint."
                        forceExpandMoreOptionsSignal++
                        scope.launch { listState.animateScrollToItem(4) }
                        return
                    }
                }

                // 5. Duplicate patient check (exact same Name + Phone when not linked from dropdown)
                if (draft.selectedPatientId == null && draft.patientPhone.isNotBlank()) {
                    val cleanName = draft.patientName.trim()
                    val cleanPhone = draft.patientPhone.trim()
                    val match = patients.firstOrNull { p ->
                        p.name.trim().equals(cleanName, ignoreCase = true) &&
                            p.phone?.trim() == cleanPhone
                    }
                    if (match != null) {
                        duplicateMatchPending = match to shareAfterSave
                        return
                    }
                }

                errorMessage = null
                shouldFlushDraft = false
                onSaveVisit(draft, shareAfterSave) { err ->
                    shouldFlushDraft = true
                    errorMessage = err
                }
            }

            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)
            if (errorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AMedColors.AlertRedSoft)
                        .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_alert_circle),
                        contentDescription = null,
                        tint = AMedColors.AlertRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = errorMessage.orEmpty(),
                        style = AMedTextStyles.Label.copy(
                            color = AMedColors.AlertRed,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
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
                    onClick = { validateAndSubmit(shareAfterSave = true) },
                    modifier = Modifier.weight(1f)
                )
                PrimaryFlatButton(
                    text = saveButtonLabel,
                    iconRes = R.drawable.ic_lucide_check_circle_2,
                    enabled = !isSaving,
                    onClick = { validateAndSubmit(shareAfterSave = false) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showClearConfirm) {
        AMedConfirmDialog(
            title = "Clear Bill Draft?",
            message = "All entered patient details, medicines, and amount on this form will be cleared.",
            confirmLabel = "Clear",
            onConfirm = {
                showClearConfirm = false
                performClearAll()
            },
            onDismiss = { showClearConfirm = false }
        )
    }

    duplicateMatchPending?.let { (existing, shareAfterSave) ->
        AMedConfirmDialog(
            title = "Patient Already Exists",
            message = "${existing.name} (${existing.phone.orEmpty()}) is already saved. Use existing profile to keep history together, or create a new record?",
            confirmLabel = "Use Existing",
            cancelLabel = "Create New",
            iconRes = R.drawable.ic_lucide_users,
            isDestructive = false,
            onConfirm = {
                duplicateMatchPending = null
                val linked = draft.copy(
                    selectedPatientId = existing.id,
                    patientName = existing.name,
                    patientPhone = existing.phone.orEmpty()
                )
                draft = linked
                errorMessage = null
                shouldFlushDraft = false
                onSaveVisit(linked, shareAfterSave) { err ->
                    shouldFlushDraft = true
                    errorMessage = err
                }
            },
            onDismiss = {
                duplicateMatchPending = null
                errorMessage = null
                shouldFlushDraft = false
                onSaveVisit(draft, shareAfterSave) { err ->
                    shouldFlushDraft = true
                    errorMessage = err
                }
            }
        )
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
