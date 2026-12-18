package io.github.ahyaniayas.anginscreen.listen

import java.io.ByteArrayInputStream
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.nio.ByteBuffer
import java.nio.file.Files
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenServerTest {

    @Test
    fun `persists root CA, validates mobileconfig, and streams 20ms PCM over trusted TLS WebSocket`() {
        val tempDir = Files.createTempDirectory("listen-test").toFile()
        try {
            val storeFile = File(tempDir, "listen-ca.p12")
            val firstTls = ListenTls(storeFile, "127.0.0.1")
            val secondTls = ListenTls(storeFile, "127.0.0.1")
            assertArrayEquals("Root CA must persist across restarts", firstTls.certificate, secondTls.certificate)
            assertTrue(secondTls.isValidFor("127.0.0.1"))
            assertEquals(640, LISTEN_AUDIO_BYTES)

            val profileFile = File(tempDir, "angin-listen.mobileconfig")
            profileFile.writeText(secondTls.mobileProfile)
            if (File("/usr/bin/plutil").canExecute()) {
                val proc = ProcessBuilder("/usr/bin/plutil", "-lint", profileFile.absolutePath).start()
                assertEquals("mobileconfig must be valid Apple plist", 0, proc.waitFor())
            }

            val repoListenDir = File("../listen").takeIf { it.isDirectory } ?: File("listen")
            ListenServer(
                host = "127.0.0.1",
                openAsset = { name -> File(repoListenDir, name).readBytes() },
                tls = secondTls,
                preferredHttpsPort = 0,
                preferredSetupPort = 0,
            ).use { server ->
                val session = server.start()
                val plainClient = HttpClient.newHttpClient()

                val setupHtml = plainClient.send(
                    HttpRequest.newBuilder(URI.create(session.setupAddress)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(),
                )
                assertEquals(200, setupHtml.statusCode())
                assertTrue(setupHtml.body().contains("/angin-listen.mobileconfig"))

                val certResp = plainClient.send(
                    HttpRequest.newBuilder(URI.create("${session.setupAddress}angin-listen.cer")).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray(),
                )
                assertEquals(200, certResp.statusCode())
                assertArrayEquals(secondTls.certificate, certResp.body())

                // Build an HTTPS/WSS client that ONLY trusts the downloaded TV root certificate (verifying IP SAN 127.0.0.1)
                val caCert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(certResp.body())) as X509Certificate
                val trustStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                    load(null, null)
                    setCertificateEntry("angin-ca", caCert)
                }
                val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
                    init(trustStore)
                }
                val sslContext = SSLContext.getInstance("TLS").apply {
                    init(null, tmf.trustManagers, null)
                }
                val httpsClient = HttpClient.newBuilder()
                    .sslContext(sslContext)
                    .version(HttpClient.Version.HTTP_1_1)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build()

                // Verify root redirect -> /listen/ and CSP allows wss:
                val rootUri = URI.create(session.address).resolve("/")
                val indexResp = httpsClient.send(
                    HttpRequest.newBuilder(rootUri).GET().build(),
                    HttpResponse.BodyHandlers.ofString(),
                )
                assertEquals(200, indexResp.statusCode())
                assertTrue(indexResp.body().contains("Mulai bicara"))
                assertTrue(
                    indexResp.headers().firstValue("content-security-policy").orElse("").contains("wss:")
                )

                // Wrong PIN -> 404
                val wrongPin = if (session.pin == "000000") "111111" else "000000"
                val badJoin = httpsClient.send(
                    HttpRequest.newBuilder(URI.create("${session.address}api/join"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(JSONObject().put("pin", wrongPin).toString()))
                        .build(),
                    HttpResponse.BodyHandlers.ofString(),
                )
                assertEquals(404, badJoin.statusCode())

                // Join with valid PIN -> 201
                val joinResp = httpsClient.send(
                    HttpRequest.newBuilder(URI.create("${session.address}api/join"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(JSONObject().put("pin", session.pin).toString()))
                        .build(),
                    HttpResponse.BodyHandlers.ofString(),
                )
                assertEquals(201, joinResp.statusCode())
                val senderToken = JSONObject(joinResp.body()).getString("sender")

                // Second concurrent join -> 409 Conflict
                val conflictResp = httpsClient.send(
                    HttpRequest.newBuilder(URI.create("${session.address}api/join"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(JSONObject().put("pin", session.pin).toString()))
                        .build(),
                    HttpResponse.BodyHandlers.ofString(),
                )
                assertEquals(409, conflictResp.statusCode())

                // Stream 20ms (640-byte) PCM frames over binary WebSocket (wss://)
                val pongFuture = CompletableFuture<ByteArray>()
                val closedFuture = CompletableFuture<Int>()
                val wsUri = URI.create(session.address.replaceFirst("https://", "wss://") + "api/ws")
                val ws = httpsClient.newWebSocketBuilder()
                    .buildAsync(wsUri, object : WebSocket.Listener {
                        override fun onPong(webSocket: WebSocket, message: ByteBuffer): CompletionStage<*>? {
                            val bytes = ByteArray(message.remaining())
                            message.get(bytes)
                            pongFuture.complete(bytes)
                            webSocket.request(1)
                            return null
                        }

                        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
                            closedFuture.complete(statusCode)
                            return null
                        }
                    })
                    .get(5, TimeUnit.SECONDS)

                ws.sendText("Bearer $senderToken", true).get(5, TimeUnit.SECONDS)
                ws.sendPing(ByteBuffer.wrap(byteArrayOf(7, 8, 9))).get(5, TimeUnit.SECONDS)
                assertArrayEquals(byteArrayOf(7, 8, 9), pongFuture.get(5, TimeUnit.SECONDS))

                for (i in 1..10) {
                    val pcm = ByteArray(LISTEN_AUDIO_BYTES) { (i + it).toByte() }
                    ws.sendBinary(ByteBuffer.wrap(pcm), true).get(5, TimeUnit.SECONDS)
                    val received = server.nextFrame()
                    assertNotNull(received)
                    assertArrayEquals(pcm, received)
                }

                // Close WebSocket -> server delivers empty sentinel frame and frees sender slot
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS)
                val sentinel = server.nextFrame()
                assertNotNull(sentinel)
                assertEquals(0, sentinel!!.size)

                // Rejoin using QR pairing #code=...
                val qrCode = session.pairingUrl.substringAfter("#code=")
                val qrJoin = httpsClient.send(
                    HttpRequest.newBuilder(URI.create("${session.address}api/join"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(JSONObject().put("code", qrCode).toString()))
                        .build(),
                    HttpResponse.BodyHandlers.ofString(),
                )
                assertEquals(201, qrJoin.statusCode())
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
