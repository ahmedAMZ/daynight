package com.dualwallpaper.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

private enum class Screen { MAIN, GENERATOR }

@Composable
fun App() {
    var screen by remember { mutableStateOf(Screen.MAIN) }
    if (screen == Screen.GENERATOR) {
        BackHandler { screen = Screen.MAIN }
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (screen) {
            Screen.MAIN -> MainScreen(onOpenGenerator = { screen = Screen.GENERATOR })
            Screen.GENERATOR -> GeneratorScreen(onBack = { screen = Screen.MAIN })
        }
    }
}
