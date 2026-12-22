package com.localllm.android.p2p

import com.localllm.shared.core.crypto.AesGcmCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.Base64
import java.util.concurrent.TimeUnit

data class LanPeerPairing(
    val host: String,
    val port: Int,
    val pin: String,
    val keyBase64: String
) {
    val baseUrl: String get() = "http://$host:$port"
}

/**
 * Opt-in Android client for Desktop <-> Android QR LAN P2P pairing.
 * Parses `offcon://pair?host=...&port=...&pin=...&key=...` QR URIs and communicates
 * with the desktop [LanP2pBridge] using PIN header + AES-256-GCM encrypted envelopes.
 */
class AndroidLanP2pClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    suspend fun ping(peer: LanPeerPairing): Result<JSONObject> = sendEncrypted(peer, "/p2p/ping", "{}")

    suspend fun queryDesktopRag(peer: LanPeerPairing, query: String): Result<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("query", query).toString()
        sendEncryptedRaw(peer, "/p2p/rag", payload)
    }

    suspend fun syncConversations(peer: LanPeerPairing, envelopeJson: String): Result<String> =
        sendEncryptedRaw(peer, "/p2p/sync", envelopeJson)

    private suspend fun sendEncrypted(peer: LanPeerPairing, path: String, plaintext: String): Result<JSONObject> =
        sendEncryptedRaw(peer, path, plaintext).mapCatching { JSONObject(it) }

    private suspend fun sendEncryptedRaw(peer: LanPeerPairing, path: String, plaintext: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val key = AesGcmCipher.keyFromBytes(Base64.getUrlDecoder().decode(peer.keyBase64))
                val sealed = AesGcmCipher.encrypt(plaintext, key)
                val req = Request.Builder()
                    .url("${peer.baseUrl}$path")
                    .header("X-Offcon-Pin", peer.pin)
                    .post(sealed.toRequestBody("text/plain; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("LAN P2P HTTP ${resp.code}")
                    val body = resp.body?.string().orEmpty().trim()
                    AesGcmCipher.decryptEnvelope(body, key)
                }
            }
        }

    companion object {
        fun parsePairingUri(qrText: String): LanPeerPairing? = runCatching {
            val uri = URI(qrText.trim())
            if (uri.scheme != "offcon" || uri.host != "pair") return null
            val params = uri.rawQuery.orEmpty()
                .split('&')
                .mapNotNull { kv ->
                    val idx = kv.indexOf('=')
                    if (idx > 0) kv.substring(0, idx) to kv.substring(idx + 1) else null
                }
                .toMap()
            val host = params["host"]?.takeIf { it.isNotBlank() } ?: return null
            val port = params["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            val pin = params["pin"]?.takeIf { it.length == 6 && it.all(Char::isDigit) } ?: return null
            val key = params["key"]?.takeIf { Base64.getUrlDecoder().decode(it).size == 32 } ?: return null
            LanPeerPairing(host = host, port = port, pin = pin, keyBase64 = key)
        }.getOrNull()
    }
}
