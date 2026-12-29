package com.amed.clinic

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

        setContent {
            AMedTheme {
                AMedRootApp()
            }
        }
    }
}
