package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class AccountKind(val label: String) {
    SAVINGS("Savings A/c"),
    BANK("Bank A/c"),
    CASH("Cash"),
    CREDIT_CARD("Credit Card");

    companion object {
        fun fromRaw(raw: String?): AccountKind =
            entries.firstOrNull { it.name == raw } ?: SAVINGS
    }
}

enum class TransactionDirection {
    DEBIT,
    CREDIT;

    companion object {
        fun fromRaw(raw: String?): TransactionDirection =
            entries.firstOrNull { it.name == raw } ?: DEBIT
    }
}

enum class TransactionSource {
    GMAIL,
    MANUAL;

    companion object {
        fun fromRaw(raw: String?): TransactionSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class CoachVerdict(val badgeLabel: String) {
    GOOD_TO_GO("Good to Go"),
    CAUTION("Thoda Soch Lo"),
    HOLD_OFF("Skip / Ruk Jaao");

    companion object {
        fun fromRaw(raw: String?): CoachVerdict? =
            entries.firstOrNull { it.name == raw }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfileSettings(
    @DocumentId val id: String = "profile",
    val userId: String = "",
    val monthlyIncomeInr: Double = 0.0,
    val monthlySavingsGoalInr: Double = 0.0,
    val categories: List<String> = DEFAULT_CATEGORIES,
    val gmailConnected: Boolean = false,
    val lastGmailSyncAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BankAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bankName: String = "",
    val accountName: String = "",
    val accountKind: String = AccountKind.SAVINGS.name,
    val balanceInr: Double = 0.0,
    val creditLimitInr: Double = 0.0,
    val alertChannel: String = "Manual",
    val sortOrder: Int = 0,
    val lastSyncedMessageId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun kind(): AccountKind = if (accountKind == AccountKind.BANK.name && alertChannel == MANUAL_CASH_CHANNEL) {
        AccountKind.CASH
    } else AccountKind.fromRaw(accountKind)
    fun isLiquid(): Boolean = kind() != AccountKind.CREDIT_CARD
}

@Keep
@IgnoreExtraProperties
data class BankTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val bankName: String = "",
    val accountName: String = "",
    val amountInr: Double = 0.0,
    val direction: String = TransactionDirection.DEBIT.name,
    val merchant: String = "",
    val category: String = "Uncategorized",
    val userNote: String = "",
    val needsClarification: Boolean = false,
    val clarificationPrompt: String = "",
    val source: String = TransactionSource.MANUAL.name,
    val sourceMessageId: String? = null,
    val emailSnippet: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun txDirection(): TransactionDirection = TransactionDirection.fromRaw(direction)
    fun txSource(): TransactionSource = TransactionSource.fromRaw(source)
}

@Keep
@IgnoreExtraProperties
data class CoachMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "COACH",
    val text: String = "",
    val verdict: String? = null,
    val linkedTransactionId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedVerdict(): CoachVerdict? = CoachVerdict.fromRaw(verdict)
}

internal const val MANUAL_CASH_CHANNEL = "Manual cash"

val LEGACY_GMAIL_ACCOUNT_IDS: Set<String> = setOf(
    "kotak_savings", "kotak_credit_card", "slice_bank", "slice_savings", "pnb_savings"
)

val DEFAULT_CATEGORIES: List<String> = listOf(
    "Skin Care",
    "Gym",
    "Food & Dining",
    "Groceries",
    "Bills & Recharges",
    "Shopping",
    "Travel",
    "Health",
    "Subscriptions",
    "Transfer",
    "Salary & Income"
)



fun formatInr(amount: Double, showDecimals: Boolean = false): String {
    val locale = Locale("en", "IN")
    val formatter = NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = if (showDecimals) 2 else 0
        minimumFractionDigits = if (showDecimals) 2 else 0
    }
    val prefix = if (amount < 0) "-₹" else "₹"
    return "$prefix${formatter.format(abs(amount))}"
}

fun formatShortDate(epochMillis: Long): String {
    val formatter = SimpleDateFormat("dd MMM, hh:mm a", Locale("en", "IN"))
    return formatter.format(Date(epochMillis))
}

fun formatRelativeSyncTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "Not synced yet"
    val formatter = SimpleDateFormat("dd MMM, hh:mm a", Locale("en", "IN"))
    return "Synced ${formatter.format(timestamp.toDate())}"
}
