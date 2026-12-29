package com.amed.clinic

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amed.clinic.core.crash.LocalCrashLogger
import com.amed.clinic.data.update.RemoteVersionInfo
import com.amed.clinic.domain.licensing.LicenseState
import com.amed.clinic.ui.gate.ClockTamperedScreen
import com.amed.clinic.ui.gate.CrashRecoveryScreen
import com.amed.clinic.ui.hisab.UpdateAvailableDialog
import com.amed.clinic.ui.navigation.AMedRootApp
import com.amed.clinic.ui.theme.AMedTheme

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

                val licenseState by licenseManager.state.collectAsStateWithLifecycle()
                var availableUpdate by remember { mutableStateOf<RemoteVersionInfo?>(null) }

                LaunchedEffect(Unit) {
                    runCatching { licenseManager.refresh() }
                    runCatching {
                        availableUpdate = app.container.githubUpdater.checkForUpdate(forceManual = false)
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
                        availableUpdate?.let { info ->
                            UpdateAvailableDialog(
                                info = info,
                                updater = app.container.githubUpdater,
                                onDismiss = { availableUpdate = null }
                            )
                        }
                    }
                }
            }
        }
    }
}
