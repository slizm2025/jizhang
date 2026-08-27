package com.example.jizhang.ui.theme

import androidx.compose.ui.graphics.Color

// 茶园账本 — 清新绿系：茶叶、新芽、露水纸，而不是 iOS 蓝或霓虹绿
val TeaLeaf = Color(0xFF2F7A4B)
val TeaLeafBright = Color(0xFF3D9A5F)
val YoungShoot = Color(0xFF5EA66A)
val Celadon = Color(0xFF3D8B7A)
val DewPaper = Color(0xFFEEF5EF)
val Porcelain = Color(0xFFFBFDFB)
val MossVein = Color(0xFFD7E8DC)
val MossInk = Color(0xFF1C3326)
val QuietSage = Color(0xFF6B8574)
val MistSage = Color(0xFFA8BDB0)

val ForestNight = Color(0xFF0F1A14)
val Canopy = Color(0xFF1A2A21)
val Understory = Color(0xFF24362C)
val Moonleaf = Color(0xFF7CBC8A)
val DewLabel = Color(0xFFE8F2EA)
val QuietMoon = Color(0xFF8AA394)

// 优化后的陶土珊瑚与新芽绿：提升在浅底下的对比度与易读性
val ClayCoral = Color(0xFFD46252) // 略微加深，达到小字清晰度标准
val ClayCoralBright = Color(0xFFE87E70)
val HoneyAmber = Color(0xFFD9963D)

// 记账业务专属色 (支出/收入/不计入/预算)
val ExpenseRed = ClayCoral
val IncomeGreen = TeaLeaf // 列表小字收入使用主茶叶绿保证对比度；大图表可使用 YoungShoot
val IncomeGreenBright = YoungShoot
val ExcludeGray = QuietSage

val BudgetGreen = TeaLeaf
val BudgetYellow = HoneyAmber
val BudgetRed = ClayCoral

// 兼容旧调用名：映射到茶园色，避免散落的系统蓝/系统绿
val AppleBlue = TeaLeaf
val AppleBlueDark = Moonleaf
val AppleIndigo = Celadon
val ApplePurple = Color(0xFF7A6B9A)
val ApplePink = Color(0xFFD67A8C)

val AppleGreen = YoungShoot
val AppleGreenDark = Moonleaf
val AppleRed = ClayCoral
val AppleRedDark = ClayCoralBright
val AppleOrange = HoneyAmber
val AppleYellow = Color(0xFFE8C35A)
val AppleMint = Color(0xFF6DB8A8)
val AppleTeal = Celadon
val AppleCyan = Color(0xFF5BA8B5)

val AppleSystemBackground = DewPaper
val AppleSecondaryBackground = Porcelain
val AppleTertiaryBackground = MossVein
val AppleLabelPrimary = MossInk
val AppleLabelSecondary = QuietSage
val AppleLabelTertiary = MistSage

val AppleDarkSystemBackground = ForestNight
val AppleDarkSecondaryBackground = Canopy
val AppleDarkTertiaryBackground = Understory
val AppleDarkLabelPrimary = DewLabel
val AppleDarkLabelSecondary = QuietMoon
val AppleDarkLabelTertiary = Color(0xFF4A6354)
