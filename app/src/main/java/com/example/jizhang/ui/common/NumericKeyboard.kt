package com.example.jizhang.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun NumericKeyboard(
    amountInput: String,
    onInputChanged: (String) -> Unit,
    onConfirm: () -> Unit,
    isMinimized: Boolean = false,
    onToggleMinimize: () -> Unit = {},
    categoryHint: String? = null,
    categoryLeadingIcon: (@Composable () -> Unit)? = null,
    applyBackgroundAndInsets: Boolean = true,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf("7", "8", "9", "+"),
        listOf("4", "5", "6", "-"),
        listOf("1", "2", "3", "del"),
        listOf(".", "0", "clear", "ok")
    )

    // 计算是否有正在输入的表达式（如 10+5）
    val isExpression = amountInput.contains('+') || amountInput.contains('-')
    val evaluatedValue = if (isExpression) evaluateSimpleExpression(amountInput) else null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (applyBackgroundAndInsets) {
                    Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .navigationBarsPadding()
                } else {
                    Modifier
                }
            )
    ) {
        // 键盘顶部实时金额与计算结果条（视线聚焦区，展开和收起均醒目展示）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧：当前分类胶囊与计算式提示
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                if (categoryLeadingIcon != null) {
                    categoryLeadingIcon()
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = categoryHint ?: "支出",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 中间/右侧：键盘实时输入大字号金额与计算结果
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "¥",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = amountInput,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (evaluatedValue != null && evaluatedValue != amountInput) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "= ¥$evaluatedValue",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 折叠/展开控制手柄按钮（补齐舒适触控热区）
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 38.dp, minHeight = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .appleClickable(role = Role.Button, pressedScale = 0.92f) {
                        onToggleMinimize()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isMinimized) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isMinimized) "展开键盘" else "最小化键盘",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // 展开模式下的完整数字按键面板
        AnimatedVisibility(
            visible = !isMinimized,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
            ) {
                for (row in rows) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.5.dp)
                    ) {
                        for (key in row) {
                            AppleKeypadButton(
                                key = key,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 3.5.dp),
                                onClick = {
                                    handleKeyPress(key, amountInput, onInputChanged, onConfirm)
                                }
                            )
                        }
                    }
                }
            }
        }

        // 最小化模式下的紧凑操作条（快速确认、展开）
        AnimatedVisibility(
            visible = isMinimized,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                            onToggleMinimize()
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "点击展开键盘输入金额",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Box(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                            val evaluated = evaluateSimpleExpression(amountInput)
                            onInputChanged(evaluated)
                            onConfirm()
                        }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "完成",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleKeypadButton(
    key: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val isOk = key == "ok"
    val isOp = key == "+" || key == "-"
    val isClear = key == "clear"

    val bgColor = when {
        isOk -> MaterialTheme.colorScheme.primary
        isOp -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }

    val textColor = when {
        isOk -> MaterialTheme.colorScheme.onPrimary
        isOp -> MaterialTheme.colorScheme.primary
        isClear -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .height(50.dp)
            .shadow(
                elevation = if (isOk) 3.dp else 1.dp,
                shape = RoundedCornerShape(12.dp),
                clip = false
            )
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .appleClickable(
                pressedScale = 0.93f,
                role = Role.Button
            ) {
                // Apple Multimodal 规范：仅在关键决策动作（确认完成、清空）时触发触觉反馈，避免普通打字时持续震动造成干扰
                if (isOk || isClear) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        when (key) {
            "del" -> Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "删除",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(2.dp)
            )
            "ok" -> Text(
                text = "完成",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                letterSpacing = (-0.2).sp
            )
            "clear" -> Text(
                text = "C",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            else -> Text(
                text = key,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                letterSpacing = (-0.3).sp
            )
        }
    }
}

internal fun handleKeyPress(
    key: String,
    current: String,
    onInputChanged: (String) -> Unit,
    onConfirm: () -> Unit
) {
    when (key) {
        "ok" -> {
            val evaluated = evaluateSimpleExpression(current)
            onInputChanged(evaluated)
            onConfirm()
        }
        "clear" -> onInputChanged("0")
        "del" -> {
            if (current.length <= 1) {
                onInputChanged("0")
            } else {
                onInputChanged(current.dropLast(1))
            }
        }
        "+", "-" -> {
            if (current.isNotEmpty() && (current.last() == '+' || current.last() == '-')) {
                onInputChanged(current.dropLast(1) + key)
            } else {
                onInputChanged(current + key)
            }
        }
        "." -> {
            val lastPart = current.split('+', '-').lastOrNull() ?: ""
            if (!lastPart.contains('.')) {
                onInputChanged(current + ".")
            }
        }
        else -> {
            if (current == "0") {
                onInputChanged(key)
            } else {
                val lastPart = current.split('+', '-').lastOrNull() ?: ""
                if (lastPart.contains('.')) {
                    val decimals = lastPart.substringAfter('.')
                    if (decimals.length < 2) {
                        onInputChanged(current + key)
                    }
                } else {
                    if (lastPart.length < 9) {
                        onInputChanged(current + key)
                    }
                }
            }
        }
    }
}

internal fun evaluateSimpleExpression(input: String): String {
    if (input.isEmpty()) return "0"
    val clean = if (input.last() == '+' || input.last() == '-') input.dropLast(1) else input
    if (clean.isEmpty()) return "0"

    val tokens = mutableListOf<String>()
    var currentToken = StringBuilder()

    for (ch in clean) {
        if (ch == '+' || ch == '-') {
            if (currentToken.isNotEmpty()) {
                tokens.add(currentToken.toString())
                currentToken = StringBuilder()
            }
            tokens.add(ch.toString())
        } else {
            currentToken.append(ch)
        }
    }
    if (currentToken.isNotEmpty()) {
        tokens.add(currentToken.toString())
    }

    if (tokens.isEmpty()) return "0"

    try {
        var total: BigDecimal
        var i: Int
        when (tokens[0]) {
            "-" -> {
                total = (tokens.getOrNull(1)?.toBigDecimalOrNull() ?: BigDecimal.ZERO).negate()
                i = 2
            }
            "+" -> {
                total = tokens.getOrNull(1)?.toBigDecimalOrNull() ?: BigDecimal.ZERO
                i = 2
            }
            else -> {
                total = tokens[0].toBigDecimalOrNull() ?: BigDecimal.ZERO
                i = 1
            }
        }
        while (i < tokens.size) {
            val op = tokens[i]
            val nextVal = if (i + 1 < tokens.size) tokens[i + 1].toBigDecimalOrNull() ?: BigDecimal.ZERO else BigDecimal.ZERO
            if (op == "+") {
                total += nextVal
            } else if (op == "-") {
                total -= nextVal
            }
            i += 2
        }

        return total.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString()
    } catch (_: Exception) {
        return clean
    }
}
