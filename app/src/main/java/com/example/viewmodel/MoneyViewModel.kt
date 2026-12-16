package com.example.viewmodel

import android.app.Activity
import android.content.Intent
import android.util.Log
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.MoneyAiRepository
import com.example.data.gmail.GmailSyncRepository
import com.example.data.model.AccountKind
import com.example.data.model.BankAccount
import com.example.data.model.BankTransaction
import com.example.data.model.CoachMessage
import com.example.data.model.DEFAULT_CATEGORIES
import com.example.data.model.TransactionDirection
import com.example.data.model.TransactionSource
import com.example.data.model.UserProfileSettings
import com.example.data.model.formatInr
import com.example.data.repository.MoneyRepository
import com.example.data.repository.TransactionSaveResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

private const val TAG = "MoneyViewModel"

sealed interface MoneyUiState {
    data object Loading : MoneyUiState
    data class Ready(
        val settings: UserProfileSettings,
        val accounts: List<BankAccount>,
        val transactions: List<BankTransaction>,
        val coachMessages: List<CoachMessage>
    ) : MoneyUiState {
        val totalLiquidBalanceInr: Double
            get() = accounts.filter { it.isLiquid() }.sumOf { it.balanceInr }

        val creditCardDueInr: Double
            get() = accounts.filter { it.kind() == AccountKind.CREDIT_CARD }.sumOf { it.balanceInr }

        val creditCardLimitInr: Double
            get() = accounts.filter { it.kind() == AccountKind.CREDIT_CARD }.sumOf { it.creditLimitInr }

        val pendingClarifications: List<BankTransaction>
            get() = transactions.filter {
                it.needsClarification || it.category.equals("Uncategorized", ignoreCase = true)
            }

        val currentMonthTransactions: List<BankTransaction>
            get() {
                val start = currentMonthStartMillis()
                return transactions.filter { it.occurredAtMillis >= start }
            }

        val currentMonthSpendInr: Double
            get() = currentMonthTransactions
                .filter { it.txDirection() == TransactionDirection.DEBIT }
                .sumOf { it.amountInr }

        val currentMonthCreditsInr: Double
            get() = currentMonthTransactions
                .filter { it.txDirection() == TransactionDirection.CREDIT }
                .sumOf { it.amountInr }

        val estimatedMonthlySavingsInr: Double
            get() {
                val incomeBase = if (currentMonthCreditsInr > settings.monthlyIncomeInr * 0.5) {
                    currentMonthCreditsInr
                } else {
                    settings.monthlyIncomeInr
                }
                return (incomeBase - currentMonthSpendInr).coerceAtLeast(0.0)
            }

        val categoryBreakdown: List<Pair<String, Double>>
            get() = currentMonthTransactions
                .filter { it.txDirection() == TransactionDirection.DEBIT }
                .groupBy { it.category }
                .map { (cat, list) -> cat to list.sumOf { it.amountInr } }
                .sortedByDescending { it.second }
    }

    data class Error(val message: String) : MoneyUiState
}

data class SyncBannerState(
    val syncing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class MoneyViewModel(
    private val repository: MoneyRepository,
    private val gmailRepository: GmailSyncRepository,
    private val aiRepository: MoneyAiRepository,
    val currentUserId: String
) : ViewModel() {

    private val _syncState = MutableStateFlow(SyncBannerState())
    val syncState: StateFlow<SyncBannerState> = _syncState.asStateFlow()

    private val _coachSending = MutableStateFlow(false)
    val coachSending: StateFlow<Boolean> = _coachSending.asStateFlow()

    private val _coachError = MutableStateFlow<String?>(null)
    val coachError: StateFlow<String?> = _coachError.asStateFlow()

    private val _pendingConsentIntent = MutableStateFlow<IntentSenderRequest?>(null)
    val pendingConsentIntent: StateFlow<IntentSenderRequest?> = _pendingConsentIntent.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _focusedTxForCoach = MutableStateFlow<BankTransaction?>(null)
    val focusedTxForCoach: StateFlow<BankTransaction?> = _focusedTxForCoach.asStateFlow()

    private val _selectedAccountFilterId = MutableStateFlow<String?>(null)
    val selectedAccountFilterId: StateFlow<String?> = _selectedAccountFilterId.asStateFlow()

    // Kept in memory only for foreground session; never persisted to disk
    private var inMemoryGmailAccessToken: String? = null

    val uiState: StateFlow<MoneyUiState> = combine(
        repository.observeProfileSettings(currentUserId),
        repository.observeAccounts(currentUserId),
        repository.observeTransactions(currentUserId),
        repository.observeCoachMessages(currentUserId)
    ) { settings, accounts, transactions, messages ->
        MoneyUiState.Ready(
            settings = settings ?: UserProfileSettings(
                userId = currentUserId,
                categories = DEFAULT_CATEGORIES
            ),
            accounts = accounts,
            transactions = transactions,
            coachMessages = messages
        ) as MoneyUiState
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing Money Firestore streams", rootError)
            emit(MoneyUiState.Error(rootError.message ?: "Failed to load your financial data."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = MoneyUiState.Loading
        )

    init {
        viewModelScope.launch {
            val result = repository.ensureUserInitialized(currentUserId)
            result.onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "Could not initialize accounts."
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun consumeConsentIntent() {
        _pendingConsentIntent.value = null
    }

    fun setAccountFilter(accountId: String?) {
        _selectedAccountFilterId.value = accountId
    }

    fun focusTransactionInCoach(transaction: BankTransaction?) {
        _focusedTxForCoach.value = transaction
    }

    /**
     * Foreground-only on-demand Gmail sync. Never runs in the background once the app closes.
     */
    fun triggerForegroundGmailSync(activity: Activity) {
        if (_syncState.value.syncing) return
        viewModelScope.launch {
            _syncState.value = SyncBannerState(
                syncing = true,
                statusMessage = "Connecting to Gmail (read-only)..."
            )
            val cachedToken = inMemoryGmailAccessToken
            if (!cachedToken.isNullOrBlank()) {
                executeGmailFetchAndParse(cachedToken)
                return@launch
            }
            try {
                val authResult = gmailRepository.requestGmailAuthorization(activity)
                if (authResult.hasResolution()) {
                    val sender = authResult.pendingIntent?.intentSender
                    if (sender != null) {
                        _syncState.value = SyncBannerState(syncing = false)
                        _pendingConsentIntent.value = IntentSenderRequest.Builder(sender).build()
                    } else {
                        _syncState.value = SyncBannerState(
                            syncing = false,
                            errorMessage = "Could not launch Gmail authorization prompt."
                        )
                    }
                } else {
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        inMemoryGmailAccessToken = token
                        executeGmailFetchAndParse(token)
                    } else {
                        _syncState.value = SyncBannerState(
                            syncing = false,
                            errorMessage = "No Gmail access token returned. Try again."
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gmail authorization failed", e)
                _syncState.value = SyncBannerState(
                    syncing = false,
                    errorMessage = e.localizedMessage
                        ?: "Gmail permission was not granted. You can also paste any bank email alert manually."
                )
            }
        }
    }

    fun onGmailConsentResolutionResult(activity: Activity, resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) {
            _syncState.value = SyncBannerState(
                syncing = false,
                errorMessage = "Gmail read-only access was cancelled."
            )
            return
        }
        val token = gmailRepository.extractTokenFromResolutionIntent(activity, data)
        if (token.isNullOrBlank()) {
            _syncState.value = SyncBannerState(
                syncing = false,
                errorMessage = "Unable to obtain Gmail token. Please tap Sync Gmail again."
            )
            return
        }
        inMemoryGmailAccessToken = token
        viewModelScope.launch {
            executeGmailFetchAndParse(token)
        }
    }

    private suspend fun executeGmailFetchAndParse(accessToken: String) {
        val ready = uiState.value as? MoneyUiState.Ready
        if (ready == null || ready.accounts.isEmpty()) {
            _syncState.value = SyncBannerState(errorMessage = "Bank accounts aren’t ready. Try Sync Gmail again after they load.")
            return
        }
        val accounts = ready.accounts
        val categories = ready.settings.categories

        _syncState.value = SyncBannerState(
            syncing = true,
            statusMessage = "Checking Kotak, Slice & PNB alert emails..."
        )

        val existingIds = repository.getExistingTransactionIds(currentUserId)
            .getOrElse {
                _syncState.value = SyncBannerState(errorMessage = "Could not check previously synced transactions. Try again.")
                return
            }

        val fetchResult = gmailRepository.fetchNewBankEmails(
            accessToken = accessToken,
            alreadySyncedDocIds = existingIds
        )

        fetchResult.onFailure { err ->
            // Clear token on auth errors so next tap refreshes cleanly
            if (err.message?.contains("401") == true || err.message?.contains("403") == true) {
                inMemoryGmailAccessToken = null
            }
            _syncState.value = SyncBannerState(
                syncing = false,
                errorMessage = err.localizedMessage ?: "Gmail sync failed. Please check connection and retry."
            )
            return
        }

        val emails = fetchResult.getOrDefault(emptyList())
        if (emails.isEmpty()) {
            repository.markGmailSynced(currentUserId, connected = true)
            _syncState.value = SyncBannerState(
                syncing = false,
                statusMessage = "No new Kotak, Slice, or PNB alerts in the latest results."
            )
            return
        }

        var syncedCount = 0
        var unclearCount = 0
        var unmatchedCount = 0
        var failedCount = 0
        var ledgerOnlyCount = 0
        val accountMap = accounts.associateBy { it.id }

        for ((index, email) in emails.sortedBy { it.receivedAtMillis }.withIndex()) {
            _syncState.value = SyncBannerState(
                syncing = true,
                statusMessage = "Reading bank email ${index + 1} of ${emails.size}..."
            )
            val parsedResult = aiRepository.parseBankEmail(
                subject = email.subject,
                sender = email.sender,
                bodyText = email.bodyText,
                existingCategories = categories
            )
            val parsed = parsedResult.getOrNull()
            if (parsed == null) {
                failedCount++
                continue
            }
            if (!parsed.isBankTransaction) continue

            val matchedAccount = accountMap[parsed.accountId]
            if (matchedAccount == null) {
                unmatchedCount++
                continue
            }
            val docId = "gmail_${email.messageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}".take(120)

            val saveRes = repository.saveTransaction(
                userId = currentUserId,
                transactionId = docId,
                account = matchedAccount,
                amountInr = parsed.amountInr,
                direction = parsed.direction,
                merchant = parsed.merchant,
                category = parsed.suggestedCategory,
                userNote = "",
                needsClarification = parsed.needsClarification,
                clarificationPrompt = parsed.clarificationPrompt.ifBlank {
                    if (parsed.needsClarification) {
                        "Ye ${formatInr(parsed.amountInr)} ka kharcha kaha gya?"
                    } else ""
                },
                source = TransactionSource.GMAIL,
                sourceMessageId = email.messageId,
                emailSnippet = email.snippet.ifBlank { email.subject },
                occurredAtMillis = email.receivedAtMillis,
                reportedBalanceInr = parsed.reportedBalanceInr,
                adjustAccountBalanceIfUnreported = true
            )
            when (saveRes.getOrNull()) {
                null -> failedCount++
                TransactionSaveResult.ALREADY_SAVED -> Unit
                TransactionSaveResult.INSERTED, TransactionSaveResult.INSERTED_LEDGER_ONLY -> {
                    syncedCount++
                    if (saveRes.getOrThrow() == TransactionSaveResult.INSERTED_LEDGER_ONLY) ledgerOnlyCount++
                    if (parsed.needsClarification) unclearCount++
                }
            }
        }

        repository.markGmailSynced(currentUserId, connected = true)

        val summary = buildList {
            add("Synced $syncedCount new transaction(s).")
            if (unclearCount > 0) add("$unclearCount need a category.")
            if (ledgerOnlyCount > 0) add("$ledgerOnlyCount older alert(s) added without changing balances.")
            if (unmatchedCount > 0) add("$unmatchedCount unmatched alert(s) skipped. Add them manually if needed.")
            if (failedCount > 0) add("$failedCount could not be imported. You can retry.")
        }.joinToString(" ")
        _syncState.value = SyncBannerState(syncing = false, statusMessage = summary)
        _snackbarMessage.value = summary
    }

    fun parseAndSavePastedEmail(rawEmailText: String, onDone: (Boolean, String) -> Unit) {
        val trimmed = rawEmailText.trim()
        if (trimmed.length < 10) {
            onDone(false, "Please paste a bank alert email or message first.")
            return
        }
        val ready = uiState.value as? MoneyUiState.Ready
        val accounts = ready?.accounts.orEmpty()
        val categories = ready?.settings?.categories ?: DEFAULT_CATEGORIES

        viewModelScope.launch {
            val parsedRes = aiRepository.parseBankEmail(
                subject = "Pasted Bank Alert",
                sender = "Manual Paste",
                bodyText = trimmed,
                existingCategories = categories
            )
            parsedRes.onFailure { e ->
                onDone(false, e.localizedMessage ?: "Could not parse email text.")
                return@launch
            }
            val parsed = parsedRes.getOrThrow()
            if (!parsed.isBankTransaction || parsed.amountInr <= 0.0) {
                onDone(false, "No bank transaction amount detected in that text.")
                return@launch
            }
            val account = accounts.firstOrNull { it.id == parsed.accountId }
            if (account == null) {
                onDone(false, if (accounts.isEmpty()) "Bank accounts are still loading."
                    else "Could not identify the bank account. Add the transaction manually and select its account.")
                return@launch
            }
            val saveRes = repository.saveTransaction(
                userId = currentUserId,
                transactionId = null,
                account = account,
                amountInr = parsed.amountInr,
                direction = parsed.direction,
                merchant = parsed.merchant,
                category = parsed.suggestedCategory,
                userNote = "",
                needsClarification = parsed.needsClarification,
                clarificationPrompt = parsed.clarificationPrompt.ifBlank {
                    if (parsed.needsClarification) "Ye ${formatInr(parsed.amountInr)} kaha gya?" else ""
                },
                source = TransactionSource.MANUAL,
                emailSnippet = trimmed.take(480),
                occurredAtMillis = System.currentTimeMillis(),
                // Pasted text has no trusted event timestamp. Never replace the
                // account's current balance with a balance excerpt from that text.
                reportedBalanceInr = null,
                adjustAccountBalanceIfUnreported = true
            )
            saveRes.onSuccess {
                _snackbarMessage.value = "Logged ${formatInr(parsed.amountInr)} on ${account.accountName}!"
                onDone(true, "Saved!")
            }.onFailure { e ->
                onDone(false, e.localizedMessage ?: "Failed to save transaction.")
            }
        }
    }

    fun addManualTransaction(
        account: BankAccount,
        amountInr: Double,
        direction: TransactionDirection,
        merchant: String,
        category: String,
        note: String,
        onDone: (Boolean, String) -> Unit
    ) {
        if (amountInr <= 0.0) {
            onDone(false, "Enter a valid amount greater than ₹0.")
            return
        }
        val needsClarify = category.equals("Uncategorized", ignoreCase = true)
        viewModelScope.launch {
            val res = repository.saveTransaction(
                userId = currentUserId,
                transactionId = null,
                account = account,
                amountInr = amountInr,
                direction = direction,
                merchant = merchant.ifBlank { category },
                category = category,
                userNote = note,
                needsClarification = needsClarify,
                clarificationPrompt = if (needsClarify) "Ye ${formatInr(amountInr)} ka kharcha kaha gya?" else "",
                source = TransactionSource.MANUAL,
                occurredAtMillis = System.currentTimeMillis(),
                reportedBalanceInr = null,
                adjustAccountBalanceIfUnreported = true
            )
            res.onSuccess {
                _snackbarMessage.value = "Saved ${formatInr(amountInr)} (${account.accountName})"
                onDone(true, "Saved")
            }.onFailure { e ->
                onDone(false, e.localizedMessage ?: "Could not save transaction.")
            }
        }
    }

    fun categorizeTransaction(
        transactionId: String,
        category: String,
        userNote: String? = null,
        addIfCustom: Boolean = false
    ) {
        val ready = uiState.value as? MoneyUiState.Ready
        viewModelScope.launch {
            if (addIfCustom && ready != null && category !in ready.settings.categories) {
                repository.addCustomCategory(currentUserId, ready.settings.categories, category)
            }
            val res = repository.categorizeTransaction(
                userId = currentUserId,
                transactionId = transactionId,
                category = category,
                userNote = userNote
            )
            res.onSuccess {
                _snackbarMessage.value = "Categorized as $category"
            }.onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "Failed to update category."
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            val res = repository.deleteTransaction(currentUserId, transactionId)
            res.onSuccess {
                _snackbarMessage.value = "Transaction deleted"
            }.onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "Failed to delete transaction."
            }
        }
    }

    fun updateAccountBalance(accountId: String, balanceInr: Double, creditLimitInr: Double? = null) {
        viewModelScope.launch {
            val res = repository.updateAccountBalance(
                userId = currentUserId,
                accountId = accountId,
                balanceInr = balanceInr,
                creditLimitInr = creditLimitInr
            )
            res.onSuccess {
                _snackbarMessage.value = "Account balance updated"
            }.onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "Failed to update balance."
            }
        }
    }

    fun updateSavingsTargets(monthlyIncomeInr: Double, monthlySavingsGoalInr: Double) {
        val ready = uiState.value as? MoneyUiState.Ready ?: return
        viewModelScope.launch {
            val res = repository.updateProfileTargets(
                userId = currentUserId,
                monthlyIncomeInr = monthlyIncomeInr,
                monthlySavingsGoalInr = monthlySavingsGoalInr,
                categories = ready.settings.categories
            )
            res.onSuccess {
                _snackbarMessage.value = "Savings target updated!"
            }.onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "Failed to save targets."
            }
        }
    }

    fun sendCoachMessage(rawMessage: String) {
        val messageText = rawMessage.trim()
        if (messageText.isEmpty() || _coachSending.value) return
        val ready = uiState.value as? MoneyUiState.Ready ?: return
        val focusedTx = _focusedTxForCoach.value

        viewModelScope.launch {
            _coachSending.value = true
            _coachError.value = null

            val userMsgRes = repository.appendCoachMessage(
                userId = currentUserId,
                role = "USER",
                text = messageText,
                linkedTransactionId = focusedTx?.id
            )
            if (userMsgRes.isFailure) {
                _coachSending.value = false
                _coachError.value = userMsgRes.exceptionOrNull()?.localizedMessage ?: "Could not send message."
                return@launch
            }

            val aiRes = aiRepository.askHinglishCoach(
                userMessage = messageText,
                accounts = ready.accounts,
                transactions = ready.transactions,
                settings = ready.settings,
                recentHistory = ready.coachMessages,
                focusedTransactionId = focusedTx?.id
            )

            aiRes.onSuccess { turn ->
                // Apply any categorization actions identified by Gemini in Hinglish conversation
                var updatedCategories = ready.settings.categories
                for (newCat in turn.newCategoriesToSave) {
                    if (newCat !in updatedCategories) {
                        repository.addCustomCategory(currentUserId, updatedCategories, newCat)
                        updatedCategories = (updatedCategories + newCat).distinct()
                    }
                }
                for (action in turn.categoryActions) {
                    val exists = ready.transactions.any { it.id == action.transactionId }
                    if (exists) {
                        repository.categorizeTransaction(
                            userId = currentUserId,
                            transactionId = action.transactionId,
                            category = action.category,
                            userNote = action.userNote.ifBlank { null }
                        )
                    }
                }

                repository.appendCoachMessage(
                    userId = currentUserId,
                    role = "COACH",
                    text = turn.replyText,
                    verdict = turn.verdict?.name,
                    linkedTransactionId = focusedTx?.id
                )
                _focusedTxForCoach.value = null
            }.onFailure { err ->
                _coachError.value = err.localizedMessage ?: "Coach couldn't respond right now. Please try again."
            }

            _coachSending.value = false
        }
    }
}

private fun currentMonthStartMillis(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}
