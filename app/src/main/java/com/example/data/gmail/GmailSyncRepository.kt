package com.example.data.gmail

import android.app.Activity
import android.content.Intent
import android.util.Base64
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val TAG = "GmailSyncRepo"
private const val GMAIL_BASE_URL = "https://gmail.googleapis.com/"
const val GMAIL_READONLY_SCOPE = "https://www.googleapis.com/auth/gmail.readonly"

@JsonClass(generateAdapter = true)
data class GmailListResponse(
    val messages: List<GmailMessageStub>? = null,
    val resultSizeEstimate: Int? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessageStub(
    val id: String,
    val threadId: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessageDetail(
    val id: String,
    val snippet: String? = null,
    val internalDate: String? = null,
    val payload: GmailPayload? = null
)

@JsonClass(generateAdapter = true)
data class GmailPayload(
    val headers: List<GmailHeader>? = null,
    val mimeType: String? = null,
    val body: GmailBody? = null,
    val parts: List<GmailPayload>? = null
)

@JsonClass(generateAdapter = true)
data class GmailHeader(
    val name: String? = null,
    val value: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailBody(
    val size: Int? = null,
    val data: String? = null
)

data class BankEmailMessage(
    val messageId: String,
    val subject: String,
    val sender: String,
    val snippet: String,
    val bodyText: String,
    val receivedAtMillis: Long
)

interface GmailApiService {
    @GET("gmail/v1/users/me/messages")
    suspend fun listMessages(
        @Header("Authorization") bearerToken: String,
        @Query("q") query: String,
        @Query("maxResults") maxResults: Int = 20
    ): GmailListResponse

    @GET("gmail/v1/users/me/messages/{id}")
    suspend fun getMessage(
        @Header("Authorization") bearerToken: String,
        @Path("id") messageId: String,
        @Query("format") format: String = "full"
    ): GmailMessageDetail
}

class GmailSyncRepository {

    private val api: GmailApiService by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl(GMAIL_BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GmailApiService::class.java)
    }

    suspend fun requestGmailAuthorization(activity: Activity): AuthorizationResult {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(GMAIL_READONLY_SCOPE)))
            .build()
        return Identity.getAuthorizationClient(activity).authorize(request).await()
    }

    fun extractTokenFromResolutionIntent(activity: Activity, data: Intent?): String? {
        if (data == null) return null
        return try {
            Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
                .accessToken
        } catch (e: Exception) {
            Log.e(TAG, "Failed extracting Gmail OAuth token from resolution intent", e)
            null
        }
    }

    /**
     * Fetches only recent bank transaction alert emails for Kotak Bank, Slice, and Punjab National Bank.
     * Strictly runs on demand in the foreground; never stores the OAuth access token on disk.
     */
    suspend fun fetchNewBankEmails(
        accessToken: String,
        alreadySyncedDocIds: Set<String>,
        maxEmailsToFetch: Int = 18
    ): Result<List<BankEmailMessage>> = withContext(Dispatchers.IO) {
        try {
            val bearer = "Bearer $accessToken"
            val bankQuery =
                "(kotak OR slice OR \"punjab national bank\" OR pnb OR pnbindia) " +
                    "(debited OR credited OR spent OR transaction OR UPI OR \"credit card\" OR alert OR balance OR paid) " +
                    "newer_than:60d"

            val listResp = api.listMessages(
                bearerToken = bearer,
                query = bankQuery,
                maxResults = maxEmailsToFetch
            )

            val stubs = listResp.messages.orEmpty()
            val unseenStubs = stubs.filter { stub ->
                val docId = "gmail_${stub.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}".take(120)
                docId !in alreadySyncedDocIds
            }.take(12)

            val fetched = mutableListOf<BankEmailMessage>()
            for (stub in unseenStubs) {
                try {
                    val detail = api.getMessage(bearerToken = bearer, messageId = stub.id)
                    val headers = detail.payload?.headers.orEmpty()
                    val subject = headers.firstOrNull { it.name.equals("Subject", ignoreCase = true) }?.value.orEmpty()
                    val sender = headers.firstOrNull { it.name.equals("From", ignoreCase = true) }?.value.orEmpty()
                    val bodyText = extractReadableText(detail.payload)
                        .ifBlank { detail.snippet.orEmpty() }
                        .take(1800)
                    val millis = detail.internalDate?.toLongOrNull() ?: System.currentTimeMillis()
                    fetched.add(
                        BankEmailMessage(
                            messageId = detail.id,
                            subject = subject,
                            sender = sender,
                            snippet = detail.snippet.orEmpty().take(480),
                            bodyText = bodyText,
                            receivedAtMillis = millis
                        )
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Skipping unreadable email ${stub.id}: ${e.message}")
                }
            }

            Result.success(fetched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gmail sync failed", e)
            Result.failure(e)
        }
    }

    private fun extractReadableText(payload: GmailPayload?): String {
        if (payload == null) return ""
        val plain = findMimeBody(payload, "text/plain")
        if (!plain.isNullOrBlank()) return plain.trim()
        val html = findMimeBody(payload, "text/html")
        if (!html.isNullOrBlank()) {
            return html
                .replace(Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("&nbsp;|&amp;|&quot;|&#39;"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
        return decodeBase64Url(payload.body?.data).trim()
    }

    private fun findMimeBody(part: GmailPayload, targetMime: String): String? {
        if (part.mimeType.equals(targetMime, ignoreCase = true) && !part.body?.data.isNullOrBlank()) {
            return decodeBase64Url(part.body?.data)
        }
        for (child in part.parts.orEmpty()) {
            val found = findMimeBody(child, targetMime)
            if (!found.isNullOrBlank()) return found
        }
        return null
    }

    private fun decodeBase64Url(encoded: String?): String {
        if (encoded.isNullOrBlank()) return ""
        return try {
            val bytes = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP)
            String(bytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}
