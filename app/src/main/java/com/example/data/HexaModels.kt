package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val sixDigitId: String = "",
    val themeMode: String = "system",
    val dynamicBlur: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NumberRegistryEntry(
    @DocumentId val id: String = "",
    val sixDigitId: String = "",
    val ownerUid: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val onlineStatus: String = "online",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContactEntry(
    @DocumentId val id: String = "",
    val contactNumber: String = "",
    val contactUid: String = "",
    val nickname: String = "",
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallHistoryEntry(
    @DocumentId val id: String = "",
    val peerNumber: String = "",
    val peerUid: String = "",
    val peerName: String = "",
    val direction: String = "outgoing",
    val callType: String = "audio",
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val callerNumber: String = "",
    val callerName: String = "",
    val calleeUid: String = "",
    val calleeNumber: String = "",
    val calleeName: String = "",
    val participantUids: List<String> = emptyList(),
    val callType: String = "audio",
    val status: String = "ringing",
    val sdpOffer: String = "",
    val sdpAnswer: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateDoc(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConversationThread(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val participantAUid: String = "",
    val participantANumber: String = "",
    val participantAName: String = "",
    val participantBUid: String = "",
    val participantBNumber: String = "",
    val participantBName: String = "",
    val lastMessageText: String = "",
    val lastSenderUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderNumber: String = "",
    val recipientUid: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    val messageType: String = "text",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class CallDirection(val wire: String) {
    OUTGOING("outgoing"),
    INCOMING("incoming"),
    MISSED("missed");

    companion object {
        fun fromWire(raw: String): CallDirection =
            entries.firstOrNull { it.wire == raw } ?: OUTGOING
    }
}

enum class CallMediaType(val wire: String) {
    AUDIO("audio"),
    VIDEO("video");

    companion object {
        fun fromWire(raw: String): CallMediaType =
            entries.firstOrNull { it.wire == raw } ?: AUDIO
    }
}

fun buildConversationId(uidA: String, uidB: String): String {
    return if (uidA <= uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"
}

fun formatSixDigit(raw: String): String {
    val clean = raw.filter { it.isDigit() }.take(6)
    return if (clean.length > 3) "${clean.substring(0, 3)} ${clean.substring(3)}" else clean
}
