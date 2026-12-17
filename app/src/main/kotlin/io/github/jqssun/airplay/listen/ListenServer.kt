package io.github.jqssun.airplay.listen

import android.content.res.AssetManager
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Method.DELETE
import fi.iki.elonen.NanoHTTPD.Method.GET
import fi.iki.elonen.NanoHTTPD.Method.POST
import fi.iki.elonen.NanoHTTPD.Response.Status
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import org.bouncycastle.util.encoders.Base64
import org.json.JSONObject

internal const val LISTEN_AUDIO_BYTES = 2560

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
    private val frames = ArrayBlockingQueue<ByteArray>(3)
    private val lock = Any()
    private var sender: String? = null
    private var lastAudio = 0L
    private var failedPins = 0
    private var pinWindow = nowMs()
    private var budget = 8.0
    private var budgetAt = 0L
    private var secure: NanoHTTPD? = null
    private var setup: NanoHTTPD? = null

    private val address: String
        get() = "https://$host:${checkNotNull(secure).listeningPort}/listen/"

    fun start(): ListenSession {
        val httpsServer = bindServer(preferredHttpsPort, secure = true) { replyToSecure(it) }
        secure = httpsServer
        val setupServer = try {
            bindServer(preferredSetupPort, secure = false) { replyToSetup(it) }
        } catch (failure: Exception) {
            httpsServer.stop()
            secure = null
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

    private fun bindServer(
        preferredPort: Int,
        secure: Boolean,
        handler: (NanoHTTPD.IHTTPSession) -> NanoHTTPD.Response,
    ): NanoHTTPD {
        val candidates = if (preferredPort != 0) intArrayOf(preferredPort, 0) else intArrayOf(0)
        var lastFailure: IOException? = null
        for (port in candidates) {
            val candidate = object : NanoHTTPD("0.0.0.0", port) {
                override fun serve(request: IHTTPSession): Response = handler(request)
                override fun useGzipWhenAccepted(r: Response): Boolean = false
            }
            if (secure) candidate.makeSecure(tls.socketFactory, tls.protocols)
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

    private fun replyToSecure(request: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        if (request.method == GET && (request.uri == "/" || request.uri == "/listen")) {
            return redirect("/listen/")
        }
        val asset = content[request.uri]
        if (request.method == GET && asset != null) return bytes(Status.OK, asset.mime, asset.bytes)
        if (request.headers["sec-fetch-site"] == "cross-site") return reply(Status.FORBIDDEN)

        return when {
            request.uri == "/listen/api/join" && request.method == POST -> {
                val input = readBody(request, 256) ?: return reply(Status.BAD_REQUEST)
                val pairing = runCatching { JSONObject(input.decodeToString()) }.getOrNull()
                    ?: return reply(Status.BAD_REQUEST)
                synchronized(lock) { join(pairing) }
            }
            request.uri == "/listen/api/sender" && request.method == DELETE -> synchronized(lock) {
                if (!authorized(request)) reply(Status.NOT_FOUND)
                else {
                    disconnectSender()
                    reply(Status.OK)
                }
            }
            request.uri == "/listen/api/sender" && request.method == POST -> {
                val audio = readBody(request, LISTEN_AUDIO_BYTES)
                if (audio == null || audio.size != LISTEN_AUDIO_BYTES) return reply(Status.BAD_REQUEST)
                synchronized(lock) { enqueueAudio(request, audio) }
            }
            else -> reply(Status.NOT_FOUND)
        }
    }

    private fun join(pairing: JSONObject): NanoHTTPD.Response {
        val givenPin = pairing.optString("pin")
        val givenCode = pairing.optString("code")
        if (givenCode != code) {
            val now = nowMs()
            if (now - pinWindow >= 60_000) {
                pinWindow = now
                failedPins = 0
            }
            if (failedPins >= 30) return reply(Status.TOO_MANY_REQUESTS)
            if (givenPin != pin) {
                failedPins++
                return reply(Status.NOT_FOUND)
            }
        }
        if (sender != null) return reply(Status.CONFLICT)
        val credential = randomToken()
        sender = credential
        lastAudio = nowMs()
        budgetAt = lastAudio
        budget = 8.0
        return response(Status.CREATED, "application/json", JSONObject().put("sender", credential).toString())
    }

    private fun enqueueAudio(request: NanoHTTPD.IHTTPSession, audio: ByteArray): NanoHTTPD.Response {
        if (!authorized(request)) return reply(Status.NOT_FOUND)
        val now = nowMs()
        budget = minOf(8.0, budget + (now - budgetAt) * 0.016)
        budgetAt = now
        if (budget < 1) return reply(Status.TOO_MANY_REQUESTS)
        budget--
        lastAudio = now
        while (!frames.offer(audio)) {
            frames.poll()
        }
        return reply(Status.OK)
    }

    private fun authorized(request: NanoHTTPD.IHTTPSession): Boolean =
        sender?.let { request.headers["authorization"] == "Bearer $it" } == true

    private fun disconnectSender() {
        sender = null
        frames.clear()
        frames.offer(ByteArray(0))
    }

    private fun readBody(request: NanoHTTPD.IHTTPSession, maximum: Int): ByteArray? {
        val length = request.headers["content-length"]?.toIntOrNull() ?: return null
        if (length !in 1..maximum) return null
        return runCatching { ByteArray(length).also { DataInputStream(request.inputStream).readFully(it) } }.getOrNull()
    }

    private fun replyToSetup(request: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        if (request.method != GET) return reply(Status.NOT_FOUND)
        return when (request.uri) {
            "/" -> response(Status.OK, "text/html; charset=utf-8", """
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
            "/style.css" -> bytes(Status.OK, "text/css; charset=utf-8", styleBytes)
            "/angin-listen.mobileconfig" ->
                response(Status.OK, "application/x-apple-aspen-config", tls.mobileProfile)
            "/angin-listen.cer" ->
                bytes(Status.OK, "application/x-x509-ca-cert", tls.certificate)
                    .apply { addHeader("Content-Disposition", "attachment; filename=angin-listen.cer") }
            else -> reply(Status.NOT_FOUND)
        }
    }

    private fun randomToken(): String = Base64.toBase64String(ByteArray(24).also(random::nextBytes))
        .replace('+', '-')
        .replace('/', '_')
        .trimEnd('=')

    override fun close() {
        setup?.stop()
        secure?.stop()
        setup = null
        secure = null
        synchronized(lock) { disconnectSender() }
    }

    private fun redirect(location: String) = reply(Status.REDIRECT).apply {
        addHeader("Location", location)
    }

    private fun reply(status: Status) = response(status, "text/plain", "")

    private fun response(status: Status, mime: String, text: String) = bytes(status, mime, text.toByteArray())

    private fun bytes(status: Status, mime: String, bytes: ByteArray) =
        NanoHTTPD.newFixedLengthResponse(status, mime, ByteArrayInputStream(bytes), bytes.size.toLong()).apply {
            setGzipEncoding(false)
            addHeader("Cache-Control", "no-store")
            addHeader("X-Content-Type-Options", "nosniff")
            addHeader("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
            addHeader("Referrer-Policy", "no-referrer")
        }

    private companion object {
        const val DEFAULT_HTTPS_PORT = 8787
        const val DEFAULT_SETUP_PORT = 8788
        const val SOCKET_TIMEOUT_MS = 15_000
        fun nowMs(): Long = System.nanoTime() / 1_000_000L
    }
}
