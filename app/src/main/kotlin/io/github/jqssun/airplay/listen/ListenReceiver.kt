package io.github.jqssun.airplay.listen

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.DataInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class ListenSession(val address: String, val pin: String, val pairingUrl: String)

internal sealed interface ListenState {
    data object Idle : ListenState
    data object Connecting : ListenState
    data object InvalidAddress : ListenState
    data object Unavailable : ListenState
    data object Ended : ListenState
    data class Ready(val session: ListenSession, val receiving: Boolean = false) : ListenState
}

internal class ListenReceiver(private val scope: CoroutineScope) {
    private val status = MutableStateFlow<ListenState>(ListenState.Idle)
    val state = status.asStateFlow()
    private var job: Job? = null

    fun start(address: String): String? {
        if (job?.isActive == true) return null
        val origin = parseOrigin(address)
        if (origin == null) {
            status.value = ListenState.InvalidAddress
            return null
        }

        status.value = ListenState.Connecting
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) { receive(origin) }
                status.value = ListenState.Ended
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status.value = ListenState.Unavailable
            }
        }
        return origin
    }

    fun stop() {
        job?.cancel()
        job = null
        status.value = ListenState.Idle
    }

    private suspend fun receive(origin: String) {
        val address = "$origin/listen/"
        val registration = connection("${address}api/session", "POST")
        val data = try {
            requireStatus(registration, 201)
            registration.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally {
            registration.disconnect()
        }
        val receiver = data.getString("receiver")
        val receiverAddress = "${address}api/receiver"
        try {
            val pin = data.getString("pin")
            val code = data.getString("code")
            require(pin.matches(Regex("[0-9]{6}")) && code.matches(Regex("[A-Za-z0-9_-]{32}")))
            val session = ListenSession(address, pin, "$address#code=$code")
            currentCoroutineContext().ensureActive()
            val stream = connection(receiverAddress, "GET", receiver)
            try {
                requireStatus(stream, 200)
                withContext(Dispatchers.Main) { status.value = ListenState.Ready(session) }
                DataInputStream(stream.inputStream.buffered()).use { play(it, session) }
            } finally {
                stream.disconnect()
            }
        } finally {
            runCatching {
                val close = connection(receiverAddress, "DELETE", receiver)
                try {
                    close.responseCode
                } finally {
                    close.disconnect()
                }
            }
        }
    }

    private suspend fun play(input: DataInputStream, session: ListenSession) {
        val audio = ByteArray(CHUNK_BYTES)
        val buffer = ByteBuffer.wrap(audio)
        var output: AudioTrack? = null
        try {
            while (true) {
                val marker = input.read()
                if (marker == -1) return
                val length = (marker shl 8) or input.readUnsignedByte()
                currentCoroutineContext().ensureActive()
                when (length) {
                    0 -> Unit
                    1 -> {
                        output?.release()
                        output = null
                        withContext(Dispatchers.Main) { status.value = ListenState.Ready(session) }
                    }
                    CHUNK_BYTES -> {
                        input.readFully(audio)
                        currentCoroutineContext().ensureActive()
                        val track = output ?: newAudioTrack().also {
                            output = it
                            it.play()
                            withContext(Dispatchers.Main) { status.value = ListenState.Ready(session, receiving = true) }
                        }
                        buffer.rewind()
                        while (buffer.hasRemaining()) {
                            currentCoroutineContext().ensureActive()
                            if (track.write(buffer, buffer.remaining(), AudioTrack.WRITE_BLOCKING) <= 0) {
                                throw IOException("Listen audio output stopped")
                            }
                        }
                    }
                    else -> throw IOException("Invalid Listen audio frame")
                }
            }
        } finally {
            output?.release()
        }
    }

    private fun newAudioTrack(): AudioTrack {
        val channels = AudioFormat.CHANNEL_OUT_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioTrack.getMinBufferSize(SAMPLE_RATE, channels, encoding)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build())
            .setAudioFormat(AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(channels)
                .setEncoding(encoding)
                .build())
            .setBufferSizeInBytes(maxOf(minimum, CHUNK_BYTES))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun connection(address: String, method: String, token: String? = null): HttpURLConnection =
        (URI(address).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 5_000
            readTimeout = 8_000
            instanceFollowRedirects = false
            token?.let { setRequestProperty("Authorization", "Bearer $it") }
        }

    private fun requireStatus(connection: HttpURLConnection, expected: Int) {
        if (connection.responseCode != expected) throw IOException("Listen server rejected request")
    }

    private fun parseOrigin(address: String): String? = runCatching {
        val uri = URI(address.trim())
        val host = uri.host?.lowercase() ?: return null
        val allowedScheme = uri.scheme == "https" || (uri.scheme == "http" && host in setOf("localhost", "127.0.0.1"))
        if (!allowedScheme || uri.userInfo != null || uri.query != null || uri.fragment != null ||
            uri.path !in setOf("", "/", "/listen", "/listen/") || uri.port !in -1..65535 || uri.port == 0
        ) return null
        URI(uri.scheme, null, host, uri.port, null, null, null).toASCIIString()
    }.getOrNull()

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_BYTES = 2560
    }
}
