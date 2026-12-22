package com.localllm.shared.core.server

import com.localllm.android.server.HttpWireWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.EOFException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.Semaphore

/** One request per connection. Reserve capacity before dispatching work to the IO pool. */
class HttpAdmission {
    private val connections = Semaphore(24)
    private val bodies = Semaphore(4)
    private val pending = mutableMapOf<InetAddress, Int>()

    @Synchronized
    private fun reserve(peer: InetAddress): Boolean {
        val count = pending[peer] ?: 0
        if (count >= (if (peer.isLoopbackAddress) 12 else 4) || !connections.tryAcquire()) return false
        pending[peer] = count + 1
        return true
    }

    @Synchronized
    private fun releaseHeader(peer: InetAddress) {
        val left = pending.getValue(peer) - 1
        if (left == 0) pending.remove(peer) else pending[peer] = left
    }

    fun dispatch(scope: CoroutineScope, socket: Socket, handle: suspend (HttpRequest) -> Unit) {
        val peer = socket.inetAddress
        if (!reserve(peer)) {
            reject(socket, 429, "Too Many Requests")
            runCatching { socket.close() }
            return
        }
        val deadline = System.nanoTime() + 5_000_000_000L
        var admitted = false
        scope.launch {
            try {
                val source = DeadlineStream(socket, deadline)
                val input = source.buffered()
                val head = HttpHead.parse(input)
                releaseHeader(peer)
                admitted = true
                handle(HttpRequest(head, socket, input, source, bodies))
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpError) {
                reject(socket, e.status, e.reason)
            } catch (_: SocketTimeoutException) {
                reject(socket, 408, "Request Timeout")
            } catch (_: IOException) {
                // Peer disconnected or sent a truncated message.
            } catch (_: Exception) {
                // Isolate individual request failures from the listener job.
                reject(socket, 400, "Bad Request")
            }
        }.invokeOnCompletion {
            if (!admitted) releaseHeader(peer)
            connections.release()
            runCatching { socket.close() }
        }
    }

    private fun reject(socket: Socket, status: Int, reason: String) {
        runCatching {
            HttpWireWriter.sendResponse(socket.getOutputStream(), status, reason, "text/plain", reason, null)
        }
    }
}

internal class HttpError(val status: Int = 400, val reason: String = "Bad Request") : IOException(reason)

/** Set the remaining time on the socket itself before every blocking read, below buffering. */
internal class DeadlineStream(private val socket: Socket, var deadline: Long) :
    FilterInputStream(socket.getInputStream()) {
    private fun arm() {
        val remaining = deadline - System.nanoTime()
        if (remaining <= 0L) throw SocketTimeoutException()
        socket.soTimeout = ((remaining + 999_999L) / 1_000_000L).toInt()
    }

    override fun read(): Int {
        arm()
        return super.read()
    }

    override fun read(bytes: ByteArray, off: Int, len: Int): Int {
        arm()
        return super.read(bytes, off, len)
    }
}

internal data class HttpHead(val method: String, val path: String, val headers: Map<String, String>) {
    companion object {
        private val name = Regex("[a-z0-9!#%&'*+.^_`|~-]+")
        fun parse(input: InputStream): HttpHead {
            var remaining = 32 * 1024
            val buffer = ByteArray(8192)
            fun line(): String {
                var size = 0
                while (true) {
                    if (--remaining < 0) tooLarge()
                    val b = input.read()
                    if (b == -1) throw EOFException()
                    if (b == 10) {
                        if (size > 0 && buffer[size - 1] == 13.toByte()) size--
                        return String(buffer, 0, size, Charsets.US_ASCII)
                    }
                    if (size >= buffer.size) tooLarge()
                    if ((size > 0 && buffer[size - 1] == 13.toByte()) ||
                        (b !in 32..126 && b != 13 && b != 9)) throw HttpError()
                    buffer[size++] = b.toByte()
                }
            }

            val request = line().split(' ', limit = 3)
            if (request.size != 3 || !request[1].startsWith('/') ||
                request[2] !in listOf("HTTP/1.0", "HTTP/1.1")) throw HttpError()
            val headers = mutableMapOf<String, String>()
            var count = 0
            while (true) {
                val header = line()
                if (header.isEmpty()) break
                if (++count > 100) tooLarge()
                val colon = header.indexOf(':')
                if (colon <= 0) throw HttpError()
                val key = header.substring(0, colon).lowercase()
                if (!name.matches(key)) throw HttpError()
                if (key == "transfer-encoding") throw HttpError(411, "Length Required")
                if (key in headers && key in setOf("content-length", "authorization", "x-api-key", "x-offcon-pin")) {
                    throw HttpError()
                }
                headers[key] = header.substring(colon + 1).trim()
            }
            return HttpHead(request[0].uppercase(), request[1].substringBefore('?'), headers)
        }

        private fun tooLarge(): Nothing = throw HttpError(431, "Request Header Fields Too Large")
    }

    fun length(max: Int): Int {
        val text = headers["content-length"] ?: return 0
        if (text.isEmpty() || text.any { it !in '0'..'9' }) throw HttpError()
        return text.toIntOrNull()?.takeIf { it <= max } ?: throw HttpError(413, "Content Too Large")
    }
}

class HttpRequest internal constructor(
    private val head: HttpHead,
    private val socket: Socket,
    private val input: InputStream,
    private val source: DeadlineStream,
    private val bodies: Semaphore
) {
    val method get() = head.method
    val path get() = head.path
    val headers get() = head.headers
    val output get() = socket.getOutputStream()
    val peer get() = socket.inetAddress

    /** Only called after authentication. Bound allocation and the whole request handling lifetime. */
    suspend fun withBody(maxBytes: Int, process: suspend (String) -> Unit) {
        val length = head.length(maxBytes)
        if (length == 0) return process("")
        if (!bodies.tryAcquire()) throw HttpError(429, "Too Many Requests")
        try {
            source.deadline = System.nanoTime() + 15_000_000_000L
            if (headers["expect"].equals("100-continue", ignoreCase = true)) HttpWireWriter.sendContinue(output)
            process(readBody(input, length))
        } finally {
            bodies.release()
        }
    }

    companion object {
        internal fun readBody(input: InputStream, length: Int): String {
            val data = ByteArray(length)
            var offset = 0
            while (offset < length) {
                val n = input.read(data, offset, length - offset)
                if (n <= 0) throw EOFException()
                offset += n
            }
            return String(data, Charsets.UTF_8)
        }
    }
}
