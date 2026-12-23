package com.example.call

import android.content.Context
import org.webrtc.PeerConnection

/**
 * Persisted optional TURN relay configuration so users behind symmetric NAT / CGNAT
 * can reliably complete WebRTC voice and video calls without hardcoding credentials.
 */
data class TurnConfig(
    val url: String = "",
    val username: String = "",
    val credential: String = ""
) {
    val isConfigured: Boolean
        get() = isValidTurnUrl(url)

    companion object {
        private const val PREFS_NAME = "kokoro_webrtc_prefs"
        private const val KEY_TURN_URL = "turn_url"
        private const val KEY_TURN_USERNAME = "turn_username"
        private const val KEY_TURN_CREDENTIAL = "turn_credential"

        val DEFAULT_STUN_URLS = listOf(
            "stun:stun.l.google.com:19302",
            "stun:stun1.l.google.com:19302",
            "stun:stun2.l.google.com:19302"
        )

        fun isValidTurnUrl(raw: String): Boolean {
            val cleaned = raw.trim().lowercase()
            return (cleaned.startsWith("turn:") || cleaned.startsWith("turns:")) &&
                cleaned.length > 6 &&
                !cleaned.contains(" ")
        }

        fun load(context: Context): TurnConfig {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return TurnConfig(
                url = prefs.getString(KEY_TURN_URL, "").orEmpty().trim(),
                username = prefs.getString(KEY_TURN_USERNAME, "").orEmpty().trim(),
                credential = prefs.getString(KEY_TURN_CREDENTIAL, "").orEmpty()
            )
        }

        fun save(context: Context, config: TurnConfig): Result<TurnConfig> {
            val cleanUrl = config.url.trim()
            if (cleanUrl.isNotEmpty() && !isValidTurnUrl(cleanUrl)) {
                return Result.failure(
                    IllegalArgumentException("URL TURN harus diawali turn: atau turns: (contoh: turn:host:3478)")
                )
            }
            val cleaned = TurnConfig(
                url = cleanUrl,
                username = config.username.trim(),
                credential = config.credential
            )
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_TURN_URL, cleaned.url)
                .putString(KEY_TURN_USERNAME, cleaned.username)
                .putString(KEY_TURN_CREDENTIAL, cleaned.credential)
                .apply()
            return Result.success(cleaned)
        }

        fun buildIceServers(turnConfig: TurnConfig): List<PeerConnection.IceServer> {
            val servers = DEFAULT_STUN_URLS.map { stun ->
                PeerConnection.IceServer.builder(stun).createIceServer()
            }.toMutableList()

            if (turnConfig.isConfigured) {
                val builder = PeerConnection.IceServer.builder(turnConfig.url.trim())
                if (turnConfig.username.isNotBlank()) {
                    builder.setUsername(turnConfig.username.trim())
                }
                if (turnConfig.credential.isNotEmpty()) {
                    builder.setPassword(turnConfig.credential)
                }
                servers.add(builder.createIceServer())
            }
            return servers
        }
    }
}
