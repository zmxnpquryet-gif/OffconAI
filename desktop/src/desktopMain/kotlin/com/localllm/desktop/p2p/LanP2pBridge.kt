package com.localllm.desktop.p2p

import com.localllm.shared.core.server.HttpAdmission
import com.localllm.shared.core.server.HttpRequest
import com.localllm.android.server.HttpWireWriter
import com.localllm.shared.core.crypto.AesGcmCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.SecretKey

data class LanPairingInfo(
    val hostIp: String,
    val port: Int,
    val pin: String,
    val keyBase64: String,
    val qrUri: String
)

/**
 * Opt-in (default OFF) Desktop <-> Android QR LAN P2P Bridge.
 *
 * When explicitly enabled:
 *  - Generates an ephemeral 6-digit PIN + 256-bit AES-GCM session key
 *  - Publishes a scannable `offcon://pair?...` QR payload for Android OffconAI
 *  - Accepts PIN-authenticated AES-256-GCM encrypted LAN envelopes for:
 *      - `/p2p/ping` (handshake verification)
 *      - `/p2p/sync` (cloudless encrypted conversation sync)
 *      - `/p2p/rag` (offload desktop folder RAG search to Android)
 */
class LanP2pBridge(
    private val onRagQuery: suspend (String) -> String = { "[]" },
    private val onSyncEnvelope: suspend (String) -> String = { """{"status":"synced"}""" }
) {
    private val admission = HttpAdmission()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var acceptJob: Job? = null
    @Volatile private var sessionKey: SecretKey? = null
    @Volatile var pairingInfo: LanPairingInfo? = null
        private set

    val isRunning: Boolean get() = running.get()

    fun start(bindHost: String = "0.0.0.0", port: Int = 0): LanPairingInfo {
        if (running.get() && pairingInfo != null) return pairingInfo!!
        stop()
        val key = AesGcmCipher.generateKey()
        val pin = generateSixDigitPin()
        val sock = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(InetAddress.getByName(bindHost), port), 16)
        }
        val actualPort = sock.localPort
        val hostIp = detectLanIpv4()
        val keyB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(key.encoded)
        val qrUri = "offcon://pair?host=$hostIp&port=$actualPort&pin=$pin&key=$keyB64"
        val info = LanPairingInfo(hostIp, actualPort, pin, keyB64, qrUri)

        sessionKey = key
        serverSocket = sock
        pairingInfo = info
        running.set(true)

        acceptJob = scope.launch {
            while (running.get() && !sock.isClosed) {
                val client = try {
                    sock.accept()
                } catch (_: Throwable) {
                    break
                }
                admission.dispatch(this, client) { handleClient(it, pin, key) }
            }
        }
        return info
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        sessionKey = null
        pairingInfo = null
    }

    private suspend fun handleClient(request: HttpRequest, expectedPin: String, key: SecretKey) {
        val output = request.output
        val path = request.path
        val headers = request.headers
        val pinHeader = headers["x-offcon-pin"].orEmpty()
        if (!MessageDigest.isEqual(pinHeader.toByteArray(), expectedPin.toByteArray())) {
            HttpWireWriter.sendResponse(output, 401, "Unauthorized", "application/json", """{"error":"Invalid PIN"}""", null)
            return
        }
        request.withBody(4 * 1024 * 1024) { rawBody ->
            val decrypted = AesGcmCipher.decryptEnvelope(rawBody.trim(), key)
            val responsePlain = when (path) {
                "/p2p/ping" -> JSONObject().put("status", "paired").put("host", pairingInfo?.hostIp ?: "").toString()
                "/p2p/rag" -> {
                    val query = runCatching { JSONObject(decrypted).optString("query") }.getOrDefault(decrypted)
                    onRagQuery(query)
                }
                "/p2p/sync" -> {
                    onSyncEnvelope(decrypted)
                }
                else -> {
                    HttpWireWriter.sendResponse(output, 404, "Not Found", "application/json", """{"error":"Unknown P2P route"}""", null)
                    return@withBody
                }
            }
            val encryptedResp = AesGcmCipher.encrypt(responsePlain, key)
            HttpWireWriter.sendResponse(output, 200, "OK", "text/plain", encryptedResp, null)
        }
    }

    private fun generateSixDigitPin(): String =
        "%06d".format(SecureRandom().nextInt(1_000_000))

    private fun detectLanIpv4(): String = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull() ?: "127.0.0.1"
}
