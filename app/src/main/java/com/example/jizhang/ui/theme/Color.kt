package com.example.jizhang.ui.theme

import androidx.compose.ui.graphics.Color

// 素雅茶笺 — 极简温润的高级纸面色调：低饱和雾绿底 + 纯净瓷白卡片 + 深翠茶墨
val TeaLeaf = Color(0xFF266A46)
val TeaLeafBright = Color(0xFF34875B)
val YoungShoot = Color(0xFF4F9A66)
val Celadon = Color(0xFF3C7A72)
val DewPaper = Color(0xFFF4F6F4)      // 极轻盈的晨雾纸底，留白更通透
val Porcelain = Color(0xFFFFFFFF)     // 纯净瓷白卡片，与底色形成清脆柔和的层次
val MossVein = Color(0xFFEAF0EC)      // 极淡苔藓灰绿，作为克制的胶囊/轨道底色
val MossInk = Color(0xFF16241C)       // 深邃墨绿黑，阅读清晰且有温润纸感
val QuietSage = Color(0xFF54665C)     // 静谧灰绿次级文字（浅色纸底稳过 WCAG AA 4.5:1）
val MistSage = Color(0xFF8B9C93)      // 浅雾辅助文字

val ForestNight = Color(0xFF0E1511)
val Canopy = Color(0xFF17211B)
val Understory = Color(0xFF223028)
val Moonleaf = Color(0xFF7CC292)
val DewLabel = Color(0xFFE9F1EC)
val QuietMoon = Color(0xFF8CA396)

// 语义金融色：克制而清晰的陶土红、深茶绿、暖琥珀
val ClayCoral = Color(0xFFC85549)
val ClayCoralBright = Color(0xFFE57B6F)
val HoneyAmber = Color(0xFFC98A32)
val HoneyAmberBright = Color(0xFFE5B567)

// 深色模式柔光图标徽章底色（避免深色下出现亮白粉彩方块）
val DarkIconMint = Color(0xFF1C3125)
val DarkIconWarm = Color(0xFF2F2719)
val DarkIconSky = Color(0xFF1B2A35)
val DarkIconCoral = Color(0xFF33201E)
val DarkIconLavender = Color(0xFF282334)
val DarkIconCream = Color(0xFF282722)

// 记账业务专属色 (支出/收入/不计入/预算)
val ExpenseRed = ClayCoral
val IncomeGreen = TeaLeaf
val IncomeGreenBright = YoungShoot
val ExcludeGray = QuietSage

val BudgetGreen = TeaLeaf
val BudgetYellow = HoneyAmber
val BudgetRed = ClayCoral

// 兼容旧调用名：映射到素雅茶笺色系
val AppleBlue = TeaLeaf
val AppleBlueDark = Moonleaf
val AppleIndigo = Celadon
val ApplePurple = Color(0xFF736694)
val ApplePink = Color(0xFFCC7183)

val AppleGreen = YoungShoot
val AppleGreenDark = Moonleaf
val AppleRed = ClayCoral
val AppleRedDark = ClayCoralBright
val AppleOrange = HoneyAmber
val AppleYellow = Color(0xFFE0BA55)
val AppleMint = Color(0xFF61AC9E)
val AppleTeal = Celadon
val AppleCyan = Color(0xFF549CA8)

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
