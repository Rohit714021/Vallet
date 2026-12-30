package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Super-Black AMOLED Dark palette
val ObsidianBg = Color(0xFF000000)
val VaultSurface = Color(0xFF09090C)
val VaultSurfaceElevated = Color(0xFF14141A)
val VaultCard = Color(0xFF101015)
val VaultFieldBg = Color(0xFF040406)
val VaultBorder = Color(0xFF24242E)
val VaultTrack = Color(0xFF1E1E26)

// Primary Violet Accent (Reference High Dark) + Mint Positive Accent
val VioletAccent = Color(0xFF7852D9)
val VioletText = Color(0xFFAB91F7)
val VioletContainer = Color(0xFF2B1F4E)

val ElectricMint = Color(0xFF4CC38A)
val ElectricMintDark = Color(0xFF1B3327)
val ElectricMintMuted = Color(0xFF255941)

val CoolSapphire = Color(0xFF3987E5)
val CoolSapphireDark = Color(0xFF152945)

val WarmAmber = Color(0xFFE0A030)
val WarmAmberDark = Color(0xFF382C15)

val CoralCrimson = Color(0xFFFF7B72)
val CoralCrimsonDark = Color(0xFF3B2123)

val SoftViolet = Color(0xFF9085E9)
val CyanMist = Color(0xFF38BDF8)
val RoseGold = Color(0xFFE66767)

val TextPrimary = Color(0xFFE6E6EA)
val TextSecondary = Color(0xFFA3A3AE)
val TextTertiary = Color(0xFF72727E)

// Light mode palette
val LightBg = Color(0xFFF6F7F8)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE9EAEC)
val LightPrimary = Color(0xFF6C46CC)
val LightSecondary = Color(0xFF2A78D6)
val LightTertiary = Color(0xFFB86E00)
val LightError = Color(0xFFC0301F)

val ChartSlicePalette = listOf(
  Color(0xFF3987E5),
  Color(0xFF199E70),
  Color(0xFFC98500),
  Color(0xFF008300),
  Color(0xFF9085E9),
  Color(0xFFE66767),
)

val ChartOtherSlice = Color(0xFF7A7A7A)

// Semantic category colors requested across charts & ledger UI
val IncomeGreen = ElectricMint
val ExpenseRed = CoralCrimson
val LoanBlue = CoolSapphire
val InvestmentYellow = Color(0xFFFACC15)

fun categoryTypeColor(type: com.example.data.local.CategoryType?): Color? = when (type) {
  com.example.data.local.CategoryType.INCOME -> IncomeGreen
  com.example.data.local.CategoryType.EXPENSE -> ExpenseRed
  com.example.data.local.CategoryType.LOAN -> LoanBlue
  com.example.data.local.CategoryType.INVESTMENT -> InvestmentYellow
  com.example.data.local.CategoryType.INSURANCE -> CyanMist
  com.example.data.local.CategoryType.TRANSFER, null -> null
}
