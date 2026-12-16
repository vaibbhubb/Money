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


internal fun shouldApplyGmailBalance(
    alertTimeMillis: Long,
    trustedImportTimeMillis: Long?,
    lastAccountWriteMillis: Long?,
    untouchedAccount: Boolean
): Boolean {
    if (alertTimeMillis <= 0L) return false
    val lowerBound = trustedImportTimeMillis ?: if (untouchedAccount) null else lastAccountWriteMillis
    return lowerBound == null || alertTimeMillis > lowerBound
}

internal const val MANUAL_DELTA_PREFIX = "money-manual-delta-v1:"

internal fun manualDeltaTag(before: Double, after: Double): String =
    MANUAL_DELTA_PREFIX + (after - before)

internal fun reversedManualBalance(
    currentBalance: Double,
    metadata: String?,
    noNewerAccountWrite: Boolean
): Double? {
    if (!noNewerAccountWrite || !currentBalance.isFinite() || metadata?.startsWith(MANUAL_DELTA_PREFIX) != true) return null
    val appliedDelta = metadata.removePrefix(MANUAL_DELTA_PREFIX).toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    return (currentBalance - appliedDelta).takeIf { it in -10_000_000.0..100_000_000.0 }
}
