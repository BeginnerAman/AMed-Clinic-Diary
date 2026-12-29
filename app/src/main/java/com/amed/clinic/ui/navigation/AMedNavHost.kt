package com.amed.clinic.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.amed.clinic.R
import com.amed.clinic.ui.components.AmountText
import com.amed.clinic.ui.components.BentoCard
import com.amed.clinic.ui.components.EmptyStateCard
import com.amed.clinic.ui.components.InfoPopupButton
import com.amed.clinic.ui.components.PrimaryFlatButton
import com.amed.clinic.ui.components.SectionHeader
import com.amed.clinic.ui.theme.AMedChipShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles

@Composable
fun AMedRootApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AMedTab.AAJ.route

    Scaffold(
        containerColor = AMedColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AMedBottomBar(
                currentRoute = currentRoute,
                onSelectTab = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AMedTab.AAJ.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            composable(AMedTab.AAJ.route) {
                AajPlaceholderScreen()
            }
            composable(AMedTab.PATIENTS.route) {
                SimpleTabPlaceholder(
                    title = stringResource(R.string.tab_patients),
                    iconRes = R.drawable.ic_lucide_users,
                    emptyTitle = stringResource(R.string.empty_patients_title),
                    emptySubtitle = stringResource(R.string.empty_patients_subtitle)
                )
            }
            composable(AMedTab.DAWA.route) {
                SimpleTabPlaceholder(
                    title = stringResource(R.string.tab_dawa),
                    iconRes = R.drawable.ic_lucide_pill,
                    emptyTitle = stringResource(R.string.empty_dawa_title),
                    emptySubtitle = stringResource(R.string.empty_dawa_subtitle)
                )
            }
            composable(AMedTab.HISAB.route) {
                SimpleTabPlaceholder(
                    title = stringResource(R.string.tab_hisab),
                    iconRes = R.drawable.ic_lucide_wallet,
                    emptyTitle = stringResource(R.string.empty_hisab_title),
                    emptySubtitle = stringResource(R.string.empty_hisab_subtitle)
                )
            }
        }
    }
}

@Composable
private fun AMedBottomBar(
    currentRoute: String,
    onSelectTab: (AMedTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AMedColors.SurfaceCard)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = AMedColors.Border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AMedTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                val tint = if (selected) AMedColors.PrimaryTeal else AMedColors.TextMuted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AMedSpacing.MinTouchTarget)
                        .clip(AMedChipShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelectTab(tab) }
                        )
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(AMedChipShape)
                            .background(if (selected) AMedColors.PrimaryTealSoft else Color.Transparent)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = tab.iconRes),
                            contentDescription = stringResource(tab.labelRes),
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        style = AMedTextStyles.Label.copy(
                            color = tint,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun AajPlaceholderScreen() {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AMedSpacing.ScreenHorizontal,
                    end = 8.dp,
                    top = 12.dp,
                    bottom = 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.app_header_title),
                style = AMedTextStyles.ScreenTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            InfoPopupButton(
                title = stringResource(R.string.app_header_title),
                message = "AMed offline-first clinic diary ka Phase 1 shell ready hai. Phase 2 me database aur Phase 4 me bill entry judega."
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = AMedSpacing.ScreenHorizontal,
                vertical = 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(AMedSpacing.CardGap)
        ) {
            // Bento Grid 2x2
            item(key = "bento_row_1") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AMedSpacing.CardGap)
                ) {
                    BentoCard(
                        modifier = Modifier.weight(1f),
                        containerColor = AMedColors.PrimaryTealSoft,
                        borderColor = AMedColors.PrimaryTeal.copy(alpha = 0.25f)
                    ) {
                        Text(
                            text = stringResource(R.string.label_aaj_ki_kamai),
                            style = AMedTextStyles.Label.copy(color = AMedColors.PrimaryTealDark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        AmountText(
                            text = "₹0",
                            color = AMedColors.PrimaryTealDark,
                            style = AMedTextStyles.HeroKpi
                        )
                    }
                    BentoCard(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_cash_upi),
                            style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        AmountText(
                            text = "₹0 / ₹0",
                            color = AMedColors.TextPrimary,
                            style = AMedTextStyles.NumericAmount
                        )
                    }
                }
            }

            item(key = "bento_row_2") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AMedSpacing.CardGap)
                ) {
                    BentoCard(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_aaj_ka_udhaar),
                            style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        AmountText(
                            text = "₹0",
                            color = AMedColors.AlertRed,
                            style = AMedTextStyles.HeroKpi
                        )
                    }
                    BentoCard(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_aaj_ke_patient),
                            style = AMedTextStyles.Label.copy(color = AMedColors.TextMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        AmountText(
                            text = "0",
                            color = AMedColors.TextPrimary,
                            style = AMedTextStyles.HeroKpi
                        )
                    }
                }
            }

            item(key = "visits_header") {
                SectionHeader(
                    title = stringResource(R.string.label_aaj_ke_visits),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item(key = "visits_empty") {
                EmptyStateCard(
                    iconRes = R.drawable.ic_lucide_file_pen_line,
                    title = stringResource(R.string.empty_visits_title),
                    subtitle = stringResource(R.string.empty_visits_subtitle)
                )
            }
        }

        // Thumb-friendly primary CTA pinned above bottom nav
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AMedColors.Background)
                .padding(horizontal = AMedSpacing.ScreenHorizontal, vertical = 10.dp)
        ) {
            PrimaryFlatButton(
                text = stringResource(R.string.action_new_patient_bill),
                iconRes = R.drawable.ic_lucide_plus,
                onClick = { /* Wired in Phase 4 */ },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SimpleTabPlaceholder(
    title: String,
    iconRes: Int,
    emptyTitle: String,
    emptySubtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AMedSpacing.ScreenHorizontal)
    ) {
        Text(
            text = title,
            style = AMedTextStyles.ScreenTitle,
            modifier = Modifier.padding(top = 14.dp, bottom = 14.dp)
        )
        EmptyStateCard(
            iconRes = iconRes,
            title = emptyTitle,
            subtitle = emptySubtitle
        )
    }
}
