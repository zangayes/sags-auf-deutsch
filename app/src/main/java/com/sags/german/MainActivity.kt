package com.sags.german

import android.content.Intent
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sags.german.notify.Stars
import com.sags.german.ui.HomeScreen
import com.sags.german.ui.PracticeScreen
import com.sags.german.ui.SagsTheme
import com.sags.german.ui.SettingsScreen
import com.sags.german.ui.SummaryScreen

class MainActivity : ComponentActivity() {
    /** Incremented whenever a starred-sentence notification opens the app. */
    private val starReviewRequests = mutableIntStateOf(0)

    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra(Stars.EXTRA_REVIEW, false) == true) {
            intent.removeExtra(Stars.EXTRA_REVIEW)
            starReviewRequests.intValue++
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        setContent {
            val vm: AppViewModel = viewModel()
            val requests = starReviewRequests.intValue
            LaunchedEffect(requests) { if (requests > 0) vm.startStarReview() }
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
                        com.sags.german.notify.Nudges.ensureScheduled(this@MainActivity)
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
                        Screen.MY_PHRASES -> com.sags.german.ui.MyPhrasesScreen(vm)
                    }
                }
            }
        }
    }
}
