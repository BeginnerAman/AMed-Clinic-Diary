package com.amed.clinic

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.core.crash.LocalCrashLogger
import com.amed.clinic.domain.licensing.LicenseState
import com.amed.clinic.ui.gate.ClockTamperedScreen
import com.amed.clinic.ui.gate.CrashRecoveryScreen
import com.amed.clinic.ui.hisab.UpdateAvailableDialog
import com.amed.clinic.ui.navigation.AMedRootApp
import com.amed.clinic.ui.theme.AMedTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.parseColor("#F8FAFC"),
                Color.parseColor("#F8FAFC")
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.WHITE,
                Color.WHITE
            )
        )
        super.onCreate(savedInstanceState)

        val app = application as AMedApp
        val licenseManager = app.container.licenseManager

        setContent {
            AMedTheme {
                var pendingCrash by remember {
                    mutableStateOf(
                        if (LocalCrashLogger.hasPendingCrash(this@MainActivity)) {
                            LocalCrashLogger.readCrashReport(this@MainActivity)
                        } else {
                            null
                        }
                    )
                }

                val scope = rememberCoroutineScope()
                val licenseState by licenseManager.state.collectAsStateWithLifecycle()
                val availableUpdate by app.container.githubUpdater.availableUpdate.collectAsStateWithLifecycle()
                var showLaunchUpdatePopup by remember { mutableStateOf(false) }

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    scope.launch {
                        runCatching { licenseManager.refresh() }
                        runCatching {
                            app.container.githubUpdater.checkForUpdate(forceManual = false)
                            if (app.container.githubUpdater.shouldShowLaunchPopup()) {
                                showLaunchUpdatePopup = true
                            }
                        }
                    }
                }

                when {
                    pendingCrash != null -> {
                        CrashRecoveryScreen(
                            crashReport = pendingCrash.orEmpty(),
                            onContinueToApp = {
                                LocalCrashLogger.clearCrashReport(this@MainActivity)
                                pendingCrash = null
                            }
                        )
                    }
                    licenseState is LicenseState.ClockTampered -> {
                        ClockTamperedScreen(
                            state = licenseState as LicenseState.ClockTampered,
                            onApplyResetCode = { code -> licenseManager.applyClockResetCode(code) },
                            onRecheckClock = { licenseManager.refresh() }
                        )
                    }
                    else -> {
                        AMedRootApp(container = app.container)
                        if (showLaunchUpdatePopup) {
                            availableUpdate?.let { info ->
                                UpdateAvailableDialog(
                                    info = info,
                                    updater = app.container.githubUpdater,
                                    onDismiss = {
                                        showLaunchUpdatePopup = false
                                        scope.launch {
                                            app.container.githubUpdater.dismissPopupForToday()
                                        }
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
