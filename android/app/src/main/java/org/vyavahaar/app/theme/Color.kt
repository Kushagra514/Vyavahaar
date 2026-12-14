package org.vyavahaar.app.theme

import androidx.compose.ui.graphics.Color

// =============================================================================
// VYAVHAAR — TERRACOTTA · CHARCOAL · CREAM EDITORIAL PALETTE
// Restrained, warm, high-contrast, human-centred palette for senior citizens.
// No neon colours, saturated yellows, harsh reds, or decorative gradients.
// =============================================================================

// ── Core Brand & Surface Tokens ──
val WarmCream           = Color(0xFFF8F3EB)  // Primary background
val WarmWhite           = Color(0xFFFFFCF7)  // Cards & elevated surfaces
val SoftBeige           = Color(0xFFEAE0D4)  // Dividers, pills, secondary surfaces
val SoftBeigeSubtle     = Color(0xFFF2EAE0)  // Subtle assistant response tint

val Terracotta          = Color(0xFFB85F45)  // Primary actions & active accents
val TerracottaDark      = Color(0xFF984B35)  // Pressed / high-contrast accent text
val MutedTerracotta     = Color(0xFFD99A82)  // Outlined borders & subtle highlights
val TerracottaSoft      = Color(0xFFF4E6DF)  // Tinted container

val DeepCharcoal        = Color(0xFF302D2A)  // Headings, body text, primary icons
val MutedCharcoal       = Color(0xFF6B645C)  // Secondary text, inactive nav icons
val SubtleCharcoal      = Color(0xFF8C847B)  // Hints / tertiary metadata

// ── Semantic Tokens (Muted & Harmonious) ──
val EmergencyTerracotta      = Color(0xFF9C3D2B)  // Muted emergency terracotta-red for SOS
val EmergencyTerracottaSoft  = Color(0xFFF4E4DF)  // Soft error / alert container
val EarthySage               = Color(0xFF4A704E)  // Calm verified / success indicator
val EarthySageSoft           = Color(0xFFE7EFE8)  // Soft success container

// ── Light Theme Mapping ──
val LightBackground          = WarmCream
val LightSurface             = WarmWhite
val LightSurfaceVariant      = SoftBeige
val LightSurfaceHigh         = WarmWhite
val LightOutline             = SoftBeige
val LightOutlineVariant      = MutedTerracotta

val LightOnBackground        = DeepCharcoal
val LightOnSurface           = DeepCharcoal
val LightOnSurfaceVariant    = MutedCharcoal
val LightInverseSurface      = DeepCharcoal
val LightInverseOnSurface    = WarmWhite

val LightPrimary             = Terracotta
val LightOnPrimary           = WarmWhite
val LightPrimaryContainer    = TerracottaSoft
val LightOnPrimaryContainer  = TerracottaDark

val LightSecondary           = MutedTerracotta
val LightOnSecondary         = DeepCharcoal
val LightSecondaryContainer  = SoftBeige
val LightOnSecondaryContainer = DeepCharcoal

val LightTertiary            = EarthySage
val LightOnTertiary          = WarmWhite
val LightTertiaryContainer   = EarthySageSoft
val LightOnTertiaryContainer = EarthySage

val LightError               = EmergencyTerracotta
val LightOnError             = WarmWhite
val LightErrorContainer      = EmergencyTerracottaSoft
val LightOnErrorContainer    = EmergencyTerracotta

// ── Dark Theme Mapping (Warm Charcoal, never clinical black) ──
val DarkBackground           = Color(0xFF1C1917)
val DarkSurface              = Color(0xFF262220)
val DarkSurfaceVariant       = Color(0xFF342E2B)
val DarkSurfaceHigh          = Color(0xFF342E2B)
val DarkOutline              = Color(0xFF4A423D)
val DarkOutlineVariant       = Color(0xFF6B5B53)

val DarkOnBackground         = Color(0xFFF5EFE6)
val DarkOnSurface            = Color(0xFFF5EFE6)
val DarkOnSurfaceVariant     = Color(0xFFC5BBB0)
val DarkInverseSurface       = WarmCream
val DarkInverseOnSurface     = DeepCharcoal

val DarkPrimary              = Color(0xFFD07A5E)
val DarkOnPrimary            = Color(0xFF1C1917)
val DarkPrimaryContainer     = Color(0xFF5C2E21)
val DarkOnPrimaryContainer   = Color(0xFFF8E8E2)

val DarkSecondary            = MutedTerracotta
val DarkOnSecondary          = Color(0xFF1C1917)
val DarkSecondaryContainer   = Color(0xFF3B332F)
val DarkOnSecondaryContainer = Color(0xFFF5EFE6)

val DarkTertiary             = Color(0xFF8BB38E)
val DarkOnTertiary           = Color(0xFF1C1917)
val DarkTertiaryContainer    = Color(0xFF2B402D)
val DarkOnTertiaryContainer  = Color(0xFFE7EFE8)

val DarkError                = Color(0xFFD9735F)
val DarkOnError              = Color(0xFF1C1917)
val DarkErrorContainer       = Color(0xFF5A251B)
val DarkOnErrorContainer     = Color(0xFFF9E5E0)

// ── Named Aliases (for consistent usage across screens) ──
val WarmCreamBackground      = WarmCream
val WarmCardSurface          = WarmWhite
val WarmCardBorder           = SoftBeige
val WarmSurfaceVariant       = SoftBeige
val TextHighContrast         = DeepCharcoal
val TextMediumContrast       = MutedCharcoal
val TextSubtle               = SubtleCharcoal
val TerracottaPrimary        = Terracotta
val TerracottaContainer      = TerracottaSoft
val OnTerracottaPrimary      = WarmWhite
val MicTerracotta            = Terracotta
val MicOrangeYellow          = Terracotta
val MicOrangeGlow            = SoftBeige
val SosCrimson               = EmergencyTerracotta
val SosCrimsonContainer      = EmergencyTerracottaSoft
val OnSosCrimson             = WarmWhite
val ForestGreen              = EarthySage
val ForestGreenContainer     = EarthySageSoft
val TealAccent               = TerracottaDark
val CalmBlue                 = Terracotta
