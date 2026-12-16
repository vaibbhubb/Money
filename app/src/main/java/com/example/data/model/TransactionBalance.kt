package com.example.data.model

internal fun balanceAfterTransaction(
    currentBalance: Double,
    accountKind: AccountKind,
    direction: TransactionDirection,
    amountInr: Double,
    reportedBalanceInr: Double?,
    adjustIfUnreported: Boolean
): Double? {
    require(amountInr.isFinite() && amountInr > 0.0) { "Amount must be positive." }
    require(currentBalance.isFinite() && reportedBalanceInr?.isFinite() != false) { "Balance must be valid." }
    val balance = when {
        reportedBalanceInr != null -> reportedBalanceInr
        !adjustIfUnreported -> return null
        accountKind == AccountKind.CREDIT_CARD -> {
            if (direction == TransactionDirection.DEBIT) currentBalance + amountInr
            else (currentBalance - amountInr).coerceAtLeast(0.0)
        }
        direction == TransactionDirection.DEBIT -> currentBalance - amountInr
        else -> currentBalance + amountInr
    }
    return balance.coerceIn(-10_000_000.0, 100_000_000.0)
}
