/*
 * Colours copied by hand from bitvault 2026.12.1:
 *   assets/vendor/oc/css/00-tokens.css (the oc kit tokens, manifest tag v2026.11.3), light `:root`
 *   and dark `prefers-color-scheme: dark` blocks;
 *   assets/css/app.css (bitvault's own overrides at the top: larger type, no colour changes).
 * Updating means a deliberate re-copy from a newer bitvault release. The kit's fonts (Atkinson
 * Hyperlegible Next, JetBrains Mono) are not bundled; the system sans and monospace stand in.
 */
package org.overcuriousity.bitvault.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The kit's colour tokens, one set per scheme. Names follow `--color-*`. */
private object Light {
    val bgBase = Color(0xFFF8F6F1)
    val bgSurface = Color(0xFFF2F0EA)
    val bgElevated = Color(0xFFFFFFFF)
    val bgHover = Color(0xFFECE9E2)
    val bgActive = Color(0xFFE2DED3)
    val fgPrimary = Color(0xFF2D2D2D)
    val fgSecondary = Color(0xFF5A5A5A)
    val fgMuted = Color(0xFF6C6C65)
    val border = Color(0xFFDDD8CC)
    val borderStrong = Color(0xFFC9C3B4)
    val borderControl = Color(0xFF8A8478)
    val accent = Color(0xFF386889)
    val accentFg = Color(0xFFFFFFFF)
    val danger = Color(0xFFB3382C)
    val warning = Color(0xFF845B16)
    val success = Color(0xFF2B7048)
}

private object Dark {
    val bgBase = Color(0xFF0E1015)
    val bgSurface = Color(0xFF14171D)
    val bgElevated = Color(0xFF1B1E26)
    val bgHover = Color(0xFF262A34)
    val bgActive = Color(0xFF2D3140)
    val fgPrimary = Color(0xFFE2E4EC)
    val fgSecondary = Color(0xFF9599B0)
    val fgMuted = Color(0xFF8185A3)
    val border = Color(0xFF232636)
    val borderStrong = Color(0xFF2E3244)
    val borderControl = Color(0xFF6A6F87)
    val accent = Color(0xFF5AA8B0)
    val accentFg = Color(0xFF0E1015)
    val danger = Color(0xFFE77676)
    val warning = Color(0xFFE8A839)
    val success = Color(0xFF4CAF7D)
}

/** `--alpha-dim` of the accent over the base, as the kit's `--color-accent-dim` mixes it. */
private fun dim(c: Color, over: Color, alpha: Float) = Color(
    red = c.red * alpha + over.red * (1 - alpha),
    green = c.green * alpha + over.green * (1 - alpha),
    blue = c.blue * alpha + over.blue * (1 - alpha),
)

private val lightColors = with(Light) {
    lightColorScheme(
        primary = accent,
        onPrimary = accentFg,
        primaryContainer = dim(accent, bgBase, 0.10f),
        onPrimaryContainer = fgPrimary,
        secondary = fgSecondary,
        onSecondary = bgElevated,
        secondaryContainer = bgActive,
        onSecondaryContainer = fgPrimary,
        tertiary = success,
        onTertiary = accentFg,
        background = bgBase,
        onBackground = fgPrimary,
        surface = bgBase,
        onSurface = fgPrimary,
        surfaceVariant = bgSurface,
        onSurfaceVariant = fgSecondary,
        surfaceContainerLowest = bgElevated,
        surfaceContainerLow = bgSurface,
        surfaceContainer = bgSurface,
        surfaceContainerHigh = bgHover,
        surfaceContainerHighest = bgActive,
        outline = borderControl,
        outlineVariant = border,
        error = danger,
        onError = accentFg,
        errorContainer = dim(danger, bgBase, 0.10f),
        onErrorContainer = danger,
        scrim = fgPrimary,
    )
}

private val darkColors = with(Dark) {
    darkColorScheme(
        primary = accent,
        onPrimary = accentFg,
        primaryContainer = dim(accent, bgBase, 0.15f),
        onPrimaryContainer = fgPrimary,
        secondary = fgSecondary,
        onSecondary = bgBase,
        secondaryContainer = bgActive,
        onSecondaryContainer = fgPrimary,
        tertiary = success,
        onTertiary = bgBase,
        background = bgBase,
        onBackground = fgPrimary,
        surface = bgSurface,
        onSurface = fgPrimary,
        surfaceVariant = bgElevated,
        onSurfaceVariant = fgSecondary,
        surfaceContainerLowest = bgBase,
        surfaceContainerLow = bgSurface,
        surfaceContainer = bgElevated,
        surfaceContainerHigh = bgHover,
        surfaceContainerHighest = bgActive,
        outline = borderControl,
        outlineVariant = borderStrong,
        error = danger,
        onError = bgBase,
        errorContainer = dim(danger, bgBase, 0.15f),
        onErrorContainer = danger,
        scrim = Color.Black,
    )
}

/** Warning and muted text have no Material role; screens read them from here. */
object BvColors {
    @Composable fun warning() = if (isSystemInDarkTheme()) Dark.warning else Light.warning

    @Composable fun muted() = if (isSystemInDarkTheme()) Dark.fgMuted else Light.fgMuted
}

// bitvault's larger type (app.css): page 1.625rem, section 1.25rem, prose 1.0625rem, ui 1rem,
// dense 0.9375rem, micro 0.8125rem; 1rem taken as 16sp.
private val typography = Typography().let { t ->
    t.copy(
        headlineSmall = t.headlineSmall.copy(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
        bodyLarge = t.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
        bodyMedium = t.bodyMedium.copy(fontSize = 16.sp, lineHeight = 23.sp),
        bodySmall = t.bodySmall.copy(fontSize = 15.sp, lineHeight = 21.sp),
        labelLarge = t.labelLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
        labelMedium = t.labelMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
        labelSmall = t.labelSmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
    )
}

/** The three words on the result screen: larger than anything else, in the monospace face. */
val WordsStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold,
    fontSize = 30.sp,
    lineHeight = 38.sp,
)

/** Shared text previews, in `--font-mono` at `--text-mono` (0.9375rem). */
val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp, lineHeight = 21.sp)

@Composable
fun BitVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColors else lightColors,
        typography = typography,
        content = content,
    )
}
