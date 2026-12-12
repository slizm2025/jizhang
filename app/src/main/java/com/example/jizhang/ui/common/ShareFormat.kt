package com.example.jizhang.ui.common

import java.util.Locale

internal fun formatShare(percent: Double, locale: Locale = Locale.getDefault()): String = when {
    percent > 0 && percent < 0.1 -> String.format(locale, "<%.1f%%", 0.1)
    percent % 1.0 == 0.0 -> String.format(locale, "%.0f%%", percent)
    else -> String.format(locale, "%.1f%%", percent)
}
