package com.amothecreator.wifibandscanner.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Distinct, high-contrast colours assigned to routers on the graph. */
val RouterPalette = listOf(
    Color(0xFF4FC3F7), Color(0xFFFFB74D), Color(0xFF81C784), Color(0xFFE57373),
    Color(0xFFBA68C8), Color(0xFFFFF176), Color(0xFF4DB6AC), Color(0xFFF06292),
    Color(0xFF9575CD), Color(0xFFAED581), Color(0xFFFF8A65), Color(0xFF64B5F6),
)

fun colorForBssid(bssid: String): Color =
    RouterPalette[Math.floorMod(bssid.hashCode(), RouterPalette.size)]

val SignalExcellent = Color(0xFF43A047)
val SignalGood = Color(0xFF7CB342)
val SignalFair = Color(0xFFFFA000)
val SignalWeak = Color(0xFFE53935)

@Composable
fun WifiBandScannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Pixel phones support Material You dynamic colour (Android 12+).
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
