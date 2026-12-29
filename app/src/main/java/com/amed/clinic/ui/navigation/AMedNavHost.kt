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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.amed.clinic.AppContainer
import com.amed.clinic.R
import com.amed.clinic.ui.aaj.AajScreen
import com.amed.clinic.ui.aaj.AajViewModel
import com.amed.clinic.ui.components.EmptyStateCard
import com.amed.clinic.ui.dawa.DawaScreen
import com.amed.clinic.ui.dawa.DawaViewModel
import com.amed.clinic.ui.patients.PatientsScreen
import com.amed.clinic.ui.patients.PatientsViewModel
import com.amed.clinic.ui.theme.AMedChipShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles

@Composable
fun AMedRootApp(container: AppContainer) {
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
                val aajViewModel: AajViewModel = viewModel(
                    factory = AajViewModel.Factory(
                        visitRepo = container.visitRepository,
                        maintenanceRepo = container.maintenanceRepository,
                        prefs = container.prefs,
                        licenseManager = container.licenseManager
                    )
                )
                AajScreen(
                    viewModel = aajViewModel,
                    onActivateLicenseKey = { key -> container.licenseManager.activateKey(key) }
                )
            }
            composable(AMedTab.PATIENTS.route) {
                val patientsViewModel: PatientsViewModel = viewModel(
                    factory = PatientsViewModel.Factory(
                        patientRepo = container.patientRepository,
                        visitRepo = container.visitRepository,
                        prefs = container.prefs,
                        licenseManager = container.licenseManager
                    )
                )
                PatientsScreen(viewModel = patientsViewModel)
            }
            composable(AMedTab.DAWA.route) {
                val dawaViewModel: DawaViewModel = viewModel(
                    factory = DawaViewModel.Factory(
                        inventoryRepo = container.inventoryRepository,
                        prefs = container.prefs,
                        licenseManager = container.licenseManager
                    )
                )
                DawaScreen(viewModel = dawaViewModel)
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
