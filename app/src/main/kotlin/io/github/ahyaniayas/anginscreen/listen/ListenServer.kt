package io.github.ahyaniayas.anginscreen.listen

import android.content.res.AssetManager
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Method.GET
import fi.iki.elonen.NanoHTTPD.Response.Status
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLServerSocket
import org.bouncycastle.util.encoders.Base64
import org.json.JSONObject

// 20 ms of 16 kHz mono 16-bit PCM (320 samples * 2 bytes)
internal const val LISTEN_AUDIO_BYTES = 640

internal class ListenServer(
    private val host: String,
    openAsset: (String) -> ByteArray,
    private val tls: ListenTls,
    private val preferredHttpsPort: Int = DEFAULT_HTTPS_PORT,
    private val preferredSetupPort: Int = DEFAULT_SETUP_PORT,
) : AutoCloseable {

    constructor(host: String, assets: AssetManager, tls: ListenTls) : this(
        host = host,
        openAsset = { name -> assets.open("listen/$name").use { it.readBytes() } },
        tls = tls,
    )

    private data class Asset(val mime: String, val bytes: ByteArray)
    private data class HttpReply(
        val code: Int,
        val reason: String,
        val mime: String = "text/plain; charset=utf-8",
        val body: ByteArray = EMPTY_BYTES,
        val location: String? = null,
    )

    private val styleBytes = openAsset("style.css")
    private val content = mapOf(
        "/listen/" to Asset("text/html; charset=utf-8", openAsset("index.html")),
        "/listen/style.css" to Asset("text/css; charset=utf-8", styleBytes),
        "/listen/sender.js" to Asset("text/javascript; charset=utf-8", openAsset("sender.js")),
        "/listen/capture.js" to Asset("text/javascript; charset=utf-8", openAsset("capture.js")),
    )
    private val random = SecureRandom()
    private val pin = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000))
    private val code = randomToken()
    // Cap queue at 3 x 20ms = 60ms max jitter backlog so delayed packets never accumulate latency
    private val frames = ArrayBlockingQueue<ByteArray>(3)
    private val lock = Any()
    private var sender: String? = null
    private var lastAudio = 0L
    private var failedPins = 0
    private var pinWindow = nowMs()
    private var budget = MAX_FRAME_BUDGET
    private var budgetAt = 0L

    @Volatile private var running = false
    private var secureSocket: SSLServerSocket? = null
    private var executor: ExecutorService? = null
    private val activeSockets = Collections.newSetFromMap(ConcurrentHashMap<Socket, Boolean>())
    private var setup: NanoHTTPD? = null

    private val address: String
        get() = "https://$host:${checkNotNull(secureSocket).localPort}/listen/"

    fun start(): ListenSession {
        val httpsServer = bindSecureSocket(preferredHttpsPort)
        secureSocket = httpsServer
        running = true
        val pool = Executors.newCachedThreadPool { task ->
            Thread(task, "ListenHttpsWorker").apply { isDaemon = true }
        }
        executor = pool
        Thread({ acceptLoop(httpsServer, pool) }, "ListenHttpsAccept").apply {
            isDaemon = true
            start()
        }

        val setupServer = try {
            bindSetupServer(preferredSetupPort)
        } catch (failure: Exception) {
            close()
            throw failure
        }
        setup = setupServer
        return ListenSession(
            address = address,
            pin = pin,
            pairingUrl = "$address#code=$code",
            setupAddress = "http://$host:${setupServer.listeningPort}/",
        )
    }

    fun nextFrame(): ByteArray? {
        synchronized(lock) {
            if (sender != null && nowMs() - lastAudio > 12_000) disconnectSender()
        }
        return frames.poll(500, TimeUnit.MILLISECONDS)
    }

    private fun bindSecureSocket(preferredPort: Int): SSLServerSocket {
        val candidates = if (preferredPort != 0) intArrayOf(preferredPort, 0) else intArrayOf(0)
        var lastFailure: IOException? = null
        for (port in candidates) {
            val server = tls.socketFactory.createServerSocket() as SSLServerSocket
            try {
                server.reuseAddress = true
                server.enabledProtocols = tls.protocols
                server.useClientMode = false
                server.wantClientAuth = false
                server.needClientAuth = false
                server.bind(InetSocketAddress("0.0.0.0", port), 16)
                return server
            } catch (failure: IOException) {
                runCatching { server.close() }
                lastFailure = failure
            }
        }
        throw checkNotNull(lastFailure)
    }

    private fun bindSetupServer(preferredPort: Int): NanoHTTPD {
        val candidates = if (preferredPort != 0) intArrayOf(preferredPort, 0) else intArrayOf(0)
        var lastFailure: IOException? = null
        for (port in candidates) {
            val candidate = object : NanoHTTPD("0.0.0.0", port) {
                override fun serve(request: IHTTPSession): Response = replyToSetup(request)
                override fun useGzipWhenAccepted(r: Response): Boolean = false
            }
            try {
                candidate.start(SOCKET_TIMEOUT_MS)
                return candidate
            } catch (failure: IOException) {
                candidate.stop()
                lastFailure = failure
            }
        }
        throw checkNotNull(lastFailure)
    }

    private fun acceptLoop(server: SSLServerSocket, pool: ExecutorService) {
        while (running && !server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: IOException) {
                if (!running || server.isClosed) break
                continue
            }
            activeSockets.add(client)
            try {
                pool.execute {
                    try {
                        serveClient(client)
                    } finally {
                        activeSockets.remove(client)
                        runCatching { client.close() }
                    }
                }
            } catch (_: Exception) {
                activeSockets.remove(client)
                runCatching { client.close() }
            }
        }
    }

    private fun serveClient(socket: Socket) {
        runCatching {
            socket.tcpNoDelay = true
            socket.soTimeout = SOCKET_TIMEOUT_MS
            val input = BufferedInputStream(socket.inputStream, 4096)
            val output = BufferedOutputStream(socket.outputStream, 4096)

            while (running && !socket.isClosed) {
                val requestLine = readAsciiLine(input, 1024) ?: break
                if (requestLine.isEmpty()) continue
                val parts = requestLine.split(' ')
                if (parts.size < 2) break
                val method = parts[0]
                val path = parts[1].substringBefore('?')

                val headers = HashMap<String, String>(16)
                var headerLines = 0
                var validHeaders = true
                while (true) {
                    val line = readAsciiLine(input, 2048)
                    if (line == null) {
                        validHeaders = false
                        break
                    }
                    if (line.isEmpty()) break
                    if (++headerLines > 64) {
                        validHeaders = false
                        break
                    }
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        headers[line.substring(0, colon).trim().lowercase(Locale.ROOT)] =
                            line.substring(colon + 1).trim()
                    }
                }
                if (!validHeaders) break

                val isWsUpgrade = method == "GET" &&
                    path == "/listen/api/ws" &&
                    headers["upgrade"]?.equals("websocket", ignoreCase = true) == true
                if (isWsUpgrade) {
                    val wsKey = headers["sec-websocket-key"]
                    if (wsKey.isNullOrBlank() || headers["sec-fetch-site"] == "cross-site") {
                        writeHttpReply(output, HttpReply(403, "Forbidden"), closeConnection = true)
                    } else {
                        upgradeToWebSocket(socket, input, output, wsKey)
                    }
                    break
                }

                val closeRequested = headers["connection"]?.equals("close", ignoreCase = true) == true
                val reply = handleSecureHttp(method, path, headers, input)
                writeHttpReply(output, reply, closeConnection = closeRequested)
                if (closeRequested) break
            }
        }
    }

    private fun handleSecureHttp(
        method: String,
        path: String,
        headers: Map<String, String>,
        input: InputStream,
    ): HttpReply {
        if (method == "GET" && (path == "/" || path == "/listen")) {
            return HttpReply(302, "Found", location = "/listen/")
        }
        val asset = content[path]
        if (method == "GET" && asset != null) {
            return HttpReply(200, "OK", asset.mime, asset.bytes)
        }
        if (headers["sec-fetch-site"] == "cross-site") {
            return HttpReply(403, "Forbidden")
        }

        return when {
            path == "/listen/api/join" && method == "POST" -> {
                val body = readFixedBody(headers, input, 256) ?: return HttpReply(400, "Bad Request")
                val pairing = runCatching { JSONObject(body.decodeToString()) }.getOrNull()
                    ?: return HttpReply(400, "Bad Request")
                synchronized(lock) { join(pairing) }
            }
            path == "/listen/api/sender" && method == "DELETE" -> synchronized(lock) {
                if (!authorized(headers["authorization"])) HttpReply(404, "Not Found")
                else {
                    disconnectSender()
                    HttpReply(200, "OK")
                }
            }
            path == "/listen/api/sender" && method == "POST" -> {
                val audio = readFixedBody(headers, input, LISTEN_AUDIO_BYTES)
                if (audio == null || audio.size != LISTEN_AUDIO_BYTES) return HttpReply(400, "Bad Request")
                synchronized(lock) {
                    if (!acceptAudioFrame(headers["authorization"], audio)) HttpReply(404, "Not Found")
                    else HttpReply(200, "OK")
                }
            }
            else -> HttpReply(404, "Not Found")
        }
    }

    private fun upgradeToWebSocket(
        socket: Socket,
        input: InputStream,
        output: OutputStream,
        wsKey: String,
    ) {
        val accept = Base64.toBase64String(
            MessageDigest.getInstance("SHA-1").digest("$wsKey$WS_GUID".toByteArray(Charsets.ISO_8859_1))
        )
        val handshake = buildString {
            append("HTTP/1.1 101 Switching Protocols\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Accept: ").append(accept).append("\r\n\r\n")
        }
        output.write(handshake.toByteArray(Charsets.ISO_8859_1))
        output.flush()
        socket.soTimeout = SOCKET_TIMEOUT_MS

        val dataIn = DataInputStream(input)
        var authenticatedToken: String? = null
        try {
            while (running && !socket.isClosed) {
                val b0 = input.read()
                if (b0 < 0) break
                val b1 = input.read()
                if (b1 < 0) break

                val fin = (b0 and 0x80) != 0
                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                // RFC 6455 requires all client-to-server frames to be masked and unfragmented for our tiny control/PCM frames
                if (!masked || !fin) {
                    sendWsFrame(output, OPCODE_CLOSE, EMPTY_BYTES)
                    break
                }

                val payloadLen = when (val len7 = b1 and 0x7F) {
                    126 -> dataIn.readUnsignedShort()
                    127 -> {
                        sendWsFrame(output, OPCODE_CLOSE, EMPTY_BYTES)
                        break
                    }
                    else -> len7
                }
                if (payloadLen > MAX_WS_PAYLOAD_BYTES) {
                    sendWsFrame(output, OPCODE_CLOSE, EMPTY_BYTES)
                    break
                }

                val mask = ByteArray(4)
                dataIn.readFully(mask)
                val payload = ByteArray(payloadLen)
                if (payloadLen > 0) {
                    dataIn.readFully(payload)
                    for (i in 0 until payloadLen) {
                        payload[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
                    }
                }

                when (opcode) {
                    OPCODE_TEXT -> {
                        if (authenticatedToken != null) continue
                        val authHeader = payload.decodeToString().trim()
                        val validToken = synchronized(lock) {
                            if (authorized(authHeader)) {
                                lastAudio = nowMs()
                                sender
                            } else {
                                null
                            }
                        }
                        if (validToken == null) {
                            sendWsFrame(output, OPCODE_CLOSE, EMPTY_BYTES)
                            break
                        }
                        authenticatedToken = validToken
                    }
                    OPCODE_BINARY -> {
                        val token = authenticatedToken
                        if (token == null || payload.size != LISTEN_AUDIO_BYTES) {
                            sendWsFrame(output, OPCODE_CLOSE, EMPTY_BYTES)
                            break
                        }
                        val accepted = synchronized(lock) {
                            acceptAudioFrame("Bearer $token", payload)
                        }
                        if (!accepted) {
                            sendWsFrame(output, OPCODE_CLOSE, EMPTY_BYTES)
                            break
                        }
                    }
                    OPCODE_PING -> {
                        if (payload.size <= 125) {
                            synchronized(lock) {
                                if (authenticatedToken != null && sender == authenticatedToken) {
                                    lastAudio = nowMs()
                                }
                            }
                            sendWsFrame(output, OPCODE_PONG, payload)
                        }
                    }
                    OPCODE_PONG -> {
                        synchronized(lock) {
                            if (authenticatedToken != null && sender == authenticatedToken) {
                                lastAudio = nowMs()
                            }
                        }
                    }
                    OPCODE_CLOSE -> {
                        runCatching { sendWsFrame(output, OPCODE_CLOSE, EMPTY_BYTES) }
                        break
                    }
                    else -> {
                        sendWsFrame(output, OPCODE_CLOSE, EMPTY_BYTES)
                        break
                    }
                }
            }
        } catch (_: EOFException) {
            // Client closed stream
        } catch (_: IOException) {
            // Socket timeout or reset
        } finally {
            if (authenticatedToken != null) {
                synchronized(lock) {
                    if (sender == authenticatedToken) disconnectSender()
                }
            }
        }
    }

    private fun sendWsFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        require(payload.size <= 125)
        output.write(0x80 or (opcode and 0x0F))
        output.write(payload.size)
        if (payload.isNotEmpty()) output.write(payload)
        output.flush()
    }

    private fun join(pairing: JSONObject): HttpReply {
        val givenPin = pairing.optString("pin")
        val givenCode = pairing.optString("code")
        if (givenCode != code) {
            val now = nowMs()
            if (now - pinWindow >= 60_000) {
                pinWindow = now
                failedPins = 0
            }
            if (failedPins >= 30) return HttpReply(429, "Too Many Requests")
            if (givenPin != pin) {
                failedPins++
                return HttpReply(404, "Not Found")
            }
        }
        if (sender != null) return HttpReply(409, "Conflict")
        val credential = randomToken()
        sender = credential
        lastAudio = nowMs()
        budgetAt = lastAudio
        budget = MAX_FRAME_BUDGET
        val json = JSONObject().put("sender", credential).toString().toByteArray(Charsets.UTF_8)
        return HttpReply(201, "Created", "application/json; charset=utf-8", json)
    }

    // Returns false only when sender session is no longer authorized (404/close).
    // Momentary rate-limit bursts drop the excess packet silently to keep the live stream connected.
    private fun acceptAudioFrame(authorization: String?, audio: ByteArray): Boolean {
        if (!authorized(authorization)) return false
        val now = nowMs()
        // 20ms frames arrive at 50 frames/s (0.05/ms); refill at 0.075/ms to absorb Wi-Fi jitter bursts
        budget = minOf(MAX_FRAME_BUDGET, budget + (now - budgetAt) * 0.075)
        budgetAt = now
        lastAudio = now
        if (budget < 1.0) return true
        budget -= 1.0
        while (!frames.offer(audio)) {
            frames.poll()
        }
        return true
    }

    private fun authorized(authorizationHeader: String?): Boolean =
        sender?.let { authorizationHeader == "Bearer $it" } == true

    private fun disconnectSender() {
        sender = null
        frames.clear()
        frames.offer(EMPTY_BYTES)
    }

    private fun readAsciiLine(input: InputStream, maxLength: Int): String? {
        val buffer = ByteArrayOutputStream(64)
        while (true) {
            val b = input.read()
            if (b < 0) return if (buffer.size() == 0) null else buffer.toString("ISO-8859-1")
            if (b == '\n'.code) {
                val bytes = buffer.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes[bytes.lastIndex] == '\r'.code.toByte()) {
                    bytes.size - 1
                } else {
                    bytes.size
                }
                return String(bytes, 0, len, Charsets.ISO_8859_1)
            }
            if (buffer.size() >= maxLength) return null
            buffer.write(b)
        }
    }

    private fun readFixedBody(headers: Map<String, String>, input: InputStream, maximum: Int): ByteArray? {
        val length = headers["content-length"]?.toIntOrNull() ?: return null
        if (length !in 1..maximum) return null
        return runCatching { ByteArray(length).also { DataInputStream(input).readFully(it) } }.getOrNull()
    }

    private fun writeHttpReply(output: OutputStream, reply: HttpReply, closeConnection: Boolean) {
        val header = buildString(320) {
            append("HTTP/1.1 ").append(reply.code).append(' ').append(reply.reason).append("\r\n")
            append("Content-Type: ").append(reply.mime).append("\r\n")
            append("Content-Length: ").append(reply.body.size).append("\r\n")
            append("Connection: ").append(if (closeConnection) "close" else "keep-alive").append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Content-Security-Policy: ").append(CSP_HEADER).append("\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            if (reply.location != null) {
                append("Location: ").append(reply.location).append("\r\n")
            }
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        if (reply.body.isNotEmpty()) output.write(reply.body)
        output.flush()
    }

    private fun replyToSetup(request: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        if (request.method != GET) return setupReply(Status.NOT_FOUND)
        return when (request.uri) {
            "/" -> setupResponse(Status.OK, "text/html; charset=utf-8", """
                <!doctype html><html lang="id"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
                <meta name="theme-color" content="#f5fbff">
                <title>Angin Screen · Sertifikat Mendengar</title>
                <link rel="stylesheet" href="/style.css">
                </head><body><main class="shell">
                <header class="topbar"><div class="brand"><span class="brand-dot" aria-hidden="true"></span><span>Angin Screen</span></div></header>
                <section class="hero">
                <h1>Sertifikat</h1>
                <p class="subtitle">Buka halaman ini di Safari pada jaringan lokal tepercaya agar browser mengizinkan mikrofon.</p>
                </section>
                <section class="panel-shell"><div class="panel-core setup-list">
                <a class="btn btn-primary setup-link" href="/angin-listen.mobileconfig">Unduh profil iPhone atau iPad</a>
                <p class="status">Setelah diizinkan di Safari, pasang profil di <strong>Pengaturan → Profil Diunduh</strong>, lalu aktifkan kepercayaan penuh untuk <strong>Angin Screen Listen</strong> di <strong>Pengaturan → Umum → Mengenai → Pengaturan Kepercayaan Sertifikat</strong>.</p>
                <p class="status"><a href="/angin-listen.cer">Unduh sertifikat Mac (.cer)</a> — tambahkan ke Akses Rantai Kunci dan percayai untuk SSL.</p>
                <p class="status"><a href="$address"><strong>Buka Mendengar</strong></a> lalu pindai QR HTTPS di TV atau masukkan PIN.</p>
                </div></section>
                </main></body></html>
            """.trimIndent())
            "/style.css" -> setupBytes(Status.OK, "text/css; charset=utf-8", styleBytes)
            "/angin-listen.mobileconfig" ->
                setupResponse(Status.OK, "application/x-apple-aspen-config", tls.mobileProfile)
            "/angin-listen.cer" ->
                setupBytes(Status.OK, "application/x-x509-ca-cert", tls.certificate)
                    .apply { addHeader("Content-Disposition", "attachment; filename=angin-listen.cer") }
            else -> setupReply(Status.NOT_FOUND)
        }
    }

    private fun randomToken(): String = Base64.toBase64String(ByteArray(24).also(random::nextBytes))
        .replace('+', '-')
        .replace('/', '_')
        .trimEnd('=')

    override fun close() {
        running = false
        setup?.stop()
        setup = null
        runCatching { secureSocket?.close() }
        secureSocket = null
        activeSockets.forEach { sock -> runCatching { sock.close() } }
        activeSockets.clear()
        executor?.shutdownNow()
        executor = null
        synchronized(lock) { disconnectSender() }
    }

    private fun setupReply(status: Status) = setupResponse(status, "text/plain", "")

    private fun setupResponse(status: Status, mime: String, text: String) =
        setupBytes(status, mime, text.toByteArray())

    private fun setupBytes(status: Status, mime: String, bytes: ByteArray) =
        NanoHTTPD.newFixedLengthResponse(status, mime, ByteArrayInputStream(bytes), bytes.size.toLong()).apply {
            setGzipEncoding(false)
            addHeader("Cache-Control", "no-store")
            addHeader("X-Content-Type-Options", "nosniff")
            addHeader("Content-Security-Policy", CSP_HEADER)
            addHeader("Referrer-Policy", "no-referrer")
        }

    private companion object {
        const val DEFAULT_HTTPS_PORT = 8787
        const val DEFAULT_SETUP_PORT = 8788
        const val SOCKET_TIMEOUT_MS = 15_000
        const val MAX_WS_PAYLOAD_BYTES = 1024
        const val MAX_FRAME_BUDGET = 32.0
        const val OPCODE_TEXT = 0x1
        const val OPCODE_BINARY = 0x2
        const val OPCODE_CLOSE = 0x8
        const val OPCODE_PING = 0x9
        const val OPCODE_PONG = 0xA
        const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        const val CSP_HEADER =
            "default-src 'self'; connect-src 'self' wss:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"
        val EMPTY_BYTES = ByteArray(0)
        fun nowMs(): Long = System.nanoTime() / 1_000_000L
    }
}
