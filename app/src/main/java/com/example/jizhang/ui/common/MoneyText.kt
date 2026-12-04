package com.example.jizhang.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.theme.ExcludeGray
import com.example.jizhang.ui.theme.ExpenseRed
import com.example.jizhang.ui.theme.IncomeGreen
import com.example.jizhang.util.Money

private val AppleNumberEase = CubicBezierEasing(0.25f, 1.0f, 0.5f, 1.0f)

@Composable
fun MoneyText(
    amountCents: Long,
    type: Int? = null,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    fontWeight: FontWeight? = null,
    showSign: Boolean = true,
    animateOnChange: Boolean = true
) {
    val isNegative = amountCents < 0L
    val absFormatted = Money.formatCents(kotlin.math.abs(amountCents))
    val (sign, color) = when (type) {
        RecordType.EXPENSE -> Pair("-", ExpenseRed)
        RecordType.INCOME -> Pair("+", IncomeGreen)
        RecordType.EXCLUDE -> Pair("", ExcludeGray)
        else -> Pair(if (isNegative) "-" else "", Color.Unspecified)
    }

    val displayText = when {
        showSign && sign.isNotEmpty() -> "$sign¥$absFormatted"
        isNegative -> "-¥$absFormatted"
        else -> "¥$absFormatted"
    }
    val isReducedMotion = LocalReducedMotion.current

    val tabularStyle = style.copy(fontFeatureSettings = "tnum")

    if (!animateOnChange || isReducedMotion) {
        Text(
            text = displayText,
            modifier = modifier,
            style = tabularStyle,
            fontWeight = fontWeight,
            color = if (color != Color.Unspecified) color else style.color
        )
    } else {
        AnimatedContent(
            targetState = displayText,
            transitionSpec = {
                (slideInVertically(
                    initialOffsetY = { height -> (height * 0.45f).toInt() },
                    animationSpec = tween(durationMillis = 320, easing = AppleNumberEase)
                ) + fadeIn(
                    animationSpec = tween(durationMillis = 240)
                )).togetherWith(
                    slideOutVertically(
                        targetOffsetY = { height -> -(height * 0.45f).toInt() },
                        animationSpec = tween(durationMillis = 280, easing = AppleNumberEase)
                    ) + fadeOut(
                        animationSpec = tween(durationMillis = 200)
                    )
                )
            },
            label = "MoneyTextRollAnimation"
        ) { text ->
            Text(
                text = text,
                modifier = modifier,
                style = tabularStyle,
                fontWeight = fontWeight,
                color = if (color != Color.Unspecified) color else style.color
            )
        }
    }
}

/**
 * Apple 风格主金额数字滚动组件 (用于仪表盘、总支出等大号核心数字)
 */
@Composable
fun AnimatedAmountDisplay(
    amountCents: Long,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontFamily: FontFamily? = null,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified
) {
    val formatted = Money.formatCentsPlain(amountCents)
    val isReducedMotion = LocalReducedMotion.current

    if (isReducedMotion) {
        Text(
            text = formatted,
            fontSize = fontSize,
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            color = color,
            letterSpacing = letterSpacing,
            modifier = modifier
        )
    } else {
        AnimatedContent(
            targetState = formatted,
            transitionSpec = {
                (slideInVertically(
                    initialOffsetY = { height -> (height * 0.45f).toInt() },
                    animationSpec = tween(durationMillis = 360, easing = AppleNumberEase)
                ) + fadeIn(
                    animationSpec = tween(durationMillis = 260)
                )).togetherWith(
                    slideOutVertically(
                        targetOffsetY = { height -> -(height * 0.45f).toInt() },
                        animationSpec = tween(durationMillis = 300, easing = AppleNumberEase)
                    ) + fadeOut(
                        animationSpec = tween(durationMillis = 220)
                    )
                )
            },
            label = "AnimatedAmountRoll"
        ) { text ->
            Text(
                text = text,
                fontSize = fontSize,
                fontFamily = fontFamily,
                fontWeight = fontWeight,
                color = color,
                letterSpacing = letterSpacing,
                modifier = modifier
            )
        }
    }
}
