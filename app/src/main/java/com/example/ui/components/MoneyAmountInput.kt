package com.example.ui.components

import java.math.BigDecimal

private val MoneyAmount = Regex("""-?(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)""")

internal fun formatMoneyInput(value: Double): String =
    if (value.isFinite()) BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() else ""

internal fun parseMoneyInput(text: String, allowNegative: Boolean = false): Double? {
    val value = text.trim()
    if (!MoneyAmount.matches(value) || (!allowNegative && value.startsWith('-'))) return null
    return value.toDoubleOrNull()?.takeIf { it.isFinite() }
}
