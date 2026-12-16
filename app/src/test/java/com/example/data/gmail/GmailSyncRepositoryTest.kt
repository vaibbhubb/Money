package com.example.data.gmail

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GmailSyncRepositoryTest {
    @Test
    fun skipsSavedPagesAndResumesFromTheNextPage() = runTest {
        val gmail = FakeGmail(mapOf(
            null to GmailListResponse(messages = listOf(GmailMessageStub("saved")), nextPageToken = "p2"),
            "p2" to GmailListResponse(messages = listOf(GmailMessageStub("new1")), nextPageToken = "p3"),
            "p3" to GmailListResponse(messages = listOf(GmailMessageStub("new2"))),
        ))
        val repo = GmailSyncRepository(gmail)

        val first = repo.fetchNewBankEmails("test-token", setOf(gmailTransactionId("saved"))).getOrThrow()
        assertEquals(listOf(null, "p2"), gmail.requestedPages.toList())
        assertEquals(listOf("new1"), first.emails.map { it.messageId })
        assertEquals("p3", first.nextPageToken)

        val next = repo.fetchNewBankEmails("test-token", setOf(gmailTransactionId("new1")), first.nextPageToken).getOrThrow()
        assertEquals(listOf("new2"), next.emails.map { it.messageId })
        assertNull(next.nextPageToken)
    }

    @Test
    fun unreadableAlertDoesNotDiscardOtherMessagesInItsPage() = runTest {
        val gmail = FakeGmail(mapOf(
            null to GmailListResponse(messages = listOf(GmailMessageStub("unreadable"), GmailMessageStub("ok"))),
        ), unreadable = setOf("unreadable"))

        val batch = GmailSyncRepository(gmail).fetchNewBankEmails("test-token", emptySet()).getOrThrow()
        assertEquals(1, batch.failedReads)
        assertEquals(listOf("ok"), batch.emails.map { it.messageId })
    }

    private class FakeGmail(
        private val pages: Map<String?, GmailListResponse>,
        private val unreadable: Set<String> = emptySet(),
    ) : GmailApiService {
        val requestedPages = mutableListOf<String?>()

        override suspend fun listMessages(bearerToken: String, query: String, maxResults: Int, pageToken: String?): GmailListResponse {
            requestedPages += pageToken
            return pages.getValue(pageToken)
        }

        override suspend fun getMessage(bearerToken: String, messageId: String, format: String): GmailMessageDetail {
            check(messageId !in unreadable)
            return GmailMessageDetail(id = messageId, snippet = "synthetic bank alert", internalDate = "100")
        }
    }
}
