package com.example

import com.example.data.CallDirection
import com.example.data.CallMediaType
import com.example.data.GitHubUpdateChecker
import com.example.data.buildConversationId
import com.example.data.formatSixDigit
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
}
