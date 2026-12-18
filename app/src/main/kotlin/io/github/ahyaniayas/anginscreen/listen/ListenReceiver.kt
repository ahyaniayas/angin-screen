package io.github.ahyaniayas.anginscreen.listen

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.ConnectivityManager
import android.os.SystemClock
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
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
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

internal data class ListenSession(
    val address: String,
    val pin: String,
    val pairingUrl: String,
    val setupAddress: String,
)

internal sealed interface ListenState {
    data object Idle : ListenState
    data object Connecting : ListenState
    data object NoNetwork : ListenState
    data object Unavailable : ListenState
    data object Ended : ListenState
    data class Ready(val session: ListenSession, val receiving: Boolean = false) : ListenState
}

internal class ListenReceiver(private val context: Context, private val scope: CoroutineScope) {
    private val status = MutableStateFlow<ListenState>(ListenState.Idle)
    val state = status.asStateFlow()
    private var job: Job? = null
    private var cachedTls: ListenTls? = null

    fun start() {
        if (job?.isActive == true) return
        status.value = ListenState.Connecting
        job = scope.launch {
            try {
                val started = withContext(Dispatchers.IO) {
                    val host = localAddress() ?: return@withContext false
                    val tls = cachedTls?.takeIf { it.isValidFor(host) }
                        ?: ListenTls(context.noBackupFilesDir.resolve("listen-ca.p12"), host).also { cachedTls = it }
                    currentCoroutineContext().ensureActive()
                    ListenServer(host, context.assets, tls).use { server ->
                        val session = server.start()
                        withContext(Dispatchers.Main) { status.value = ListenState.Ready(session) }
                        play(server, session)
                    }
                    true
                }
                status.value = if (started) ListenState.Ended else ListenState.NoNetwork
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                android.util.Log.w("ListenReceiver", "Could not start or play Listen audio", failure)
                status.value = ListenState.Unavailable
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        status.value = ListenState.Idle
    }

    private fun localAddress(): String? {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val active = manager?.getLinkProperties(manager.activeNetwork)
        return active?.linkAddresses?.map { it.address }?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { it.isSiteLocalAddress }?.hostAddress
            ?: NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }?.hostAddress
    }

    private suspend fun play(server: ListenServer, session: ListenSession) {
        val expires = SystemClock.elapsedRealtime() + 30 * 60_000
        var output: AudioTrack? = null
        try {
            while (SystemClock.elapsedRealtime() < expires) {
                val audio = runInterruptible { server.nextFrame() } ?: continue
                currentCoroutineContext().ensureActive()
                if (audio.isEmpty()) {
                    output?.release()
                    output = null
                    withContext(Dispatchers.Main) { status.value = ListenState.Ready(session) }
                    continue
                }
                val track = output ?: newAudioTrack().also {
                    output = it
                    it.play()
                    withContext(Dispatchers.Main) { status.value = ListenState.Ready(session, receiving = true) }
                }
                val buffer = ByteBuffer.wrap(audio)
                while (buffer.hasRemaining()) {
                    currentCoroutineContext().ensureActive()
                    if (track.write(buffer, buffer.remaining(), AudioTrack.WRITE_BLOCKING) <= 0) {
                        throw IOException("Listen audio output stopped")
                    }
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
        val bufferBytes = maxOf(minimum, LISTEN_AUDIO_BYTES * 2)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(channels)
            .setEncoding(encoding)
            .build()

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            runCatching {
                return AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build()
            }
        }
        return AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
    }
}
