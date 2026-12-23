package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local anti-spam blocklist for 6-digit KOKORO numbers.
 * Kept on-device in SharedPreferences so blocking works immediately without extra Firestore rules.
 */
object BlockedNumbersStore {
    private const val PREFS_NAME = "kokoro_blocked_numbers"
    private const val KEY_NUMBERS = "blocked_six_digit_set"

    private val _blockedNumbers = MutableStateFlow<Set<String>>(emptySet())
    val blockedNumbers: StateFlow<Set<String>> = _blockedNumbers.asStateFlow()

    @Volatile
    private var loaded = false

    fun normalizeSixDigit(raw: String): String? {
        val clean = raw.filter { it.isDigit() }
        return clean.takeIf { it.length == 6 }
    }

    fun ensureLoaded(context: Context): Set<String> {
        if (!loaded) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getStringSet(KEY_NUMBERS, emptySet()).orEmpty()
                .mapNotNull(::normalizeSixDigit)
                .toSet()
            _blockedNumbers.value = saved
            loaded = true
        }
        return _blockedNumbers.value
    }

    fun isBlocked(context: Context, rawNumber: String): Boolean {
        val clean = normalizeSixDigit(rawNumber) ?: return false
        return clean in ensureLoaded(context)
    }

    fun block(context: Context, rawNumber: String): Boolean {
        val clean = normalizeSixDigit(rawNumber) ?: return false
        val next = ensureLoaded(context) + clean
        persist(context, next)
        return true
    }

    fun unblock(context: Context, rawNumber: String): Boolean {
        val clean = normalizeSixDigit(rawNumber) ?: return false
        val next = ensureLoaded(context) - clean
        persist(context, next)
        return true
    }

    private fun persist(context: Context, updated: Set<String>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putStringSet(KEY_NUMBERS, updated).apply()
        _blockedNumbers.value = updated
        loaded = true
    }
}
