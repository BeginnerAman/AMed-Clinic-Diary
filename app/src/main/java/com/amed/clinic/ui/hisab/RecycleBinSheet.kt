package com.amed.clinic.ui.hisab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.R
import com.amed.clinic.core.format.CurrencyFormatter
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.data.repository.MaintenanceRepository
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EmptyStateCard
import com.amed.clinic.ui.components.OutlinedFlatButton
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles
import kotlinx.coroutines.launch

@Composable
fun RecycleBinSheet(
    maintenanceRepo: MaintenanceRepository,
    actorRole: String,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val deletedPatients by maintenanceRepo.observeDeletedPatients().collectAsStateWithLifecycle(initialValue = emptyList())
    val deletedMeds by maintenanceRepo.observeDeletedMedicines().collectAsStateWithLifecycle(initialValue = emptyList())
    val deletedVisits by maintenanceRepo.observeDeletedVisits().collectAsStateWithLifecycle(initialValue = emptyList())
    val deletedExpenses by maintenanceRepo.observeDeletedExpenses().collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(Unit) {
        maintenanceRepo.purgeExpiredRecycleBin()
    }

    val isEmpty = deletedPatients.isEmpty() && deletedMeds.isEmpty() && deletedVisits.isEmpty() && deletedExpenses.isEmpty()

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
                Text("Recycle Bin (30 Din)", style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
            }
            HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(AMedSpacing.ScreenHorizontal),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isEmpty) {
                    item(key = "empty") {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_lucide_archive_restore,
                            title = "Recycle Bin khaali hai",
                            subtitle = "Hatayi gayi entries 30 din tak yahan safe rehti hain."
                        )
                    }
                } else {
                    if (deletedPatients.isNotEmpty()) {
                        item(key = "hdr_p") { Text("Patients", style = AMedTextStyles.SectionTitle) }
                        items(items = deletedPatients, key = { "p_${it.id}" }) { p ->
                            RestoreRowCard(
                                title = p.name,
                                subtitle = p.deletedAt?.let { "Deleted: ${DateFormatters.formatDateTime(it)}" } ?: "Deleted",
                                onRestore = { scope.launch { maintenanceRepo.restorePatient(p.id, actorRole) } }
                            )
                        }
                    }
                    if (deletedMeds.isNotEmpty()) {
                        item(key = "hdr_m") { Text("Dawa", style = AMedTextStyles.SectionTitle) }
                        items(items = deletedMeds, key = { "m_${it.id}" }) { m ->
                            RestoreRowCard(
                                title = m.name,
                                subtitle = m.deletedAt?.let { "Deleted: ${DateFormatters.formatDateTime(it)}" } ?: "Deleted",
                                onRestore = { scope.launch { maintenanceRepo.restoreMedicine(m.id, actorRole) } }
                            )
                        }
                    }
                    if (deletedVisits.isNotEmpty()) {
                        item(key = "hdr_v") { Text("Visits / Bills", style = AMedTextStyles.SectionTitle) }
                        items(items = deletedVisits, key = { "v_${it.id}" }) { v ->
                            RestoreRowCard(
                                title = v.complaintNote ?: "Bill #${v.id}",
                                subtitle = "${CurrencyFormatter.formatPaise(v.netAmountPaise)} - ${DateFormatters.formatEpochDay(v.visitDate)}",
                                onRestore = { scope.launch { maintenanceRepo.restoreVisit(v.id, actorRole) } }
                            )
                        }
                    }
                    if (deletedExpenses.isNotEmpty()) {
                        item(key = "hdr_e") { Text("Kharcha", style = AMedTextStyles.SectionTitle) }
                        items(items = deletedExpenses, key = { "e_${it.id}" }) { e ->
                            RestoreRowCard(
                                title = e.description,
                                subtitle = "${CurrencyFormatter.formatPaise(e.amountPaise)} - ${DateFormatters.formatEpochDay(e.expenseDate)}",
                                onRestore = { scope.launch { maintenanceRepo.restoreExpense(e.id, actorRole) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RestoreRowCard(
    title: String,
    subtitle: String,
    onRestore: () -> Unit
) {
    BentoCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = AMedTextStyles.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedFlatButton(
                text = "Restore",
                iconRes = R.drawable.ic_lucide_archive_restore,
                borderColor = AMedColors.PrimaryTeal,
                contentColor = AMedColors.PrimaryTealDark,
                onClick = onRestore
            )
        }
    }
}
