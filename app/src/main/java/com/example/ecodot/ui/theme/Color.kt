package com.example.ecodot.ui.theme

import androidx.compose.ui.graphics.Color

// Pure Black Default OLED Palette
val PureBlack = Color(0xFF000000)
val OledSurfaceLow = Color(0xFF0A0A0D)
val OledSurface = Color(0xFF111216)
val OledSurfaceElevated = Color(0xFF17181E)
val OledSurfaceHighest = Color(0xFF20222B)
val OledBorderSubtle = Color(0x17FFFFFF)
val OledBorderStrong = Color(0x2EFFFFFF)

// Dark Slate Palette
val SlateBackground = Color(0xFF0E1017)
val SlateSurfaceLow = Color(0xFF12151E)
val SlateSurface = Color(0xFF161923)
val SlateSurfaceElevated = Color(0xFF1E2230)
val SlateSurfaceHighest = Color(0xFF272C3D)

// Light Theme Tokens (fallback)
val PrimaryLight = Color(0xFF006D40)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFF95F7B9)
val OnPrimaryContainerLight = Color(0xFF002110)

val SecondaryLight = Color(0xFF4E6354)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFD1E8D5)
val OnSecondaryContainerLight = Color(0xFF0B1F14)

val TertiaryLight = Color(0xFF3B6470)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFBEEAF7)
val OnTertiaryContainerLight = Color(0xFF001F26)

val ErrorLight = Color(0xFFBA1A1A)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)

val BackgroundLight = Color(0xFFFBFDF8)
val OnBackgroundLight = Color(0xFF191C19)
val SurfaceLight = Color(0xFFFBFDF8)
val OnSurfaceLight = Color(0xFF191C19)

// Default Dark Theme Colors (Pure Black Canvas + Refined Warm/Cool Accents)
val PrimaryDark = Color(0xFF63D2FF)
val OnPrimaryDark = Color(0xFF071117)
val PrimaryContainerDark = Color(0xFF162733)
val OnPrimaryContainerDark = Color(0xFFBCEBFF)

val SecondaryDark = Color(0xFFF6A560)
val OnSecondaryDark = Color(0xFF160E07)
val SecondaryContainerDark = Color(0xFF2B211A)
val OnSecondaryContainerDark = Color(0xFFFCE3CB)

val TertiaryDark = Color(0xFFB794F4)
val OnTertiaryDark = Color(0xFF120C21)
val TertiaryContainerDark = Color(0xFF241D35)
val OnTertiaryContainerDark = Color(0xFFE7DAFD)

val ErrorDark = Color(0xFFFF6B6B)
val OnErrorDark = Color(0xFF220608)
val ErrorContainerDark = Color(0xFF3B1317)
val OnErrorContainerDark = Color(0xFFFFDAD6)

val BackgroundDark = PureBlack
val OnBackgroundDark = Color(0xFFF4F5F8)
val SurfaceDark = OledSurfaceLow
val OnSurfaceDark = Color(0xFFF4F5F8)

// Glassmorphism Tokens (reserved strictly for Navbar, MiniPlayer, and Home capsules)
val GlassWhite = Color(0x1AFFFFFF)
val GlassBlack = Color(0x33000000)
val GlassBorder = Color(0x1AFFFFFF)
val GlassHighlight = Color(0x4DFFFFFF)

// Semantic Brand / Surface Aliases
val EcoDotRed = Color(0xFFFB7185)
val EcoDotBlack = PureBlack
val EcoDotCard = OledSurface
