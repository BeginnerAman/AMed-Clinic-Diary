package com.amed.clinic.ui.hisab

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.amed.clinic.data.repository.AccountRepository
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.AppResult
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.ui.aaj.QuickChip
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BannerTone
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EmptyStateCard
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.StatusBanner
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch

private val EXPENSE_CATEGORIES = listOf("Chai / Nashta", "Spirit / Saafai", "Bijli / Rent", "Staff Advance", "Anya")

@Composable
fun ExpenseSheet(
    accountRepo: AccountRepository,
    canWrite: Boolean,
    actorRole: String,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val today = remember { DateFormatters.todayEpochDay() }
    var rangeMode by remember { mutableStateOf(0) } // 0=Aaj, 1=7 Din, 2=Mahina
    val startDay = when (rangeMode) {
        0 -> today
        1 -> today - 6L
        else -> today - 29L
    }

    val expenses by remember(startDay, today) {
        accountRepo.observeExpensesForPeriod(startDay, today)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val totalPaise by remember(startDay, today) {
        accountRepo.observeExpenseTotalForPeriod(startDay, today)
    }.collectAsStateWithLifecycle(initialValue = 0L)

    var showAddDialog by remember { mutableStateOf(false) }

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
                Text("Daily Kharcha Log", style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickChip("Aaj", rangeMode == 0, { rangeMode = 0 }, Modifier.weight(1f))
                    QuickChip("7 Din", rangeMode == 1, { rangeMode = 1 }, Modifier.weight(1f))
                    QuickChip("30 Din", rangeMode == 2, { rangeMode = 2 }, Modifier.weight(1f))
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = AMedSpacing.ScreenHorizontal, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "total") {
                        BentoCard(
                            containerColor = AMedColors.WarningAmberSoft,
                            borderColor = AMedColors.WarningAmber.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Kul Kharcha", style = AMedTextStyles.Label.copy(color = AMedColors.WarningAmber))
                            Spacer(modifier = Modifier.height(4.dp))
                            AmountText(
                                text = CurrencyFormatter.formatPaise(totalPaise),
                                color = AMedColors.WarningAmber,
                                style = AMedTextStyles.HeroKpi
                            )
                        }
                    }

                    if (expenses.isEmpty()) {
                        item(key = "empty") {
                            EmptyStateCard(
                                iconRes = R.drawable.ic_lucide_minus_circle,
                                title = "Koi kharcha nahi likha",
                                subtitle = "Chai, spirit, bijli ya advance likhne ke liye neeche button dabayein."
                            )
                        }
                    } else {
                        items(items = expenses, key = { it.id }) { exp ->
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(exp.description, style = AMedTextStyles.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${exp.category} - ${DateFormatters.formatShortEpochDay(exp.expenseDate)} (${exp.paymentMode})",
                                            style = AMedTextStyles.Caption
                                        )
                                    }
                                    AmountText(text = "-${CurrencyFormatter.formatPaise(exp.amountPaise)}", color = AMedColors.AlertRed)
                                    if (canWrite && actorRole == ActorRoles.OWNER) {
                                        IconButton(onClick = { scope.launch { accountRepo.softDeleteExpense(exp.id, actorRole) } }) {
                                            Icon(painter = painterResource(id = R.drawable.ic_lucide_trash_2), contentDescription = "Delete", tint = AMedColors.TextMuted, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Column(modifier = Modifier.padding(AMedSpacing.ScreenHorizontal)) {
                    PrimaryFlatButton(
                        text = "- Kharcha Likhein",
                        iconRes = R.drawable.ic_lucide_minus_circle,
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
        var category by remember { mutableStateOf(EXPENSE_CATEGORIES.first()) }
        var desc by remember { mutableStateOf("") }
        var amtText by remember { mutableStateOf("") }
        var mode by remember { mutableStateOf(PaymentModes.CASH) }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = AMedColors.SurfaceCard,
            shape = AMedCardShape,
            title = { Text("- Kharcha Likhein", style = AMedTextStyles.ScreenTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EXPENSE_CATEGORIES.forEach { cat ->
                            QuickChip(cat, category == cat, { category = cat })
                        }
                    }
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { amtText = it; err = null },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = AMedControlShape,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AMedColors.PrimaryTeal, unfocusedBorderColor = AMedColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(20L, 50L, 100L, 500L).forEach { r ->
                            QuickChip("₹$r", CurrencyFormatter.parseRupeesToPaise(amtText) == r * 100L, { amtText = r.toString() }, Modifier.weight(1f))
                        }
                    }
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Vivran (Optional)") },
                        singleLine = true,
                        shape = AMedControlShape,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AMedColors.PrimaryTeal, unfocusedBorderColor = AMedColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickChip("Cash", mode == PaymentModes.CASH, { mode = PaymentModes.CASH }, Modifier.weight(1f))
                        QuickChip("UPI", mode == PaymentModes.UPI, { mode = PaymentModes.UPI }, Modifier.weight(1f))
                    }
                    if (err != null) StatusBanner(err.orEmpty(), BannerTone.ERROR)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Radd Karein", style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amtText)
                    if (paise == null || paise <= 0L) {
                        err = "Sahi amount dalein."
                        return@TextButton
                    }
                    scope.launch {
                        when (val res = accountRepo.addExpense(category, desc, paise, mode, today, actorRole)) {
                            is AppResult.Success -> showAddDialog = false
                            is AppResult.Error -> err = res.message
                        }
                    }
                }) {
                    Text("Save", style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark, fontWeight = FontWeight.SemiBold))
                }
            }
        )
    }
}
