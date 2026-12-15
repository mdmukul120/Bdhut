package com.example.ui.theme

import androidx.compose.ui.graphics.Color

private val nova = com.example.BuildConfig.FLAVOR == "cinenova"

val ObsidianBlack = if (nova) Color(0xFF090C14) else Color(0xFF090912)
val DeepPitchSurface = if (nova) Color(0xFF131926) else Color(0xFF131322)
val ElevatedPitchSurface = Color(0xFF1D1D32)
val HighPitchSurface = Color(0xFF292940)

val FreshLime = if (nova) Color(0xFFFFB35E) else Color(0xFFBFA5FF)
val LimeVibrant = if (nova) Color(0xFFFF7D4C) else Color(0xFFA879FF)
val LimeContainer = if (nova) Color(0xFF49281D) else Color(0xFF352357)
val OnLimeDark = if (nova) Color(0xFF231005) else Color(0xFF140824)

val MintGlow = Color(0xFF51E4CB)
val MintContainer = Color(0xFF123320)

val LiveCrimson = Color(0xFFFF3B5C)
val LiveCrimsonContainer = Color(0xFF3E121B)

val WarmGold = Color(0xFFFACC15)

val TextPrimary = Color(0xFFF8F7FF)
val TextSecondary = Color(0xFFABAAC4)
val OutlinePitch = Color(0xFF35354D)
