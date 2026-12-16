package com.example.data.ai

import android.util.Log
import com.example.data.model.AccountKind
import com.example.data.model.BankAccount
import com.example.data.model.BankTransaction
import com.example.data.model.CoachMessage
import com.example.data.model.CoachVerdict
import com.example.data.model.TransactionDirection
import com.example.data.model.UserProfileSettings
import com.example.data.model.formatInr
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "MoneyAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ParsedBankEmail(
    val isBankTransaction: Boolean,
    val accountId: String,
    val amountInr: Double,
    val direction: TransactionDirection,
    val merchant: String,
    val suggestedCategory: String,
    val needsClarification: Boolean,
    val clarificationPrompt: String,
    val reportedBalanceInr: Double?
)

data class CoachCategoryAction(
    val transactionId: String,
    val category: String,
    val userNote: String
)

data class CoachTurnResult(
    val replyText: String,
    val verdict: CoachVerdict?,
    val categoryActions: List<CoachCategoryAction>,
    val newCategoriesToSave: List<String>
)

class MoneyAiRepository {

    private val emailParserSchema = Schema.obj(
        properties = mapOf(
            "isBankTransaction" to Schema.boolean(description = "True only if this email is an actual debit, credit, UPI, card spend, or payment alert (not promo/OTP)."),
            "accountId" to Schema.enumeration(
                values = listOf(
                    "kotak_savings",
                    "kotak_credit_card",
                    "slice_bank",
                    "slice_savings",
                    "pnb_savings",
                    "unknown"
                ),
                description = "Exact user account ID, or unknown if the account cannot be identified from the alert."
            ),
            "amountInr" to Schema.double(description = "Transaction amount in INR (> 0). Use 0 if not a bank transaction."),
            "direction" to Schema.enumeration(
                values = listOf("DEBIT", "CREDIT"),
                description = "DEBIT if money was spent/debited, CREDIT if money was received/credited/refunded."
            ),
            "merchant" to Schema.string(description = "Concise merchant, payee, or UPI description (max 80 chars)."),
            "suggestedCategory" to Schema.string(description = "Best matching category from user categories or Uncategorized if unclear."),
            "needsClarification" to Schema.boolean(description = "True if the expense purpose is ambiguous (e.g., person-to-person UPI, generic transfer, or unclear debit) so the app should ask the user in Hinglish."),
            "clarificationPrompt" to Schema.string(description = "Short friendly Hinglish question if needsClarification is true (e.g., 'Ye ₹1,700 UPI kharcha kaha gya? Skin care, gym ya kuch aur?'). Empty string if clear."),
            "hasReportedBalance" to Schema.boolean(description = "True if the email explicitly states the updated available balance or credit card outstanding."),
            "reportedBalanceInr" to Schema.double(description = "Updated available balance in INR if explicitly stated in the email, else 0.")
        )
    )

    private val coachSchema = Schema.obj(
        properties = mapOf(
            "replyText" to Schema.string(description = "Warm, concise friendly Hinglish coaching reply grounded in the user's real INR balances across their own accounts, spend breakdown, and savings goal."),
            "verdict" to Schema.enumeration(
                values = listOf("NONE", "GOOD_TO_GO", "CAUTION", "HOLD_OFF"),
                description = "Set GOOD_TO_GO, CAUTION, or HOLD_OFF whenever the user asks whether they can spend/buy something or checks balance before paying; otherwise NONE."
            ),
            "categorizationUpdates" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "transactionId" to Schema.string(description = "Exact transactionId from the provided pending/recent list."),
                        "category" to Schema.string(description = "Category name such as Skin Care, Gym, Food & Dining, Groceries, Shopping, Bills & Recharges, Travel, etc."),
                        "userNote" to Schema.string(description = "Short clean summary note of what the user said this spend went toward.")
                    )
                ),
                description = "Any transactions the user just explained or categorized in their message (e.g. 'ye 1700 skin care pe gya'). Empty list if none."
            ),
            "newCategories" to Schema.array(
                items = Schema.string(),
                description = "Any brand-new custom category names the user introduced that are not yet in their existing category list."
            )
        )
    )

    private fun parserConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = emailParserSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun coachConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = coachSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryParserModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = parserConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackParserModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = parserConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = coachConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(COACH_SYSTEM_PROMPT)
            }
        )
    }

    private val fallbackCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = coachConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(COACH_SYSTEM_PROMPT)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun parseBankEmail(
        subject: String,
        sender: String,
        bodyText: String,
        existingCategories: List<String>
    ): Result<ParsedBankEmail> {
        return try {
            val prompt = buildString {
                appendLine("Analyze this Indian bank email and extract structured transaction data.")
                appendLine("User's 5 exact accounts:")
                appendLine("- kotak_savings: Kotak Mahindra Bank Savings Account")
                appendLine("- kotak_credit_card: Kotak Mahindra Bank Credit Card")
                appendLine("- slice_bank: Slice Bank Account")
                appendLine("- slice_savings: Slice Savings Account")
                appendLine("- pnb_savings: Punjab National Bank (PNB) Savings Account")
                appendLine()
                appendLine("User's existing categories: ${existingCategories.joinToString(", ")}")
                appendLine("Rules:")
                appendLine("1. Mark isBankTransaction=false for OTPs, promotional offers, newsletters, or password resets.")
                appendLine("2. If it is a debit to a person, generic UPI ID, or unclear merchant, set suggestedCategory='Uncategorized', needsClarification=true, and craft a short friendly Hinglish clarificationPrompt like 'Ye ₹1,700 ka kharcha kaha gya? Skin care, gym ya kuch aur?'.")
                appendLine("3. If the merchant clearly matches a category (e.g., Nykaa/Minimalist -> Skin Care, Cult/Gym -> Gym, Zomato/Swiggy -> Food & Dining), suggest that category.")
                appendLine("4. Do not guess the bank account. If the alert does not identify one of the accounts above, set accountId='unknown'.")
                appendLine()
                appendLine("From: $sender")
                appendLine("Subject: $subject")
                appendLine("Content:")
                appendLine(bodyText.take(1600))
            }

            val rawJson = runWithFallback(primaryParserModel, fallbackParserModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI parser returned empty response."))
            }

            val json = JSONObject(rawJson)
            val isTx = json.optBoolean("isBankTransaction", false)
            val amount = json.optDouble("amountInr", 0.0)
            val hasBal = json.optBoolean("hasReportedBalance", false)
            val reportedBal = if (hasBal) json.optDouble("reportedBalanceInr", Double.NaN).takeIf { it.isFinite() } else null

            Result.success(
                ParsedBankEmail(
                    isBankTransaction = isTx && amount > 0.0,
                    accountId = json.optString("accountId", "unknown"),
                    amountInr = amount,
                    direction = TransactionDirection.fromRaw(json.optString("direction", "DEBIT")),
                    merchant = json.optString("merchant", "Bank Transaction").ifBlank { "Bank Transaction" },
                    suggestedCategory = json.optString("suggestedCategory", "Uncategorized").ifBlank { "Uncategorized" },
                    needsClarification = json.optBoolean("needsClarification", false),
                    clarificationPrompt = json.optString("clarificationPrompt", ""),
                    reportedBalanceInr = reportedBal
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse bank email with Gemini", e)
            Result.failure(e)
        }
    }

    suspend fun askHinglishCoach(
        userMessage: String,
        accounts: List<BankAccount>,
        transactions: List<BankTransaction>,
        settings: UserProfileSettings?,
        recentHistory: List<CoachMessage>,
        focusedTransactionId: String? = null
    ): Result<CoachTurnResult> {
        return try {
            val liquidBalance = accounts.filter { it.isLiquid() }.sumOf { it.balanceInr }
            val ccDue = accounts.filter { it.kind() == AccountKind.CREDIT_CARD }.sumOf { it.balanceInr }

            val monthStartMillis = currentMonthStartMillis()
            val monthTxs = transactions.filter { it.occurredAtMillis >= monthStartMillis }
            val monthSpend = monthTxs
                .filter { it.txDirection() == TransactionDirection.DEBIT }
                .sumOf { it.amountInr }
            val monthIncome = monthTxs
                .filter { it.txDirection() == TransactionDirection.CREDIT }
                .sumOf { it.amountInr }

            val categoryTotals = monthTxs
                .filter { it.txDirection() == TransactionDirection.DEBIT }
                .groupBy { it.category }
                .mapValues { (_, list) -> list.sumOf { it.amountInr } }
                .entries
                .sortedByDescending { it.value }

            val pendingClarifications = transactions
                .filter { it.needsClarification || it.category.equals("Uncategorized", ignoreCase = true) }
                .take(8)

            val recentTxs = transactions.take(12)

            val contextPrompt = buildString {
                appendLine("=== LIVE USER FINANCIAL SNAPSHOT (INR) ===")
                appendLine("Total Liquid Balance (Savings, Bank, and Cash): ${formatInr(liquidBalance)}")
                appendLine("Total Credit Card Amount Owed: ${formatInr(ccDue)}")
                appendLine("Per-Account Breakdown:")
                if (accounts.isEmpty()) appendLine("- No accounts set up yet. Do not invent balances or recommend a specific account.")
                accounts.forEach { acc ->
                    if (acc.kind() == AccountKind.CREDIT_CARD) {
                        appendLine("- ${acc.accountName} (${acc.bankName}, Credit Card): Unbilled Due ${formatInr(acc.balanceInr)} / Limit ${formatInr(acc.creditLimitInr)}")
                    } else {
                        appendLine("- ${acc.accountName} (${acc.bankName}, ${acc.kind().label}): Balance ${formatInr(acc.balanceInr)}")
                    }
                }
                appendLine()
                val goal = settings?.monthlySavingsGoalInr ?: 0.0
                val estIncome = settings?.monthlyIncomeInr ?: 0.0
                appendLine("Monthly Savings Goal: ${formatInr(goal)} (Est. Monthly Income: ${formatInr(estIncome)})")
                appendLine("This Month Spend: ${formatInr(monthSpend)} | This Month Credits: ${formatInr(monthIncome)}")
                appendLine("Category Spend Breakdown This Month:")
                if (categoryTotals.isEmpty()) {
                    appendLine("- No debits logged this month yet.")
                } else {
                    categoryTotals.forEach { (cat, sum) ->
                        appendLine("- $cat: ${formatInr(sum)}")
                    }
                }
                appendLine()
                appendLine("Existing Categories: ${(settings?.categories ?: emptyList()).joinToString(", ")}")
                appendLine()
                appendLine("Pending Uncategorized Transactions (ask/update using exact transactionId):")
                if (pendingClarifications.isEmpty()) {
                    appendLine("- None pending.")
                } else {
                    pendingClarifications.forEach { tx ->
                        appendLine("- transactionId=${tx.id} | ${formatInr(tx.amountInr)} ${tx.direction} | ${tx.accountName} | merchant='${tx.merchant}' | currentCategory='${tx.category}'")
                    }
                }
                appendLine()
                appendLine("Recent Transactions:")
                recentTxs.forEach { tx ->
                    appendLine("- transactionId=${tx.id} | ${formatInr(tx.amountInr)} ${tx.direction} | ${tx.accountName} | merchant='${tx.merchant}' | category='${tx.category}'")
                }
                if (!focusedTransactionId.isNullOrBlank()) {
                    appendLine()
                    appendLine("NOTE: User tapped to explain transactionId=$focusedTransactionId.")
                }
                appendLine()
                if (recentHistory.isNotEmpty()) {
                    appendLine("=== RECENT CHAT HISTORY ===")
                    recentHistory.takeLast(6).forEach { msg ->
                        appendLine("${msg.role}: ${msg.text}")
                    }
                    appendLine()
                }
                appendLine("=== USER'S NEW MESSAGE ===")
                appendLine(userMessage)
            }

            val rawJson = runWithFallback(primaryCoachModel, fallbackCoachModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(contextPrompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Coach returned an empty response."))
            }

            val json = JSONObject(rawJson)
            val replyText = json.optString("replyText", "").trim()
            if (replyText.isEmpty()) {
                return Result.failure(IllegalStateException("Coach reply was empty."))
            }
            val rawVerdict = json.optString("verdict", "NONE")
            val verdict = if (rawVerdict == "NONE") null else CoachVerdict.fromRaw(rawVerdict)

            val actions = mutableListOf<CoachCategoryAction>()
            val updatesArr = json.optJSONArray("categorizationUpdates")
            if (updatesArr != null) {
                for (i in 0 until updatesArr.length()) {
                    val obj = updatesArr.optJSONObject(i) ?: continue
                    val txId = obj.optString("transactionId", "").trim()
                    val cat = obj.optString("category", "").trim()
                    val note = obj.optString("userNote", "").trim()
                    if (txId.isNotEmpty() && cat.isNotEmpty()) {
                        actions.add(CoachCategoryAction(txId, cat, note))
                    }
                }
            }

            val newCats = mutableListOf<String>()
            val catsArr = json.optJSONArray("newCategories")
            if (catsArr != null) {
                for (i in 0 until catsArr.length()) {
                    val c = catsArr.optString(i, "").trim()
                    if (c.isNotEmpty()) newCats.add(c)
                }
            }

            Result.success(
                CoachTurnResult(
                    replyText = replyText,
                    verdict = verdict,
                    categoryActions = actions,
                    newCategoriesToSave = newCats
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Hinglish coach request failed", e)
            Result.failure(e)
        }
    }

    private fun currentMonthStartMillis(): Long {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    companion object {
        private const val COACH_SYSTEM_PROMPT = """
You are "Money", a warm, sharp, friendly Hinglish personal finance and savings coach for an Indian user.
The user configures their own accounts. Use only the accounts in the live snapshot. If no account is set up, explain how to start instead of interpreting the empty account balance as the user's total money.

Your personality & rules:
- Speak in natural, friendly Hinglish (easy Roman Hindi + English mix, like a smart supportive friend: "Arre mast!", "Good to go hai bhai/dost", "Thoda control rakhte hain is hafte").
- Always ground numbers in the exact LIVE USER FINANCIAL SNAPSHOT provided. Mention only the individual account balances actually listed in the live snapshot, when helpful.
- When the user asks before spending (e.g., "Mera current balance kitna hai? ₹2,000 ka skin care le lu kya?"), clearly state their current liquid balance, credit card due, impact on their monthly savings goal, set verdict to GOOD_TO_GO / CAUTION / HOLD_OFF, and suggest which account to pay from if approved.
- When the user tells you what a spend was for (e.g., "Ye 1700 skin care pe gya" or "Wo 1500 gym ka tha"), match it to the exact transactionId in the snapshot and include it in categorizationUpdates so the app updates it automatically, and describe the proposed update without promising that data has been saved.
- Proactively spot ways to maximize savings without sounding preachy. Keep replies crisp, readable, and under 140 words unless a detailed breakdown is requested.
"""
    }
}
