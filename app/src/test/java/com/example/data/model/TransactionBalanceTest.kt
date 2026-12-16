package com.example.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TransactionBalanceTest {
    @Test
    fun successiveTransactionsAccumulateFromLatestBalance() {
        val afterFirst = balanceAfterTransaction(1000.0, AccountKind.SAVINGS, TransactionDirection.DEBIT, 100.0, null, true)
        val afterSecond = balanceAfterTransaction(afterFirst!!, AccountKind.SAVINGS, TransactionDirection.DEBIT, 50.0, null, true)
        assertEquals(850.0, afterSecond)
        assertEquals(875.0, balanceAfterTransaction(afterSecond!!, AccountKind.SAVINGS, TransactionDirection.CREDIT, 25.0, null, true))
    }

    @Test
    fun cardPurchasesIncreaseAmountOwedAndPaymentReducesIt() {
        assertEquals(250.0, balanceAfterTransaction(200.0, AccountKind.CREDIT_CARD, TransactionDirection.DEBIT, 50.0, null, true))
        assertEquals(160.0, balanceAfterTransaction(200.0, AccountKind.CREDIT_CARD, TransactionDirection.CREDIT, 40.0, null, true))
        assertEquals(0.0, balanceAfterTransaction(20.0, AccountKind.CREDIT_CARD, TransactionDirection.CREDIT, 50.0, null, true))
    }

    @Test
    fun explicitReportedBalanceWinsAndUpdatesCanBeDisabled() {
        assertEquals(750.0, balanceAfterTransaction(1000.0, AccountKind.SAVINGS, TransactionDirection.DEBIT, 50.0, 750.0, true))
        assertNull(balanceAfterTransaction(1000.0, AccountKind.SAVINGS, TransactionDirection.DEBIT, 50.0, null, false))
    }

    @Test
    fun invalidNumbersCannotBeWrittenAsBalances() {
        assertThrows(IllegalArgumentException::class.java) {
            balanceAfterTransaction(1000.0, AccountKind.SAVINGS, TransactionDirection.DEBIT, 50.0, Double.NaN, true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            balanceAfterTransaction(1000.0, AccountKind.SAVINGS, TransactionDirection.DEBIT, Double.POSITIVE_INFINITY, null, true)
        }
    }
    @Test
    fun oldOrSameTimeAlertsCannotOverwriteANewerImportedBalance() {
        org.junit.Assert.assertFalse(shouldApplyGmailBalance(100L, 200L, 500L, false))
        org.junit.Assert.assertFalse(shouldApplyGmailBalance(200L, 200L, 500L, false))
        org.junit.Assert.assertTrue(shouldApplyGmailBalance(250L, 200L, 500L, false))
    }

    @Test
    fun manualOrLegacyBalanceUsesAccountWriteTimeButUntouchedAccountCanImportHistory() {
        org.junit.Assert.assertFalse(shouldApplyGmailBalance(100L, null, 200L, false))
        org.junit.Assert.assertTrue(shouldApplyGmailBalance(250L, null, 200L, false))
        org.junit.Assert.assertTrue(shouldApplyGmailBalance(100L, null, 200L, true))
        org.junit.Assert.assertFalse(shouldApplyGmailBalance(0L, null, null, true))
    }
    @Test
    fun reversingLatestManualDeltaRestoresPriorBalanceIncludingCardFloor() {
        val tag = manualDeltaTag(20.0, 0.0)
        assertEquals(20.0, reversedManualBalance(0.0, tag, noNewerAccountWrite = true))
        assertEquals(100.0, reversedManualBalance(75.0, manualDeltaTag(100.0, 75.0), true))
    }

    @Test
    fun neverReverseOlderLegacyOrMalformedProvenance() {
        val tag = manualDeltaTag(100.0, 75.0)
        assertNull(reversedManualBalance(90.0, tag, noNewerAccountWrite = false))
        assertNull(reversedManualBalance(75.0, null, noNewerAccountWrite = true))
        assertNull(reversedManualBalance(75.0, MANUAL_DELTA_PREFIX + "NaN", noNewerAccountWrite = true))
    }
}
