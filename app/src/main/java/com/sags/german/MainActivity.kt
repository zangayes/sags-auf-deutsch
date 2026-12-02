package com.sags.german

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sags.german.ui.HomeScreen
import com.sags.german.ui.PracticeScreen
import com.sags.german.ui.SagsTheme
import com.sags.german.ui.SettingsScreen
import com.sags.german.ui.SummaryScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppViewModel = viewModel()
            val dark = when (vm.themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            // status/navigation bar icons follow the app's theme, not only the system's
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            SagsTheme(dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // a new day may have started while the app was in the background
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                        if (vm.store.refreshStreak() > 0) vm.message = "A streak freeze saved your streak."
                        vm.bump()
                    }
                    LaunchedEffect(vm.message) {
                        vm.message?.let {
                            Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                            vm.message = null
                        }
                    }
                    BackHandler(enabled = vm.screen != Screen.HOME) {
                        if (vm.screen == Screen.PRACTICE) vm.quitSession() else vm.screen = Screen.HOME
                    }
                    when (vm.screen) {
                        Screen.HOME -> HomeScreen(vm, dark)
                        Screen.PRACTICE -> PracticeScreen(vm)
                        Screen.SUMMARY -> SummaryScreen(vm)
                        Screen.SETTINGS -> SettingsScreen(vm)
                    }
                }
            }
        }
    }
}
