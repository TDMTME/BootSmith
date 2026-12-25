package com.trashbin.bootsmith

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.trashbin.bootsmith.ui.BootSmithTheme
import com.trashbin.bootsmith.ui.CreateScreen
import com.trashbin.bootsmith.ui.HomeScreen

sealed interface Screen {
    data object Home : Screen
    data object Create : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppRoot() }
    }
}

@Composable
private fun AppRoot() {
    BootSmithTheme {
        var screen by remember { mutableStateOf<Screen>(Screen.Home) }
        when (screen) {
            Screen.Home -> HomeScreen(
                onCreate = { screen = Screen.Create }
            )
            Screen.Create -> CreateScreen(
                onDone = { screen = Screen.Home },
                onCancel = { screen = Screen.Home }
            )
        }
    }
}
