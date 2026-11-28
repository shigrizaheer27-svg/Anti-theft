package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.database.SecuritySettings
import com.example.navigation.AppRoot
import com.example.ui.theme.AntiTheftGuardTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = applicationContext as AntiTheftApplication
        setContent {
            val settings by app.settingsStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = SecuritySettings())
            AntiTheftGuardTheme(themeMode = settings.themeMode) {
                AppRoot()
            }
        }
    }
}
