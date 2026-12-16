package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AccountKind
import com.example.data.model.BankAccount
import com.example.data.model.BankTransaction
import com.example.data.model.CoachMessage
import com.example.data.model.DEFAULT_CATEGORIES
import com.example.data.model.TransactionDirection
import com.example.data.model.TransactionSource
import com.example.data.model.USER_BANK_ACCOUNT_SEEDS
import com.example.data.model.balanceAfterTransaction
import com.example.data.model.shouldApplyGmailBalance
import com.example.data.model.UserProfileSettings
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

enum class TransactionSaveResult {
    INSERTED,
    INSERTED_LEDGER_ONLY,
    ALREADY_SAVED
}

class MoneyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUid) { "Signed-in user changed; refusing cross-user operation." }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeProfileSettings(userId: String): Flow<UserProfileSettings?> = flow {
        requireUserId(userId)
        val path = "users/$userId/settings/profile"
        emitAll(
            userDoc(userId).collection("settings").document("profile")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfileSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeAccounts(userId: String): Flow<List<BankAccount>> = flow {
        requireUserId(userId)
        val path = "users/$userId/accounts"
        emitAll(
            userDoc(userId).collection("accounts")
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BankAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeTransactions(userId: String): Flow<List<BankTransaction>> = flow {
        requireUserId(userId)
        val path = "users/$userId/transactions"
        emitAll(
            userDoc(userId).collection("transactions")
                .orderBy("occurredAtMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BankTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeCoachMessages(userId: String): Flow<List<CoachMessage>> = flow {
        requireUserId(userId)
        val path = "users/$userId/coach_messages"
        emitAll(
            userDoc(userId).collection("coach_messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CoachMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun ensureUserInitialized(userId: String): Result<Unit> {
        var currentPath = "users/$userId/settings/profile"
        return try {
            val uid = requireUserId(userId)
            val profileRef = userDoc(uid).collection("settings").document("profile")
            val profileSnap = profileRef.get().await()
            if (!profileSnap.exists()) {
                profileRef.set(
                    mapOf(
                        "userId" to uid,
                        "monthlyIncomeInr" to 60000.0,
                        "monthlySavingsGoalInr" to 15000.0,
                        "categories" to DEFAULT_CATEGORIES,
                        "gmailConnected" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            currentPath = "users/$uid/accounts"
            val existingAccounts = userDoc(uid).collection("accounts").get().await()
            val existingIds = existingAccounts.documents.map { it.id }.toSet()
            for (seed in USER_BANK_ACCOUNT_SEEDS) {
                if (seed.id !in existingIds) {
                    currentPath = "users/$uid/accounts/${seed.id}"
                    userDoc(uid).collection("accounts").document(seed.id).set(
                        mapOf(
                            "userId" to uid,
                            "bankName" to seed.bankName,
                            "accountName" to seed.accountName,
                            "accountKind" to seed.accountKind.name,
                            "balanceInr" to 0.0,
                            "creditLimitInr" to seed.creditLimitInr,
                            "alertChannel" to seed.alertChannel,
                            "sortOrder" to seed.sortOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            currentPath = "users/$uid/coach_messages"
            val existingMessages = userDoc(uid).collection("coach_messages").limit(1).get().await()
            if (existingMessages.isEmpty) {
                val welcomeRef = userDoc(uid).collection("coach_messages").document("welcome_coach")
                welcomeRef.set(
                    mapOf(
                        "userId" to uid,
                        "role" to "COACH",
                        "text" to "Namaste! Main tumhara Money coach hoon. Tumhare Kotak Savings, Kotak Credit Card, Slice Bank, Slice Savings aur PNB Savings sab ready hain. Upar se Gmail Sync dabao ya mujhse kuch bhi pucho — jaise \"Mera current balance kitna hai?\" ya \"₹1,700 wala skin care pe gya\".",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun getExistingTransactionIds(userId: String): Result<Set<String>> {
        val path = "users/$userId/transactions"
        return try {
            val uid = requireUserId(userId)
            val snap = userDoc(uid).collection("transactions").get().await()
            Result.success(snap.documents.map { it.id }.toSet())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileTargets(
        userId: String,
        monthlyIncomeInr: Double,
        monthlySavingsGoalInr: Double,
        categories: List<String>
    ): Result<Unit> {
        val path = "users/$userId/settings/profile"
        return try {
            val uid = requireUserId(userId)
            val sanitizedCats = categories
                .map { it.trim().take(60) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(40)
            userDoc(uid).collection("settings").document("profile").update(
                mapOf(
                    "monthlyIncomeInr" to monthlyIncomeInr.coerceIn(0.0, 100_000_000.0),
                    "monthlySavingsGoalInr" to monthlySavingsGoalInr.coerceIn(0.0, 100_000_000.0),
                    "categories" to sanitizedCats,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markGmailSynced(userId: String, connected: Boolean = true): Result<Unit> {
        val path = "users/$userId/settings/profile"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("settings").document("profile").update(
                mapOf(
                    "gmailConnected" to connected,
                    "lastGmailSyncAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addCustomCategory(
        userId: String,
        currentCategories: List<String>,
        newCategory: String
    ): Result<Unit> {
        val path = "users/$userId/settings/profile"
        return try {
            val uid = requireUserId(userId)
            val cleaned = newCategory.trim().take(60)
            require(cleaned.isNotEmpty()) { "Category name cannot be empty." }
            val updated = (currentCategories + cleaned).distinct().take(40)
            userDoc(uid).collection("settings").document("profile").update(
                mapOf(
                    "categories" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAccountBalance(
        userId: String,
        accountId: String,
        balanceInr: Double,
        creditLimitInr: Double? = null
    ): Result<Unit> {
        val path = "users/$userId/accounts/$accountId"
        return try {
            val uid = requireUserId(userId)
            require(accountId.isNotBlank()) { "Account ID cannot be blank." }
            require(balanceInr.isFinite() && creditLimitInr?.isFinite() != false) { "Enter a valid balance and limit." }
            val clampedBalance = balanceInr.coerceIn(-10_000_000.0, 100_000_000.0)
            val payload = when {
                creditLimitInr != null -> mapOf(
                    "balanceInr" to clampedBalance,
                    "creditLimitInr" to creditLimitInr.coerceIn(0.0, 100_000_000.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                else -> mapOf(
                    "balanceInr" to clampedBalance,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            userDoc(uid).collection("accounts").document(accountId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveTransaction(
        userId: String,
        transactionId: String?,
        account: BankAccount,
        amountInr: Double,
        direction: TransactionDirection,
        merchant: String,
        category: String,
        userNote: String,
        needsClarification: Boolean,
        clarificationPrompt: String,
        source: TransactionSource,
        sourceMessageId: String? = null,
        emailSnippet: String? = null,
        occurredAtMillis: Long = System.currentTimeMillis(),
        reportedBalanceInr: Double? = null,
        adjustAccountBalanceIfUnreported: Boolean = true
    ): Result<TransactionSaveResult> {
        var path = "users/$userId/transactions"
        return try {
            val uid = requireUserId(userId)
            require(amountInr > 0.0 && amountInr <= 100_000_000.0) { "Amount must be positive." }
            val safeMerchant = merchant.trim().ifEmpty { "Bank Transaction" }.take(120)
            val safeCategory = category.trim().ifEmpty { "Uncategorized" }.take(60)
            val safeNote = userNote.trim().take(300)
            val safePrompt = clarificationPrompt.trim().take(240)

            val sanitizedDocId = transactionId
                ?.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                ?.take(120)
                ?.takeIf { it.isNotBlank() }

            val colRef = userDoc(uid).collection("transactions")
            val docRef = if (sanitizedDocId != null) colRef.document(sanitizedDocId) else colRef.document()
            path = docRef.path

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "accountId" to account.id,
                "amountInr" to amountInr,
                "direction" to direction.name,
                "merchant" to safeMerchant,
                "category" to safeCategory,
                "userNote" to safeNote,
                "needsClarification" to needsClarification,
                "clarificationPrompt" to safePrompt,
                "source" to source.name,
                "occurredAtMillis" to occurredAtMillis.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            sourceMessageId?.trim()?.take(128)?.takeIf { it.isNotEmpty() }?.let {
                payload["sourceMessageId"] = it
            }
            emailSnippet?.trim()?.take(500)?.takeIf { it.isNotEmpty() }?.let {
                payload["emailSnippet"] = it
            }

            val accountRef = userDoc(uid).collection("accounts").document(account.id)
            val saved = db.runTransaction { transaction ->
                requireUserId(uid)
                // Both checks belong in the same transaction so concurrent imports cannot
                // apply a duplicate or overwrite each other's running balance.
                if (sanitizedDocId != null && transaction.get(docRef).exists()) {
                    return@runTransaction TransactionSaveResult.ALREADY_SAVED
                }
                val currentAccount = transaction.get(accountRef).toObject(BankAccount::class.java)
                    ?: throw IllegalStateException("That bank account no longer exists.")
                val applyBalance = if (source == TransactionSource.GMAIL) {
                    val marker = currentAccount.lastSyncedMessageId.orEmpty().takeIf { it.startsWith("v2:") }
                        ?.removePrefix("v2:")?.takeIf { it.matches(Regex("gmail_[a-zA-Z0-9_\\-]{1,114}")) }
                    val previousImport = marker?.let { transaction.get(colRef.document(it)) }
                    val trustedImportTime = previousImport
                        ?.takeIf {
                            it.getString("accountId") == account.id &&
                                it.getString("source") == TransactionSource.GMAIL.name &&
                                it.getTimestamp("createdAt") == currentAccount.updatedAt
                        }
                        ?.getLong("occurredAtMillis")
                    // A newer import or manual balance edit already represents later activity.
                    // Keep a late alert in the ledger without rewinding that account balance.
                    shouldApplyGmailBalance(
                        alertTimeMillis = occurredAtMillis,
                        trustedImportTimeMillis = trustedImportTime,
                        lastAccountWriteMillis = currentAccount.updatedAt?.toDate()?.time,
                        untouchedAccount = currentAccount.createdAt != null && currentAccount.createdAt == currentAccount.updatedAt,
                    )
                } else {
                    true
                }
                val newBalance = if (!applyBalance) null else balanceAfterTransaction(
                    currentBalance = currentAccount.balanceInr,
                    accountKind = currentAccount.kind(),
                    direction = direction,
                    amountInr = amountInr,
                    reportedBalanceInr = reportedBalanceInr,
                    adjustIfUnreported = adjustAccountBalanceIfUnreported
                )

                transaction.set(docRef, payload + mapOf(
                    "bankName" to currentAccount.bankName.take(60),
                    "accountName" to currentAccount.accountName.take(80)
                ))
                if (newBalance != null) {
                    val update = mutableMapOf<String, Any>(
                        "balanceInr" to newBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (source == TransactionSource.GMAIL) {
                        // Preserve the existing string field; the reference lets the next
                        // import distinguish a Gmail balance write from a manual balance edit.
                        update["lastSyncedMessageId"] = "v2:${docRef.id}"
                    }
                    transaction.update(accountRef, update)
                }
                if (applyBalance) TransactionSaveResult.INSERTED else TransactionSaveResult.INSERTED_LEDGER_ONLY
            }.await()

            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun categorizeTransaction(
        userId: String,
        transactionId: String,
        category: String,
        userNote: String? = null
    ): Result<Unit> {
        val path = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId(userId)
            require(transactionId.isNotBlank()) { "Transaction ID required." }
            val safeCat = category.trim().ifEmpty { "Uncategorized" }.take(60)
            val updates = if (userNote != null) {
                mapOf(
                    "category" to safeCat,
                    "userNote" to userNote.trim().take(300),
                    "needsClarification" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "category" to safeCat,
                    "needsClarification" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            userDoc(uid).collection("transactions").document(transactionId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(userId: String, transactionId: String): Result<Unit> {
        val path = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId(userId)
            require(transactionId.isNotBlank()) { "Transaction ID required." }
            userDoc(uid).collection("transactions").document(transactionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun appendCoachMessage(
        userId: String,
        role: String,
        text: String,
        verdict: String? = null,
        linkedTransactionId: String? = null
    ): Result<Unit> {
        val path = "users/$userId/coach_messages"
        return try {
            val uid = requireUserId(userId)
            val safeText = text.trim().take(4000)
            require(safeText.isNotEmpty()) { "Message text cannot be empty." }
            val docRef = userDoc(uid).collection("coach_messages").document()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "role" to if (role == "USER") "USER" else "COACH",
                "text" to safeText,
                "createdAt" to FieldValue.serverTimestamp()
            )
            verdict?.takeIf { it in setOf("GOOD_TO_GO", "CAUTION", "HOLD_OFF") }?.let {
                payload["verdict"] = it
            }
            linkedTransactionId?.trim()?.take(128)?.takeIf { it.isNotEmpty() }?.let {
                payload["linkedTransactionId"] = it
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        userId: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
