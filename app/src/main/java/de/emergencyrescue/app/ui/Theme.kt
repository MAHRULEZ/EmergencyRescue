package de.emergencyrescue.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Red = Color(0xFFC62828)

@Composable
fun EmergencyTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(primary = Color(0xFFEF9A9A), error = Color(0xFFFF8A80))
    } else {
        lightColorScheme(primary = Red, error = Red)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
