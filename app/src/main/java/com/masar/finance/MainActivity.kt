package com.masar.finance

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import com.masar.finance.ui.MasarScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                val colors = if (isSystemInDarkTheme()) darkColorScheme(
                    primary = Color(0xFF6FD3C4), background = Color(0xFF0E1A19), surface = Color(0xFF0E1A19),
                    surfaceContainer = Color(0xFF152624), surfaceContainerHighest = Color(0xFF1B302D),
                    secondaryContainer = Color(0xFF24504A)
                ) else lightColorScheme(
                    primary = Color(0xFF0F6B60), background = Color(0xFFF2F6F5), surface = Color(0xFFF2F6F5),
                    surfaceContainer = Color.White, surfaceContainerHighest = Color.White,
                    secondaryContainer = Color(0xFFCDEBE4)
                )
                MaterialTheme(colorScheme = colors) {
                    Surface(Modifier.fillMaxSize()) { MasarScreen() }
                }
            }
        }
    }
}
