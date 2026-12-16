package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyAmountInputTest {
    @Test
    fun balanceAndLimitPrefillRetainPaise() {
        assertEquals("1234.56", formatMoneyInput(1234.56))
        assertEquals("-12.5", formatMoneyInput(-12.5))
        assertEquals("0", formatMoneyInput(0.0))
        assertEquals(1234.56, parseMoneyInput(formatMoneyInput(1234.56))!!, 0.0)
    }

    @Test
    fun parsesSignedBalancesButRejectsSignedExpenseAndLimitInput() {
        assertEquals(-12.5, parseMoneyInput(" -12.50 ", allowNegative = true)!!, 0.0)
        assertNull(parseMoneyInput("-12.50"))
        assertEquals(0.0, parseMoneyInput("0")!!, 0.0)
    }

    @Test
    fun invalidOrAmbiguousInputIsNotReinterpreted() {
        for (value in listOf("", "NaN", "Infinity", "1e5", "1,23", "1.2.3", "₹120", "9".repeat(400))) {
            assertNull(value, parseMoneyInput(value))
        }
    }
}
