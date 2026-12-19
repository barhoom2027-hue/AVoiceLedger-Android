package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Immutable
data class FinancialColors(
    val credit: Color,
    val creditBg: Color,
    val debit: Color,
    val debitBg: Color,
    val cash: Color,
    val cashBg: Color,
    val deferred: Color,
    val deferredBg: Color,
    val goldAccent: Color,
    val goldContainer: Color,
    val onGoldContainer: Color,
)

private val LightFinancialColors = FinancialColors(
    credit = CreditEmerald,
    creditBg = CreditEmeraldBg,
    debit = DebitCrimson,
    debitBg = DebitCrimsonBg,
    cash = CashGold,
    cashBg = CashGoldBg,
    deferred = DeferredSlate,
    deferredBg = DeferredSlateBg,
    goldAccent = BrassGold,
    goldContainer = BrassContainer,
    onGoldContainer = OnBrassContainer,
)

private val DarkFinancialColors = FinancialColors(
    credit = CreditEmeraldDark,
    creditBg = CreditEmeraldBgDark,
    debit = DebitCrimsonDark,
    debitBg = DebitCrimsonBgDark,
    cash = CashGoldDark,
    cashBg = CashGoldBgDark,
    deferred = DeferredSlateDark,
    deferredBg = DeferredSlateBgDark,
    goldAccent = BrassGoldLight,
    goldContainer = CashGoldBgDark,
    onGoldContainer = CashGoldDark,
)

val LocalFinancialColors = staticCompositionLocalOf { LightFinancialColors }

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = SlateSecondary,
    onSecondary = Color.White,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = OnSlateContainer,
    tertiary = BrassGold,
    onTertiary = Color.White,
    tertiaryContainer = BrassContainer,
    onTertiaryContainer = OnBrassContainer,
    background = WarmIvory,
    onBackground = InkDark,
    surface = SurfaceWhite,
    onSurface = InkDark,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SurfaceContainerLow,
    surfaceContainer = SurfaceWhite,
    surfaceContainerHigh = SurfaceMuted,
    surfaceContainerHighest = SurfaceContainerHigh,
    outline = OutlineSubtle,
    outlineVariant = OutlineSubtle,
    error = DebitCrimson,
    onError = Color.White,
    errorContainer = DebitCrimsonBg,
    onErrorContainer = DebitCrimson,
)

private val DarkColorScheme = darkColorScheme(
    primary = CreditEmeraldDark,
    onPrimary = Color(0xFF00372B),
    primaryContainer = EmeraldDeep,
    onPrimaryContainer = EmeraldContainer,
    secondary = Color(0xFFB3C9C3),
    onSecondary = Color(0xFF1F3530),
    secondaryContainer = Color(0xFF28423C),
    onSecondaryContainer = SlateContainer,
    tertiary = BrassGoldLight,
    onTertiary = Color(0xFF3E2900),
    tertiaryContainer = CashGoldBgDark,
    onTertiaryContainer = CashGoldDark,
    background = NightCanvas,
    onBackground = NightInk,
    surface = NightSurface,
    onSurface = NightInk,
    surfaceVariant = NightSurfaceHigh,
    onSurfaceVariant = NightInkMuted,
    surfaceContainerLowest = NightCanvas,
    surfaceContainerLow = NightSurface,
    surfaceContainer = NightSurfaceHigh,
    surfaceContainerHigh = NightSurfaceHighest,
    surfaceContainerHighest = NightSurfaceHighest,
    outline = NightOutline,
    outlineVariant = NightOutline,
    error = DebitCrimsonDark,
    onError = Color(0xFF4D120D),
    errorContainer = DebitCrimsonBgDark,
    onErrorContainer = DebitCrimsonDark,
)

val VoiceLedgerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun VoiceLedgerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val financialColors = if (darkTheme) DarkFinancialColors else LightFinancialColors

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalFinancialColors provides financialColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VoiceLedgerTypography,
            shapes = VoiceLedgerShapes,
            content = content,
        )
    }
}

object LedgerTheme {
    val financial: FinancialColors
        @Composable get() = LocalFinancialColors.current
}
