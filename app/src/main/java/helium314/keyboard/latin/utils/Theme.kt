// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

@Composable
fun Theme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val material3 = Typography()
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(LocalContext.current)
        else dynamicLightColorScheme(LocalContext.current)
    } else {
        if (dark) darkColorScheme(
            primary = Color(0xFFB6C2FF),
            onPrimary = Color(0xFF1D2C70),
            primaryContainer = Color(0xFF35448A),
            onPrimaryContainer = Color(0xFFDDE1FF),
            secondary = Color(0xFFC1C5DD),
            onSecondary = Color(0xFF2B3042),
            secondaryContainer = Color(0xFF414659),
            onSecondaryContainer = Color(0xFFDDE1F9),
            surface = Color(0xFF121319),
            onSurface = Color(0xFFE4E5EC),
            surfaceVariant = Color(0xFF454651),
            onSurfaceVariant = Color(0xFFC5C6D3),
            surfaceBright = Color(0xFF2E3038),
            surfaceContainerLowest = Color(0xFF0D0E13),
            surfaceContainerLow = Color(0xFF1A1B21),
            surfaceContainer = Color(0xFF16171D),
            surfaceContainerHigh = Color(0xFF272930),
            surfaceContainerHighest = Color(0xFF32343B),
            outline = Color(0xFF8F909D),
            outlineVariant = Color(0xFF454651),
        )
        else lightColorScheme(
            primary = Color(0xFF4A5BA8),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFDDE1FF),
            onPrimaryContainer = Color(0xFF00164F),
            secondary = Color(0xFF595E72),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFDADFF7),
            onSecondaryContainer = Color(0xFF2E3A73),
            surface = Color(0xFFFBFAFF),
            onSurface = Color(0xFF1C1D24),
            surfaceVariant = Color(0xFFE2E2EF),
            onSurfaceVariant = Color(0xFF454651),
            surfaceBright = Color(0xFFFCFBFF),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF4F4FB),
            surfaceContainer = Color(0xFFECEDF6),
            surfaceContainerHigh = Color(0xFFE6E7F1),
            surfaceContainerHighest = Color(0xFFE0E1EC),
            outline = Color(0xFF767782),
            outlineVariant = Color(0xFFC5C6D3),
        )
    }
    MaterialTheme(
        // slightly tinted page, so the cards of PreferenceGroup stand out
        colorScheme = colorScheme.copy(background = colorScheme.surfaceContainer),
        typography = Typography(
            titleLarge = material3.titleLarge.copy(fontWeight = FontWeight.Bold),
            titleMedium = material3.titleMedium.copy(fontWeight = FontWeight.Bold),
            titleSmall = material3.titleSmall.copy(fontWeight = FontWeight.Bold)
        ),
        //shapes = Shapes(),
        content = content
    )
}

const val previewDark = true
