package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CallHistoryEntry
import com.example.data.ChatMessage
import com.example.data.ContactEntry
import com.example.data.ConversationThread
import com.example.data.HexaRepository
import com.example.data.NumberRegistryEntry
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.unwrapFirestoreException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AvailabilityStatus {
    IDLE, CHECKING, AVAILABLE, TAKEN, INVALID
}

data class ClaimNumberUiState(
    val digits: String = "",
    val availability: AvailabilityStatus = AvailabilityStatus.IDLE,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

data class DialerLookupState(
    val digits: String = "",
    val isLoading: Boolean = false,
    val foundEntry: NumberRegistryEntry? = null,
    val notFound: Boolean = false
)

class MainViewModel(
    private val repository: HexaRepository,
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser
) : ViewModel() {

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val root = error.unwrapFirestoreException()
            Log.w(TAG, "Error observing profile", root)
            emit(UiState.Error(root.localizedMessage ?: "Gagal memuat profil"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val contacts: StateFlow<UiState<List<ContactEntry>>> = repository.observeContacts(currentUserId)
        .map<List<ContactEntry>, UiState<List<ContactEntry>>> { UiState.Success(it) }
        .catch { error ->
            val root = error.unwrapFirestoreException()
            Log.w(TAG, "Error observing contacts", root)
            emit(UiState.Error(root.localizedMessage ?: "Gagal memuat kontak"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val callHistory: StateFlow<UiState<List<CallHistoryEntry>>> = repository.observeCallHistory(currentUserId)
        .map<List<CallHistoryEntry>, UiState<List<CallHistoryEntry>>> { UiState.Success(it) }
        .catch { error ->
            val root = error.unwrapFirestoreException()
            Log.w(TAG, "Error observing call history", root)
            emit(UiState.Error(root.localizedMessage ?: "Gagal memuat riwayat panggilan"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val conversations: StateFlow<UiState<List<ConversationThread>>> = repository.observeConversations(currentUserId)
        .map<List<ConversationThread>, UiState<List<ConversationThread>>> { UiState.Success(it) }
        .catch { error ->
            val root = error.unwrapFirestoreException()
            Log.w(TAG, "Error observing conversations", root)
            emit(UiState.Error(root.localizedMessage ?: "Gagal memuat pesan"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<UiState<List<ChatMessage>>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(convId, currentUserId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val root = error.unwrapFirestoreException()
                        Log.w(TAG, "Error observing messages", root)
                        emit(UiState.Error(root.localizedMessage ?: "Gagal memuat isi pesan"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _inCallConversationId = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val inCallMessages: StateFlow<List<ChatMessage>> = _inCallConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeMessages(convId, currentUserId)
                    .catch { emit(emptyList()) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    fun setInCallPeerUid(peerUid: String?) {
        _inCallConversationId.value = peerUid?.takeIf { it.isNotBlank() }?.let {
            com.example.data.buildConversationId(currentUserId, it)
        }
    }

    private val _claimState = MutableStateFlow(ClaimNumberUiState())
    val claimState: StateFlow<ClaimNumberUiState> = _claimState.asStateFlow()

    private val _dialerState = MutableStateFlow(DialerLookupState())
    val dialerState: StateFlow<DialerLookupState> = _dialerState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var claimCheckJob: Job? = null
    private var dialerLookupJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(firebaseUser)
        }
    }

    fun onClaimDigitAppend(digit: Char) {
        val current = _claimState.value.digits
        if (current.length < 6 && digit.isDigit()) {
            updateClaimDigits(current + digit)
        }
    }

    fun onClaimBackspace() {
        val current = _claimState.value.digits
        if (current.isNotEmpty()) {
            updateClaimDigits(current.dropLast(1))
        }
    }

    fun updateClaimDigits(raw: String) {
        val clean = raw.filter { it.isDigit() }.take(6)
        _claimState.update {
            it.copy(
                digits = clean,
                errorMessage = null,
                availability = if (clean.length == 6) AvailabilityStatus.CHECKING else AvailabilityStatus.IDLE
            )
        }
        claimCheckJob?.cancel()
        if (clean.length == 6) {
            claimCheckJob = viewModelScope.launch {
                delay(250L)
                val res = repository.checkNumberAvailability(clean)
                _claimState.update { state ->
                    if (state.digits != clean) state
                    else state.copy(
                        availability = when {
                            res.isFailure -> AvailabilityStatus.INVALID
                            res.getOrNull() == true -> AvailabilityStatus.AVAILABLE
                            else -> AvailabilityStatus.TAKEN
                        }
                    )
                }
            }
        }
    }

    fun suggestRandomClaimNumber() {
        viewModelScope.launch {
            _claimState.update { it.copy(availability = AvailabilityStatus.CHECKING, errorMessage = null) }
            repeat(6) {
                val candidate = (100000..999999).random().toString()
                val available = repository.checkNumberAvailability(candidate).getOrDefault(false)
                if (available) {
                    _claimState.update {
                        it.copy(digits = candidate, availability = AvailabilityStatus.AVAILABLE)
                    }
                    return@launch
                }
            }
            _claimState.update {
                it.copy(errorMessage = "Belum menemukan nomor acak kosong, silakan ketik manual.")
            }
        }
    }

    fun submitClaimNumber(oldNumber: String, onSuccess: () -> Unit) {
        val digits = _claimState.value.digits
        if (digits.length != 6) {
            _claimState.update { it.copy(errorMessage = "Masukkan tepat 6 angka.") }
            return
        }
        viewModelScope.launch {
            _claimState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val profile = (userProfile.value as? UiState.Success)?.data
            val name = profile?.displayName ?: firebaseUser.displayName ?: "Pengguna KOKORO"
            val photo = profile?.photoUrl ?: firebaseUser.photoUrl?.toString()
            val result = repository.claimSixDigitNumber(
                newNumber = digits,
                displayName = name,
                photoUrl = photo,
                oldNumber = oldNumber
            )
            if (result.isSuccess) {
                _claimState.update { it.copy(isSubmitting = false) }
                _toastMessage.value = "Nomor $digits berhasil diklaim"
                onSuccess()
            } else {
                _claimState.update {
                    it.copy(
                        isSubmitting = false,
                        availability = AvailabilityStatus.TAKEN,
                        errorMessage = result.exceptionOrNull()?.localizedMessage ?: "Gagal mengklaim nomor"
                    )
                }
            }
        }
    }

    // --- DIALER ---

    fun onDialerDigitAppend(digit: Char) {
        val current = _dialerState.value.digits
        if (current.length < 6 && digit.isDigit()) {
            setDialerDigits(current + digit)
        }
    }

    fun onDialerBackspace() {
        val current = _dialerState.value.digits
        if (current.isNotEmpty()) {
            setDialerDigits(current.dropLast(1))
        }
    }

    fun clearDialer() {
        setDialerDigits("")
    }

    fun setDialerDigits(raw: String) {
        val clean = raw.filter { it.isDigit() }.take(6)
        _dialerState.update {
            DialerLookupState(
                digits = clean,
                isLoading = clean.length == 6
            )
        }
        dialerLookupJob?.cancel()
        if (clean.length == 6) {
            dialerLookupJob = viewModelScope.launch {
                delay(180L)
                val entry = repository.lookupNumber(clean).getOrNull()
                _dialerState.update { state ->
                    if (state.digits != clean) state
                    else state.copy(
                        isLoading = false,
                        foundEntry = entry,
                        notFound = entry == null
                    )
                }
            }
        }
    }

    // --- CONTACTS ---

    fun saveContact(number: String, nickname: String, favorite: Boolean = false, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.saveContact(number, nickname, favorite)
            if (res.isSuccess) {
                _toastMessage.value = "Kontak $number disimpan"
                onDone()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Gagal menyimpan kontak"
            }
        }
    }

    fun toggleFavorite(contactNumber: String, favorite: Boolean) {
        viewModelScope.launch {
            repository.toggleFavorite(contactNumber, favorite)
        }
    }

    fun deleteContact(contactNumber: String) {
        viewModelScope.launch {
            repository.deleteContact(contactNumber)
        }
    }

    fun deleteCallHistory(historyId: String) {
        viewModelScope.launch {
            repository.deleteCallHistory(historyId)
        }
    }

    // --- MESSAGING ---

    fun openConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
    }

    fun startChatWithSixDigit(
        sixDigitNumber: String,
        onPeerResolved: (NumberRegistryEntry) -> Unit
    ) {
        viewModelScope.launch {
            val entry = repository.lookupNumber(sixDigitNumber).getOrNull()
            if (entry != null) {
                onPeerResolved(entry)
            } else {
                _toastMessage.value = "Nomor $sixDigitNumber belum terdaftar"
            }
        }
    }

    fun sendMessageTo(
        peerEntry: NumberRegistryEntry,
        text: String,
        onSent: (String) -> Unit = {}
    ) {
        val profile = (userProfile.value as? UiState.Success)?.data ?: return
        if (profile.sixDigitId.isBlank()) {
            _toastMessage.value = "Pilih nomor 6-digit Anda terlebih dahulu"
            return
        }
        viewModelScope.launch {
            val res = repository.sendMessage(profile, peerEntry, text)
            if (res.isSuccess) {
                val convId = res.getOrNull().orEmpty()
                _activeConversationId.value = convId
                onSent(convId)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim pesan"
            }
        }
    }

    fun lookupAndExecute(sixDigitNumber: String, onFound: (NumberRegistryEntry) -> Unit) {
        viewModelScope.launch {
            val entry = repository.lookupNumber(sixDigitNumber).getOrNull()
            if (entry != null) {
                onFound(entry)
            } else {
                _toastMessage.value = "Nomor $sixDigitNumber tidak ditemukan"
            }
        }
    }

    // --- PREFERENCES ---

    fun updatePreferences(themeMode: String, dynamicBlur: Boolean) {
        viewModelScope.launch {
            repository.updatePreferences(themeMode, dynamicBlur)
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
