package com.example.simbasapp.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Skema warna Material 3 Mode Terang (Light) sesuai Figma Design System SimbasApp.
 */
val SimbasLightColorScheme = lightColorScheme(
    primary = SimbasPrimaryLight,
    onPrimary = SimbasOnPrimaryLight,
    primaryContainer = SimbasPrimaryContainerLight,
    onPrimaryContainer = SimbasOnPrimaryContainerLight,
    secondary = SimbasSecondaryLight,
    onSecondary = SimbasOnSecondaryLight,
    secondaryContainer = SimbasSecondaryContainerLight,
    onSecondaryContainer = SimbasOnSecondaryContainerLight,
    tertiary = SimbasTertiaryLight,
    onTertiary = SimbasOnTertiaryLight,
    tertiaryContainer = SimbasTertiaryContainerLight,
    onTertiaryContainer = SimbasOnTertiaryContainerLight,
    background = SimbasBackgroundLight,
    onBackground = SimbasOnBackgroundLight,
    surface = SimbasSurfaceLight,
    onSurface = SimbasOnSurfaceLight,
    surfaceVariant = SimbasSurfaceVariantLight,
    onSurfaceVariant = SimbasOnSurfaceVariantLight,
    outline = SimbasOutlineLight
)

/**
 * Skema warna Material 3 Mode Gelap (Dark) sesuai Figma Design System SimbasApp.
 */
val SimbasDarkColorScheme = darkColorScheme(
    primary = SimbasPrimaryDark,
    onPrimary = SimbasOnPrimaryDark,
    primaryContainer = SimbasPrimaryContainerDark,
    onPrimaryContainer = SimbasOnPrimaryContainerDark,
    secondary = SimbasSecondaryDark,
    onSecondary = SimbasOnSecondaryDark,
    secondaryContainer = SimbasSecondaryContainerDark,
    onSecondaryContainer = SimbasOnSecondaryContainerDark,
    tertiary = SimbasTertiaryDark,
    onTertiary = SimbasOnTertiaryDark,
    tertiaryContainer = SimbasTertiaryContainerDark,
    onTertiaryContainer = SimbasOnTertiaryContainerDark,
    background = SimbasBackgroundDark,
    onBackground = SimbasOnBackgroundDark,
    surface = SimbasSurfaceDark,
    onSurface = SimbasOnSurfaceDark,
    surfaceVariant = SimbasSurfaceVariantDark,
    onSurfaceVariant = SimbasOnSurfaceVariantDark,
    outline = SimbasOutlineDark
)

/**
 * Tema utama aplikasi SimbasApp.
 * Parameter [dynamicColor] disetel `false` secara default agar warna identitas
 * SimbasApp tetap konsisten di semua perangkat Android.
 */
@Composable
fun SimbasAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> SimbasDarkColorScheme
        else -> SimbasLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}