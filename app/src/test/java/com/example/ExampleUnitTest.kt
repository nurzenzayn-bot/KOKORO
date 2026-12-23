package com.example

import com.example.data.CallDirection
import com.example.data.CallHistoryEntry
import com.example.data.CallMediaType
import com.example.data.ContactEntry
import com.example.data.ConversationThread
import com.example.data.GitHubUpdateChecker
import com.example.data.buildConversationId
import com.example.data.formatSixDigit
import com.example.ui.screens.filterCallHistory
import com.example.ui.screens.filterContacts
import com.example.ui.screens.filterConversations
import com.example.ui.screens.formatDurationShort
import com.example.ui.screens.formatTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun formatSixDigit_formatsAndFiltersNonDigits() {
        assertEquals("082 419", formatSixDigit("082419"))
        assertEquals("123 456", formatSixDigit("123-456-789"))
        assertEquals("42", formatSixDigit("42"))
        assertEquals("", formatSixDigit("abc"))
    }

    @Test
    fun buildConversationId_isSymmetric() {
        val ab = buildConversationId("alice", "bob")
        val ba = buildConversationId("bob", "alice")
        assertEquals("alice_bob", ab)
        assertEquals(ab, ba)
    }

    @Test
    fun callEnums_parseWireValuesWithSafeFallback() {
        assertEquals(CallDirection.INCOMING, CallDirection.fromWire("incoming"))
        assertEquals(CallDirection.MISSED, CallDirection.fromWire("missed"))
        assertEquals(CallDirection.OUTGOING, CallDirection.fromWire("unknown"))

        assertEquals(CallMediaType.VIDEO, CallMediaType.fromWire("video"))
        assertEquals(CallMediaType.AUDIO, CallMediaType.fromWire("unknown"))
    }

    @Test
    fun normalizeRepoSlug_acceptsUrlsAndRejectsInvalidInput() {
        assertEquals(
            "nurzenzayn-bot/KOKORO",
            GitHubUpdateChecker.normalizeRepoSlug("https://github.com/nurzenzayn-bot/KOKORO.git")
        )
        assertEquals(
            "owner/repo",
            GitHubUpdateChecker.normalizeRepoSlug("  owner/repo/ ")
        )
        assertNull(GitHubUpdateChecker.normalizeRepoSlug("invalid"))
        assertNull(GitHubUpdateChecker.normalizeRepoSlug("a/b/c"))
    }

    @Test
    fun compareSemVer_handlesMultiPartVersions() {
        assertTrue(GitHubUpdateChecker.compareSemVer("1.0.10", "1.0.9") > 0)
        assertTrue(GitHubUpdateChecker.compareSemVer("2.0", "1.9.9") > 0)
        assertEquals(0, GitHubUpdateChecker.compareSemVer("1.0.9-beta", "1.0.9"))
        assertTrue(GitHubUpdateChecker.compareSemVer("1.0.2", "1.0.3") < 0)
    }

    @Test
    fun formatFileSize_formatsMegabytesWithUsDecimal() {
        assertEquals("Release APK", GitHubUpdateChecker.formatFileSize(0L))
        assertEquals("2.5 MB", GitHubUpdateChecker.formatFileSize((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatTimer_and_formatDurationShort_handleHoursAndBounds() {
        assertEquals("00:00", formatTimer(-5L))
        assertEquals("02:05", formatTimer(125L))
        assertEquals("1:01:05", formatTimer(3665L))

        assertEquals("0 dtk", formatDurationShort(0L))
        assertEquals("45 dtk", formatDurationShort(45L))
        assertEquals("2m 5d", formatDurationShort(125L))
    }

    @Test
    fun filterCallHistory_filtersMissedOnly() {
        val sample = listOf(
            CallHistoryEntry(id = "1", direction = "outgoing"),
            CallHistoryEntry(id = "2", direction = "missed"),
            CallHistoryEntry(id = "3", direction = "incoming")
        )
        assertEquals(3, filterCallHistory(sample, missedOnly = false).size)
        assertEquals(listOf("2"), filterCallHistory(sample, missedOnly = true).map { it.id })
    }

    @Test
    fun filterContacts_matchesNameOrSixDigitNumber() {
        val sample = listOf(
            ContactEntry(contactNumber = "123456", nickname = "Budi"),
            ContactEntry(contactNumber = "654321", nickname = "Sari")
        )
        assertEquals(2, filterContacts(sample, "").size)
        assertEquals(listOf("123456"), filterContacts(sample, "budi").map { it.contactNumber })
        assertEquals(listOf("654321"), filterContacts(sample, "654 321").map { it.contactNumber })
        assertTrue(filterContacts(sample, "xyz").isEmpty())
    }

    @Test
    fun filterConversations_matchesPeerNameNumberOrLastMessage() {
        val sample = listOf(
            ConversationThread(
                id = "a_b",
                participantAUid = "me",
                participantANumber = "111111",
                participantAName = "Aku",
                participantBUid = "b",
                participantBNumber = "222333",
                participantBName = "Andi",
                lastMessageText = "Besok ketemu ya"
            ),
            ConversationThread(
                id = "a_c",
                participantAUid = "c",
                participantANumber = "999888",
                participantAName = "Dewi",
                participantBUid = "me",
                participantBNumber = "111111",
                participantBName = "Aku",
                lastMessageText = "Oke siap"
            )
        )
        assertEquals(listOf("a_b"), filterConversations(sample, "me", "andi").map { it.id })
        assertEquals(listOf("a_c"), filterConversations(sample, "me", "999888").map { it.id })
        assertEquals(listOf("a_b"), filterConversations(sample, "me", "ketemu").map { it.id })
    }

    @Test
    fun turnConfig_validatesUrlsAndBuildsIceServers() {
        assertTrue(com.example.call.TurnConfig.isValidTurnUrl("turn:turn.example.com:3478"))
        assertTrue(com.example.call.TurnConfig.isValidTurnUrl("turns:relay.example.com:5349"))
        org.junit.Assert.assertFalse(com.example.call.TurnConfig.isValidTurnUrl(""))
        org.junit.Assert.assertFalse(com.example.call.TurnConfig.isValidTurnUrl("http://example.com"))
        org.junit.Assert.assertFalse(com.example.call.TurnConfig.isValidTurnUrl("turn:bad host:3478"))

        val stunOnly = com.example.call.TurnConfig.buildIceServers(com.example.call.TurnConfig())
        assertEquals(com.example.call.TurnConfig.DEFAULT_STUN_URLS.size, stunOnly.size)

        val withTurn = com.example.call.TurnConfig.buildIceServers(
            com.example.call.TurnConfig(
                url = "turn:turn.example.com:3478",
                username = "kokoro",
                credential = "secret"
            )
        )
        assertEquals(com.example.call.TurnConfig.DEFAULT_STUN_URLS.size + 1, withTurn.size)
    }

    @Test
    fun blockedNumbersStore_normalizesSixDigitNumbers() {
        assertEquals("482910", com.example.data.BlockedNumbersStore.normalizeSixDigit("482 910"))
        assertEquals("123456", com.example.data.BlockedNumbersStore.normalizeSixDigit("123-456"))
        assertNull(com.example.data.BlockedNumbersStore.normalizeSixDigit("12345"))
        assertNull(com.example.data.BlockedNumbersStore.normalizeSixDigit("1234567"))
        assertNull(com.example.data.BlockedNumbersStore.normalizeSixDigit("abcdef"))
    }
}
