package app.subtrack.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Handcrafted fallback scheme derived from the seed #5B4BDB (deep indigo-violet).
internal val LightColors = lightColorScheme(
    primary = Color(0xFF5B4BDB), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4DFFF), onPrimaryContainer = Color(0xFF170A6B),
    secondary = Color(0xFF5F5C71), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4DFF9), onSecondaryContainer = Color(0xFF1B192C),
    tertiary = Color(0xFF7B4E7F), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD6FC), onTertiaryContainer = Color(0xFF2F0833),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFCF8FF), onBackground = Color(0xFF1C1B20),
    surface = Color(0xFFFCF8FF), onSurface = Color(0xFF1C1B20),
    surfaceVariant = Color(0xFFE5E0EC), onSurfaceVariant = Color(0xFF47454F),
    outline = Color(0xFF78757F), outlineVariant = Color(0xFFC8C4D0),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF313036), inverseOnSurface = Color(0xFFF3EFF7),
    inversePrimary = Color(0xFFC8BFFF), surfaceTint = Color(0xFF5B4BDB),
    surfaceDim = Color(0xFFDCD8DF), surfaceBright = Color(0xFFFCF8FF),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF6F2FA),
    surfaceContainer = Color(0xFFF0ECF4), surfaceContainerHigh = Color(0xFFEAE6EE),
    surfaceContainerHighest = Color(0xFFE5E1E9),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFC8BFFF), onPrimary = Color(0xFF2B1C9E),
    primaryContainer = Color(0xFF4334BF), onPrimaryContainer = Color(0xFFE4DFFF),
    secondary = Color(0xFFC8C3DC), onSecondary = Color(0xFF302E41),
    secondaryContainer = Color(0xFF474459), onSecondaryContainer = Color(0xFFE4DFF9),
    tertiary = Color(0xFFECB8EF), onTertiary = Color(0xFF462149),
    tertiaryContainer = Color(0xFF5F3761), onTertiaryContainer = Color(0xFFFFD6FC),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF141318), onBackground = Color(0xFFE5E1E9),
    surface = Color(0xFF141318), onSurface = Color(0xFFE5E1E9),
    surfaceVariant = Color(0xFF47454F), onSurfaceVariant = Color(0xFFC8C4D0),
    outline = Color(0xFF928F99), outlineVariant = Color(0xFF47454F),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE5E1E9), inverseOnSurface = Color(0xFF313036),
    inversePrimary = Color(0xFF5B4BDB), surfaceTint = Color(0xFFC8BFFF),
    surfaceDim = Color(0xFF141318), surfaceBright = Color(0xFF3A383E),
    surfaceContainerLowest = Color(0xFF0F0E13), surfaceContainerLow = Color(0xFF1C1B20),
    surfaceContainer = Color(0xFF201F25), surfaceContainerHigh = Color(0xFF2B292F),
    surfaceContainerHighest = Color(0xFF36343A),
)
