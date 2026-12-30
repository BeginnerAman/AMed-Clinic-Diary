package com.amed.clinic.ui.hisab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.media.PhotoCompressor
import com.amed.clinic.data.local.db.entities.WholesalerEntity
import com.amed.clinic.data.repository.AccountRepository
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.ui.aaj.QuickChip
import com.amed.clinic.ui.components.AMedFormDialog
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EmptyStateCard
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch

@Composable
fun WholesalerSheet(
    accountRepo: AccountRepository,
    canWrite: Boolean,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val wholesalers by accountRepo.observeWholesalers().collectAsStateWithLifecycle(initialValue = emptyList())
    val totalDue by accountRepo.observeTotalWholesalerOutstanding().collectAsStateWithLifecycle(initialValue = 0L)

    var showAddDialog by remember { mutableStateOf(false) }
    var selectedWholesaler by remember { mutableStateOf<WholesalerEntity?>(null) }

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
                Text("Suppliers / Distributors", style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(AMedSpacing.ScreenHorizontal),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "tot") {
                        BentoCard(
                            containerColor = if (totalDue > 0L) AMedColors.AlertRedSoft else AMedColors.PaidGreenSoft,
                            borderColor = (if (totalDue > 0L) AMedColors.AlertRed else AMedColors.PaidGreen).copy(alpha = 0.25f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Total Payable", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted))
                            Spacer(modifier = Modifier.height(4.dp))
                            AmountText(
                                text = CurrencyFormatter.formatPaise(totalDue),
                                color = if (totalDue > 0L) AMedColors.AlertRed else AMedColors.PaidGreen,
                                style = AMedTextStyles.HeroKpi
                            )
                        }
                    }

                    if (wholesalers.isEmpty()) {
                        item(key = "empty") {
                            EmptyStateCard(
                                iconRes = R.drawable.ic_lucide_truck,
                                title = "No suppliers yet",
                                subtitle = "Add your medicine distributors and agencies."
                            )
                        }
                    } else {
                        items(items = wholesalers, key = { it.id }) { w ->
                            var balance by remember(w.id) { mutableStateOf(0L) }
                            LaunchedEffect(w.id, totalDue) {
                                balance = accountRepo.getWholesalerBalance(w.id)
                            }
                            BentoCard(modifier = Modifier.fillMaxWidth(), onClick = { selectedWholesaler = w }) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(w.name, style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val sub = listOfNotNull(w.phone, w.addressNote).joinToString(" - ")
                                        if (sub.isNotBlank()) Text(sub, style = AMedTextStyles.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    AmountText(
                                        text = if (balance > 0L) CurrencyFormatter.formatPaise(balance) else "Paid",
                                        color = if (balance > 0L) AMedColors.AlertRed else AMedColors.PaidGreen
                                    )
                                }
                            }
                        }
                    }
                }

                Column(modifier = Modifier.padding(AMedSpacing.ScreenHorizontal)) {
                    PrimaryFlatButton(
                        text = "Add Supplier",
                        iconRes = R.drawable.ic_lucide_truck,
                        enabled = canWrite,
                        onClick = { showAddDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }

        AMedFormDialog(
            title = "Add Supplier",
            subtitle = "Track wholesaler & agency dues",
            iconRes = R.drawable.ic_lucide_truck,
            onDismiss = { showAddDialog = false },
            footer = {
                PrimaryFlatButton(
                    text = "Save Supplier",
                    iconRes = R.drawable.ic_lucide_check_circle_2,
                    onClick = {
                        scope.launch {
                            when (val res = accountRepo.saveWholesaler(name, phone, note)) {
                                is AppResult.Success -> showAddDialog = false
                                is AppResult.Error -> err = res.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        ) {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AMedColors.PrimaryTeal,
                unfocusedBorderColor = AMedColors.Border
            )
            OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text("Agency Name") }, singleLine = true, shape = AMedControlShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() }.take(10) }, label = { Text("Phone (Opt.)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, shape = AMedControlShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("City / Note (Opt.)") }, singleLine = true, shape = AMedControlShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            if (err != null) StatusBanner(err.orEmpty(), BannerTone.ERROR)
        }
    }

    selectedWholesaler?.let { w ->
        WholesalerDetailDialog(
            wholesaler = w,
            accountRepo = accountRepo,
            canWrite = canWrite,
            onDismiss = { selectedWholesaler = null }
        )
    }
}

@Composable
private fun WholesalerDetailDialog(
    wholesaler: WholesalerEntity,
    accountRepo: AccountRepository,
    canWrite: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val passbook by remember(wholesaler.id) {
        accountRepo.observeWholesalerPassbook(wholesaler.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val liveBalance = passbook.firstOrNull()?.balanceAfterPaise ?: 0L

    var entryDialogMode by remember { mutableStateOf<Boolean?>(null) } // false=Bill Due, true=Payment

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
                IconButton(onClick = onDismiss) { Icon(painter = painterResource(id = R.drawable.ic_lucide_x), contentDescription = "Close") }
                Text(wholesaler.name, style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(AMedSpacing.ScreenHorizontal),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "hdr") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Balance Payable", style = AMedTextStyles.Caption)
                        AmountText(
                            text = if (liveBalance > 0L) CurrencyFormatter.formatPaise(liveBalance) else "Paid",
                            color = if (liveBalance > 0L) AMedColors.AlertRed else AMedColors.PaidGreen,
                            style = AMedTextStyles.HeroKpi
                        )
                    }
                }
                item(key = "btns") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedFlatButton(
                            text = "Bill Due",
                            enabled = canWrite,
                            borderColor = AMedColors.AlertRed.copy(alpha = 0.5f),
                            contentColor = AMedColors.AlertRed,
                            onClick = { entryDialogMode = false },
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryFlatButton(
                            text = "Record Payment",
                            enabled = canWrite,
                            onClick = { entryDialogMode = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (passbook.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateCard(iconRes = R.drawable.ic_lucide_wallet, title = "No entries yet", subtitle = "Supplier bills and payments will appear here.")
                    }
                } else {
                    items(items = passbook, key = { it.id }) { row ->
                        val isPaid = row.deltaPaise < 0L
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.note ?: row.entryType, style = AMedTextStyles.Body.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val meta = listOfNotNull(
                                        DateFormatters.formatEpochDay(row.entryDate),
                                        row.billRef?.let { "Bill: $it" },
                                        if (!row.billPhotoPath.isNullOrBlank()) "Photo attached" else null
                                    ).joinToString(" - ")
                                    Text(meta, style = AMedTextStyles.Caption)
                                }
                                AmountText(
                                    text = "${if (isPaid) "-" else "+"}${CurrencyFormatter.formatPaise(kotlin.math.abs(row.deltaPaise))}",
                                    color = if (isPaid) AMedColors.PaidGreen else AMedColors.AlertRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    entryDialogMode?.let { isPayment ->
        var amtText by remember { mutableStateOf("") }
        var billRef by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var payMode by remember { mutableStateOf(PaymentModes.CASH) }
        var photoPath by remember { mutableStateOf<String?>(null) }
        var err by remember { mutableStateOf<String?>(null) }

        val legacyGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                scope.launch {
                    when (val res = PhotoCompressor.compressFromUri(context, uri, "wholesaler")) {
                        is AppResult.Success -> photoPath = res.data.absolutePath
                        is AppResult.Error -> err = res.message
                    }
                }
            }
        }
        val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                scope.launch {
                    when (val res = PhotoCompressor.compressFromUri(context, uri, "wholesaler")) {
                        is AppResult.Success -> photoPath = res.data.absolutePath
                        is AppResult.Error -> err = res.message
                    }
                }
            }
        }

        AMedFormDialog(
            title = if (isPayment) "Record Payment" else "Add Bill Due",
            subtitle = wholesaler.name,
            iconRes = if (isPayment) R.drawable.ic_lucide_wallet else R.drawable.ic_lucide_truck,
            iconBgColor = if (isPayment) AMedColors.PaidGreenSoft else AMedColors.AlertRedSoft,
            iconTint = if (isPayment) AMedColors.PaidGreen else AMedColors.AlertRed,
            onDismiss = { entryDialogMode = null },
            footer = {
                PrimaryFlatButton(
                    text = if (isPayment) "Save Payment" else "Save Bill Due",
                    iconRes = R.drawable.ic_lucide_check_circle_2,
                    onClick = {
                        val paise = CurrencyFormatter.parseRupeesToPaise(amtText)
                        if (paise == null || paise <= 0L) {
                            err = "Enter a valid amount."
                            return@PrimaryFlatButton
                        }
                        scope.launch {
                            when (val res = accountRepo.recordWholesalerLedgerEntry(wholesaler.id, paise, isPayment, payMode, billRef, photoPath, note)) {
                                is AppResult.Success -> entryDialogMode = null
                                is AppResult.Error -> err = res.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        ) {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AMedColors.PrimaryTeal,
                unfocusedBorderColor = AMedColors.Border
            )
            OutlinedTextField(
                value = amtText,
                onValueChange = { amtText = it; err = null },
                label = { Text("Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = AMedControlShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            if (isPayment) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickChip("Cash", payMode == PaymentModes.CASH, { payMode = PaymentModes.CASH }, Modifier.weight(1f))
                    QuickChip("UPI", payMode == PaymentModes.UPI, { payMode = PaymentModes.UPI }, Modifier.weight(1f))
                }
            } else {
                OutlinedTextField(value = billRef, onValueChange = { billRef = it }, label = { Text("Bill No. (Opt.)") }, singleLine = true, shape = AMedControlShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                OutlinedFlatButton(
                    text = if (photoPath != null) "Bill Photo Attached" else "Attach Bill Photo",
                    iconRes = R.drawable.ic_lucide_image,
                    onClick = {
                        runCatching {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }.onFailure {
                            runCatching { legacyGalleryLauncher.launch("image/*") }
                                .onFailure { err = "Unable to open gallery." }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (Opt.)") }, singleLine = true, shape = AMedControlShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            if (err != null) StatusBanner(err.orEmpty(), BannerTone.ERROR)
        }
    }
}
