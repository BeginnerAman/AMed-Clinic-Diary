package com.amed.clinic.ui.aaj

import android.app.DatePickerDialog
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.media.PhotoCompressor
import com.amed.clinic.data.repository.VisitDraftPayload
import com.amed.clinic.domain.billing.PaymentValidationResult
import com.amed.clinic.domain.billing.SplitPaymentValidator
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/**
 * Layer 2 expandable "Aur Options" drawer (collapsed by default so Layer 1 stays ultra-clean):
 * - Split payment (Cash + UPI + Udhaar + Chhoot/Discount)
 * - Back-dated visit date
 * - Compressed bill / wholesaler photo attachment (~150-300 KB)
 */
@Composable
fun AurOptionsDrawer(
    draft: VisitDraftPayload,
    effectiveTotalPaise: Long,
    onDraftChange: (VisitDraftPayload) -> Unit,
    onInputErrorChange: (String?) -> Unit = {},
    forceExpandSignal: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { DateFormatters.todayEpochDay() }

    val hasActiveExtra = draft.isSplitMode ||
        draft.discountPaise > 0L ||
        (draft.visitDateEpochDay != null && draft.visitDateEpochDay != today) ||
        !draft.billPhotoPath.isNullOrBlank()

    var expanded by remember { mutableStateOf(hasActiveExtra) }
    LaunchedEffect(forceExpandSignal) {
        if (forceExpandSignal > 0) {
            expanded = true
        }
    }
    var photoBusy by remember { mutableStateOf(false) }
    var photoFeedback by remember { mutableStateOf<String?>(null) }
    var thumbnail by remember { mutableStateOf<Bitmap?>(null) }
    var photoSizeKb by remember { mutableStateOf<Long?>(null) }
    var pendingCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(draft.billPhotoPath) {
        val path = draft.billPhotoPath
        if (path.isNullOrBlank()) {
            thumbnail = null
            photoSizeKb = null
        } else {
            withContext(Dispatchers.IO) {
                thumbnail = PhotoCompressor.loadThumbnailBitmap(path)
                val f = File(path)
                photoSizeKb = if (f.exists()) (f.length() / 1024L).coerceAtLeast(1L) else null
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoBusy = true
            photoFeedback = null
            scope.launch {
                when (val res = PhotoCompressor.compressFromUri(context, uri, "bill")) {
                    is AppResult.Success -> {
                        val oldPath = draft.billPhotoPath
                        if (!oldPath.isNullOrBlank() && oldPath != res.data.absolutePath) {
                            PhotoCompressor.deletePhotoQuietly(oldPath)
                        }
                        onDraftChange(draft.copy(billPhotoPath = res.data.absolutePath))
                        photoFeedback = "Photo saved (${(res.data.sizeBytes / 1024L).coerceAtLeast(1L)} KB)"
                    }
                    is AppResult.Error -> photoFeedback = res.message
                }
                photoBusy = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        val tmpFile = pendingCameraFile
        if (success && uri != null) {
            photoBusy = true
            photoFeedback = null
            scope.launch {
                when (val res = PhotoCompressor.compressFromUri(context, uri, "bill")) {
                    is AppResult.Success -> {
                        val oldPath = draft.billPhotoPath
                        if (!oldPath.isNullOrBlank() && oldPath != res.data.absolutePath) {
                            PhotoCompressor.deletePhotoQuietly(oldPath)
                        }
                        onDraftChange(draft.copy(billPhotoPath = res.data.absolutePath))
                        photoFeedback = "Photo saved (${(res.data.sizeBytes / 1024L).coerceAtLeast(1L)} KB)"
                    }
                    is AppResult.Error -> photoFeedback = res.message
                }
                runCatching { tmpFile?.delete() }
                photoBusy = false
            }
        } else {
            runCatching { tmpFile?.delete() }
        }
    }

    var discountText by remember { mutableStateOf(formatInputPaise(draft.discountPaise)) }
    var cashText by remember { mutableStateOf(formatInputPaise(draft.splitCashPaise)) }
    var upiText by remember { mutableStateOf(formatInputPaise(draft.splitUpiPaise)) }
    var udhaarText by remember { mutableStateOf(formatInputPaise(draft.splitUdhaarPaise)) }
    var splitInputError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(splitInputError) {
        onInputErrorChange(splitInputError)
    }

    // Sync local text fields only when state changes externally (Clear / Fill Rest / preset),
    // never overwriting active decimal typing like "50." or "50.0".
    LaunchedEffect(draft.isSplitMode) {
        if (!draft.isSplitMode && splitInputError != null && CurrencyFormatter.parseRupeesToPaise(discountText) != null) {
            splitInputError = null
        }
    }

    LaunchedEffect(draft.discountPaise) {
        if (CurrencyFormatter.parseRupeesToPaise(discountText) != draft.discountPaise) {
            discountText = formatInputPaise(draft.discountPaise)
        }
    }
    LaunchedEffect(draft.splitCashPaise) {
        if (CurrencyFormatter.parseRupeesToPaise(cashText) != draft.splitCashPaise) {
            cashText = formatInputPaise(draft.splitCashPaise)
        }
    }
    LaunchedEffect(draft.splitUpiPaise) {
        if (CurrencyFormatter.parseRupeesToPaise(upiText) != draft.splitUpiPaise) {
            upiText = formatInputPaise(draft.splitUpiPaise)
        }
    }
    LaunchedEffect(draft.splitUdhaarPaise) {
        if (CurrencyFormatter.parseRupeesToPaise(udhaarText) != draft.splitUdhaarPaise) {
            udhaarText = formatInputPaise(draft.splitUdhaarPaise)
        }
    }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AMedColors.PrimaryTeal,
        unfocusedBorderColor = AMedColors.Border
    )

    BentoCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AMedControlShape)
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_lucide_sliders_horizontal),
                contentDescription = null,
                tint = AMedColors.PrimaryTealDark,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "More Options",
                style = AMedTextStyles.SectionTitle,
                modifier = Modifier.weight(1f)
            )
            if (hasActiveExtra && !expanded) {
                Text(
                    text = "Active",
                    style = AMedTextStyles.Caption.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                painter = painterResource(id = if (expanded) R.drawable.ic_lucide_chevron_up else R.drawable.ic_lucide_chevron_down),
                contentDescription = null,
                tint = AMedColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)
            Spacer(modifier = Modifier.height(10.dp))

            // 1. Discount
            OutlinedTextField(
                value = discountText,
                onValueChange = { input ->
                    discountText = input
                    val parsed = CurrencyFormatter.parseRupeesToPaise(input)
                    if (parsed != null) {
                        splitInputError = null
                        onDraftChange(draft.copy(discountPaise = parsed))
                    } else {
                        splitInputError = "Enter a valid discount amount."
                    }
                },
                label = { Text("Discount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = AMedControlShape,
                colors = colors,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Split Payment Toggle & Fields
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Split Payment", style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium))
                    Text("Combine Cash, UPI, and Due in one bill", style = AMedTextStyles.Caption)
                }
                Switch(
                    checked = draft.isSplitMode,
                    onCheckedChange = { on ->
                        onDraftChange(draft.copy(isSplitMode = on))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = androidx.compose.ui.graphics.Color.White,
                        checkedTrackColor = AMedColors.PrimaryTeal
                    )
                )
            }

            if (draft.isSplitMode) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cashText,
                        onValueChange = { input ->
                            cashText = input
                            val p = CurrencyFormatter.parseRupeesToPaise(input)
                            if (p != null) {
                                splitInputError = null
                                onDraftChange(draft.copy(splitCashPaise = p))
                            } else {
                                splitInputError = "Enter a valid Cash amount."
                            }
                        },
                        label = { Text("Cash") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = AMedControlShape,
                        colors = colors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = upiText,
                        onValueChange = { input ->
                            upiText = input
                            val p = CurrencyFormatter.parseRupeesToPaise(input)
                            if (p != null) {
                                splitInputError = null
                                onDraftChange(draft.copy(splitUpiPaise = p))
                            } else {
                                splitInputError = "Enter a valid UPI amount."
                            }
                        },
                        label = { Text("UPI") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = AMedControlShape,
                        colors = colors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = udhaarText,
                        onValueChange = { input ->
                            udhaarText = input
                            val p = CurrencyFormatter.parseRupeesToPaise(input)
                            if (p != null) {
                                splitInputError = null
                                onDraftChange(draft.copy(splitUdhaarPaise = p))
                            } else {
                                splitInputError = "Enter a valid Due amount."
                            }
                        },
                        label = { Text("Due") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = AMedControlShape,
                        colors = colors,
                        modifier = Modifier.weight(1f)
                    )
                }
                val netTarget = (effectiveTotalPaise - draft.discountPaise).coerceAtLeast(0L)
                val remaining = netTarget - (draft.splitCashPaise + draft.splitUpiPaise + draft.splitUdhaarPaise)
                if (remaining > 0L) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Rest ${CurrencyFormatter.formatPaise(remaining)} ->",
                            style = AMedTextStyles.Caption.copy(color = AMedColors.TextMuted)
                        )
                        QuickChip(
                            label = "Cash",
                            selected = false,
                            onClick = {
                                splitInputError = null
                                onDraftChange(draft.copy(splitCashPaise = draft.splitCashPaise + remaining))
                            }
                        )
                        QuickChip(
                            label = "UPI",
                            selected = false,
                            onClick = {
                                splitInputError = null
                                onDraftChange(draft.copy(splitUpiPaise = draft.splitUpiPaise + remaining))
                            }
                        )
                        QuickChip(
                            label = "Due",
                            selected = false,
                            onClick = {
                                splitInputError = null
                                onDraftChange(draft.copy(splitUdhaarPaise = draft.splitUdhaarPaise + remaining))
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                val activeErr = splitInputError
                if (activeErr != null) {
                    StatusBanner(activeErr, BannerTone.ERROR)
                } else {
                    val check = SplitPaymentValidator.validateSplit(
                        totalAmountPaise = effectiveTotalPaise,
                        discountPaise = draft.discountPaise,
                        cashPaise = draft.splitCashPaise,
                        upiPaise = draft.splitUpiPaise,
                        udhaarPaise = draft.splitUdhaarPaise
                    )
                    when (check) {
                        is PaymentValidationResult.Valid -> StatusBanner("Split balanced (${CurrencyFormatter.formatPaise(check.breakdown.netAmountPaise)})", BannerTone.SUCCESS)
                        is PaymentValidationResult.Invalid -> StatusBanner(check.message, BannerTone.WARNING)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)
            Spacer(modifier = Modifier.height(10.dp))

            // 3. Back-dated Visit Date
            val selectedDay = draft.visitDateEpochDay ?: today
            Text("Visit Date", style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium))
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickChip(
                    label = "Today",
                    selected = selectedDay == today,
                    onClick = { onDraftChange(draft.copy(visitDateEpochDay = today)) }
                )
                QuickChip(
                    label = "Yesterday",
                    selected = selectedDay == today - 1L,
                    onClick = { onDraftChange(draft.copy(visitDateEpochDay = today - 1L)) }
                )
                OutlinedFlatButton(
                    text = DateFormatters.formatShortEpochDay(selectedDay),
                    iconRes = R.drawable.ic_lucide_calendar,
                    onClick = {
                        val ld = LocalDate.ofEpochDay(selectedDay)
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                val picked = LocalDate.of(y, m + 1, d).toEpochDay()
                                onDraftChange(draft.copy(visitDateEpochDay = picked))
                            },
                            ld.year,
                            ld.monthValue - 1,
                            ld.dayOfMonth
                        ).apply {
                            datePicker.maxDate = System.currentTimeMillis()
                        }.show()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)
            Spacer(modifier = Modifier.height(10.dp))

            // 4. Bill Photo Attachment (~150-300 KB compressed)
            Text("Attach Bill Photo (Optional)", style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium))
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedFlatButton(
                    text = if (photoBusy) "..." else "Camera",
                    iconRes = R.drawable.ic_lucide_camera,
                    enabled = !photoBusy,
                    onClick = {
                        val pair = PhotoCompressor.createTempCameraUri(context)
                        if (pair != null) {
                            pendingCameraUri = pair.first
                            pendingCameraFile = pair.second
                            runCatching { cameraLauncher.launch(pair.first) }
                                .onFailure { photoFeedback = "Unable to open camera." }
                        } else {
                            photoFeedback = "Unable to create temporary photo file."
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                OutlinedFlatButton(
                    text = if (photoBusy) "..." else "Gallery",
                    iconRes = R.drawable.ic_lucide_image,
                    enabled = !photoBusy,
                    onClick = {
                        runCatching {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }.onFailure { photoFeedback = "Unable to open gallery." }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (photoFeedback != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(photoFeedback.orEmpty(), style = AMedTextStyles.Caption.copy(color = AMedColors.PrimaryTealDark))
            }

            val bmp = thumbnail
            if (bmp != null && !draft.billPhotoPath.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AMedCardShape)
                        .background(AMedColors.Background)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Bill Photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(AMedControlShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Photo Attached", style = AMedTextStyles.Label.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            photoSizeKb?.let { "Size: ~$it KB" } ?: "Compressed JPEG",
                            style = AMedTextStyles.Caption
                        )
                    }
                    Text(
                        text = "Remove",
                        style = AMedTextStyles.Label.copy(color = AMedColors.AlertRed, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .clip(AMedControlShape)
                            .clickable {
                                PhotoCompressor.deletePhotoQuietly(draft.billPhotoPath)
                                onDraftChange(draft.copy(billPhotoPath = null))
                                photoFeedback = null
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

private fun formatInputPaise(paise: Long): String {
    return if (paise == 0L) "" else CurrencyFormatter.formatPaise(paise, includeSymbol = false).replace(",", "")
}
