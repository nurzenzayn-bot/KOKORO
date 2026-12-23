package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class HexaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    // --- USER PROFILE & 6-DIGIT IDENTITY ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreException()
                    if (auth.currentUser?.uid == userId && unwrapped is Exception) {
                        handleFirestoreError(unwrapped, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfile> {
        val docPath = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "UID mismatch" }
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(userId = uid, displayName = user.displayName?.take(50) ?: "Pengguna")
                Result.success(existing)
            } else {
                val safeName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Pengguna KOKORO").take(50)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to user.email?.take(120),
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "sixDigitId" to "",
                    "themeMode" to "system",
                    "dynamicBlur" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                ref.set(payload).await()
                val created = ref.get().await()
                    .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(userId = uid, displayName = safeName)
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun checkNumberAvailability(sixDigitId: String): Result<Boolean> {
        val docPath = "numberRegistry/$sixDigitId"
        return try {
            val uid = requireUserId()
            if (!sixDigitId.matches(Regex("^[0-9]{6}$"))) {
                return Result.success(false)
            }
            val snap = db.collection("numberRegistry").document(sixDigitId).get().await()
            if (!snap.exists()) {
                Result.success(true)
            } else {
                val owner = snap.getString("ownerUid")
                Result.success(owner == uid)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun lookupNumber(sixDigitId: String): Result<NumberRegistryEntry?> {
        val docPath = "numberRegistry/$sixDigitId"
        return try {
            requireUserId()
            if (!sixDigitId.matches(Regex("^[0-9]{6}$"))) {
                return Result.success(null)
            }
            val snap = db.collection("numberRegistry").document(sixDigitId).get().await()
            val entry = if (snap.exists()) {
                snap.toObject(NumberRegistryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun claimSixDigitNumber(
        newNumber: String,
        displayName: String,
        photoUrl: String?,
        oldNumber: String
    ): Result<Unit> {
        val docPath = "numberRegistry/$newNumber"
        return try {
            val uid = requireUserId()
            require(newNumber.matches(Regex("^[0-9]{6}$"))) { "Nomor harus tepat 6 digit angka" }
            val safeName = displayName.trim().ifBlank { "Pengguna" }.take(50)
            val safePhoto = photoUrl?.take(500)

            val newRegRef = db.collection("numberRegistry").document(newNumber)
            val userRef = db.collection("users").document(uid)
            val oldRegRef = oldNumber
                .takeIf { it.matches(Regex("^[0-9]{6}$")) && it != newNumber }
                ?.let { db.collection("numberRegistry").document(it) }

            db.runTransaction { tx ->
                val newSnap = tx.get(newRegRef)
                val userSnap = tx.get(userRef)
                val oldSnap = oldRegRef?.let { tx.get(it) }

                if (newSnap.exists() && newSnap.getString("ownerUid") != uid) {
                    throw IllegalStateException("Nomor $newNumber sudah digunakan perangkat lain.")
                }

                if (oldSnap != null && oldSnap.exists() && oldSnap.getString("ownerUid") == uid) {
                    tx.delete(oldRegRef)
                }

                if (newSnap.exists()) {
                    val updateMap = mutableMapOf<String, Any>(
                        "displayName" to safeName,
                        "onlineStatus" to "online",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (safePhoto != null) updateMap["photoUrl"] = safePhoto
                    tx.update(newRegRef, updateMap)
                } else {
                    val regPayload = mapOf(
                        "sixDigitId" to newNumber,
                        "ownerUid" to uid,
                        "displayName" to safeName,
                        "photoUrl" to safePhoto,
                        "onlineStatus" to "online",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    tx.set(newRegRef, regPayload)
                }

                if (userSnap.exists()) {
                    tx.update(
                        userRef,
                        mapOf(
                            "sixDigitId" to newNumber,
                            "displayName" to safeName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(themeMode: String, dynamicBlur: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val docPath = "users/$uid"
        return try {
            val safeTheme = if (themeMode in listOf("system", "dark", "light")) themeMode else "system"
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "themeMode" to safeTheme,
                        "dynamicBlur" to dynamicBlur,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- CONTACTS ---

    fun observeContacts(userId: String): Flow<List<ContactEntry>> = flow {
        val path = "users/$userId/contacts"
        emitAll(
            db.collection("users").document(userId).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ContactEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<ContactEntry> { it.favorite }.thenBy { it.nickname.lowercase() })
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreException()
                    if (auth.currentUser?.uid == userId && unwrapped is Exception) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveContact(contactNumber: String, nickname: String, favorite: Boolean = false): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val docPath = "users/$uid/contacts/$contactNumber"
        return try {
            require(contactNumber.matches(Regex("^[0-9]{6}$"))) { "Nomor kontak harus 6 digit" }
            val safeNick = nickname.trim().ifBlank { "Kontak $contactNumber" }.take(50)
            val entry = lookupNumber(contactNumber).getOrNull()
                ?: return Result.failure(IllegalStateException("Nomor $contactNumber belum terdaftar di KOKORO"))

            val ref = db.collection("users").document(uid).collection("contacts").document(contactNumber)
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "nickname" to safeNick,
                        "favorite" to favorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "contactNumber" to contactNumber,
                        "contactUid" to entry.ownerUid,
                        "nickname" to safeNick,
                        "favorite" to favorite,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(contactNumber: String, favorite: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val docPath = "users/$uid/contacts/$contactNumber"
        return try {
            db.collection("users").document(uid).collection("contacts").document(contactNumber)
                .update(
                    mapOf(
                        "favorite" to favorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contactNumber: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val docPath = "users/$uid/contacts/$contactNumber"
        return try {
            db.collection("users").document(uid).collection("contacts").document(contactNumber)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- CALL HISTORY ---

    fun observeCallHistory(userId: String): Flow<List<CallHistoryEntry>> = flow {
        val path = "users/$userId/callHistory"
        emitAll(
            db.collection("users").document(userId).collection("callHistory")
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreException()
                    if (auth.currentUser?.uid == userId && unwrapped is Exception) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addCallHistory(
        peerNumber: String,
        peerUid: String,
        peerName: String,
        direction: CallDirection,
        callType: CallMediaType,
        durationSeconds: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val docRef = db.collection("users").document(uid).collection("callHistory").document()
        return try {
            docRef.set(
                mapOf(
                    "peerNumber" to peerNumber,
                    "peerUid" to peerUid,
                    "peerName" to peerName.ifBlank { peerNumber }.take(50),
                    "direction" to direction.wire,
                    "callType" to callType.wire,
                    "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCallHistory(historyId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val docPath = "users/$uid/callHistory/$historyId"
        return try {
            db.collection("users").document(uid).collection("callHistory").document(historyId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllCallHistory(): Result<Int> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val colPath = "users/$uid/callHistory"
        return try {
            val colRef = db.collection("users").document(uid).collection("callHistory")
            val snap = colRef.get().await()
            if (snap.isEmpty) return Result.success(0)
            var deleted = 0
            snap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
                deleted += chunk.size
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }

    // --- MESSAGING ---

    fun observeConversations(userId: String): Flow<List<ConversationThread>> = flow {
        val path = "conversations"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", userId)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ConversationThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreException()
                    if (auth.currentUser?.uid == userId && unwrapped is Exception) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("participantUids", userId)
                .limit(200)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreException()
                    if (auth.currentUser?.uid == userId && unwrapped is Exception) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendMessage(
        myProfile: UserProfile,
        peerEntry: NumberRegistryEntry,
        text: String,
        messageType: String = "text"
    ): Result<String> {
        val trimmed = text.trim().take(1000)
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Pesan tidak boleh kosong"))
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        if (peerEntry.ownerUid.isBlank()) return Result.failure(IllegalArgumentException("ID penerima tidak valid"))
        if (uid == peerEntry.ownerUid) return Result.failure(IllegalArgumentException("Tidak bisa mengirim pesan ke nomor sendiri"))
        if (!myProfile.sixDigitId.matches(Regex("^[0-9]{6}$"))) {
            return Result.failure(IllegalArgumentException("Nomor 6-digit Anda belum aktif"))
        }
        if (!peerEntry.sixDigitId.matches(Regex("^[0-9]{6}$"))) {
            return Result.failure(IllegalArgumentException("Nomor 6-digit tujuan tidak valid"))
        }

        val convId = buildConversationId(uid, peerEntry.ownerUid)
        val convRef = db.collection("conversations").document(convId)
        val msgRef = convRef.collection("messages").document()

        return try {
            val isMeFirst = uid <= peerEntry.ownerUid
            val pAUid = if (isMeFirst) uid else peerEntry.ownerUid
            val pANum = if (isMeFirst) myProfile.sixDigitId else peerEntry.sixDigitId
            val pAName = (if (isMeFirst) myProfile.displayName else peerEntry.displayName)
                .trim().ifBlank { pANum }.take(50)
            val pBUid = if (isMeFirst) peerEntry.ownerUid else uid
            val pBNum = if (isMeFirst) peerEntry.sixDigitId else myProfile.sixDigitId
            val pBName = (if (isMeFirst) peerEntry.displayName else myProfile.displayName)
                .trim().ifBlank { pBNum }.take(50)

            val msgPayload = mapOf(
                "senderUid" to uid,
                "senderNumber" to myProfile.sixDigitId,
                "recipientUid" to peerEntry.ownerUid,
                "participantUids" to listOf(pAUid, pBUid),
                "text" to trimmed,
                "messageType" to if (messageType == "call_invite") "call_invite" else "text",
                "createdAt" to FieldValue.serverTimestamp()
            )

            val updatePayload = mapOf(
                "participantANumber" to pANum,
                "participantAName" to pAName,
                "participantBNumber" to pBNum,
                "participantBName" to pBName,
                "lastMessageText" to trimmed,
                "lastSenderUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val createPayload = mapOf(
                "participantUids" to listOf(pAUid, pBUid),
                "participantAUid" to pAUid,
                "participantANumber" to pANum,
                "participantAName" to pAName,
                "participantBUid" to pBUid,
                "participantBNumber" to pBNum,
                "participantBName" to pBName,
                "lastMessageText" to trimmed,
                "lastSenderUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Deployed rules may deny get() when the conversation doc does not exist yet (resource == null).
            val convExists = try {
                convRef.get().await().exists()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) false else throw e
            }

            suspend fun commitUpdate() {
                val batch = db.batch()
                batch.update(convRef, updatePayload)
                batch.set(msgRef, msgPayload)
                batch.commit().await()
            }

            suspend fun commitCreate() {
                val batch = db.batch()
                batch.set(convRef, createPayload)
                batch.set(msgRef, msgPayload)
                batch.commit().await()
            }

            if (convExists) {
                commitUpdate()
            } else {
                try {
                    commitCreate()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: FirebaseFirestoreException) {
                    // Handle race or previously-existing doc where get() was denied.
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        commitUpdate()
                    } else {
                        throw e
                    }
                }
            }

            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, convRef.path)
            Result.failure(e)
        }
    }

    // --- WEBRTC CALL SIGNALING ---

    fun observeMyCallSessions(userId: String): Flow<List<CallSession>> = flow {
        val path = "calls"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", userId)
                .limit(25)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreException()
                    if (auth.currentUser?.uid == userId && unwrapped is Exception) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getCallSession(callId: String): CallSession? {
        return try {
            requireUserId()
            val snap = db.collection("calls").document(callId).get().await()
            if (snap.exists()) snap.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "calls/$callId")
            null
        }
    }

    fun observeCallSession(callId: String): Flow<CallSession?> = flow {
        val path = "calls/$callId"
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreException()
                    if (auth.currentUser != null && unwrapped is Exception) {
                        handleFirestoreError(unwrapped, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCallSession(
        callId: String,
        caller: UserProfile,
        callee: NumberRegistryEntry,
        callType: CallMediaType,
        sdpOffer: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val docPath = "calls/$callId"
        return try {
            val payload = mapOf(
                "callerUid" to uid,
                "callerNumber" to caller.sixDigitId,
                "callerName" to caller.displayName.ifBlank { caller.sixDigitId }.take(50),
                "calleeUid" to callee.ownerUid,
                "calleeNumber" to callee.sixDigitId,
                "calleeName" to callee.displayName.ifBlank { callee.sixDigitId }.take(50),
                "participantUids" to listOf(uid, callee.ownerUid),
                "callType" to callType.wire,
                "status" to "ringing",
                "sdpOffer" to sdpOffer.take(25000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("calls").document(callId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun answerCallSession(callId: String, sdpAnswer: String): Result<Unit> {
        val docPath = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId)
                .update(
                    mapOf(
                        "status" to "connected",
                        "sdpAnswer" to sdpAnswer.take(25000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: String): Result<Unit> {
        val docPath = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId)
                .update(
                    mapOf(
                        "status" to status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val ref = db.collection("calls").document(callId).collection("candidates").document()
        return try {
            ref.set(
                mapOf(
                    "senderUid" to uid,
                    "participantUids" to participantUids,
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 20),
                    "candidate" to candidate.take(4096),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeIceCandidates(callId: String, userId: String): Flow<List<IceCandidateDoc>> = flow {
        val path = "calls/$callId/candidates"
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(IceCandidateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreException()
                    if (auth.currentUser?.uid == userId && unwrapped is Exception) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }
}
