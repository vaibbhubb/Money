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
    val monthlyIncomeInr: Double = 60000.0,
    val monthlySavingsGoalInr: Double = 15000.0,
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
    val alertChannel: String = "Gmail Sync",
    val sortOrder: Int = 0,
    val lastSyncedMessageId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun kind(): AccountKind = AccountKind.fromRaw(accountKind)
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

data class DefaultAccountSeed(
    val id: String,
    val bankName: String,
    val accountName: String,
    val accountKind: AccountKind,
    val creditLimitInr: Double,
    val alertChannel: String,
    val sortOrder: Int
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

val USER_BANK_ACCOUNT_SEEDS: List<DefaultAccountSeed> = listOf(
    DefaultAccountSeed(
        id = "kotak_savings",
        bankName = "Kotak Bank",
        accountName = "Kotak Savings",
        accountKind = AccountKind.SAVINGS,
        creditLimitInr = 0.0,
        alertChannel = "Gmail Sync",
        sortOrder = 0
    ),
    DefaultAccountSeed(
        id = "kotak_credit_card",
        bankName = "Kotak Bank",
        accountName = "Kotak Credit Card",
        accountKind = AccountKind.CREDIT_CARD,
        creditLimitInr = 100000.0,
        alertChannel = "Gmail Sync",
        sortOrder = 1
    ),
    DefaultAccountSeed(
        id = "slice_bank",
        bankName = "Slice",
        accountName = "Slice Bank",
        accountKind = AccountKind.BANK,
        creditLimitInr = 0.0,
        alertChannel = "Gmail Sync",
        sortOrder = 2
    ),
    DefaultAccountSeed(
        id = "slice_savings",
        bankName = "Slice",
        accountName = "Slice Savings",
        accountKind = AccountKind.SAVINGS,
        creditLimitInr = 0.0,
        alertChannel = "Gmail Sync",
        sortOrder = 3
    ),
    DefaultAccountSeed(
        id = "pnb_savings",
        bankName = "Punjab National Bank",
        accountName = "PNB Savings",
        accountKind = AccountKind.SAVINGS,
        creditLimitInr = 0.0,
        alertChannel = "Gmail Only",
        sortOrder = 4
    )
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
