package io.github.ahyaniayas.anginscreen.listen

import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import java.util.UUID
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.util.encoders.Base64

internal class ListenTls(storeFile: File, val host: String) {
    private val password = "angin".toCharArray()
    private val rootName = X500Name("CN=Angin Screen Listen")
    private val extensions = JcaX509ExtensionUtils()
    private val now = System.currentTimeMillis()
    private val root = loadRoot(storeFile)
    private val leafKeys = newKeys()
    private val leaf = leafCertificate(host)

    val socketFactory = SSLContext.getInstance("TLS").apply {
        val identities = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, password)
            setKeyEntry("listen", leafKeys.private, password, arrayOf(leaf, root.certificate))
        }
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(identities, password)
        }
        init(managers.keyManagers, null, null)
    }.serverSocketFactory

    val protocols: Array<String> = socketFactory.createServerSocket().use { socket ->
        val supported = (socket as SSLServerSocket).supportedProtocols
        supported.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
            .ifEmpty { arrayOf("TLSv1.2") }
    }

    val certificate: ByteArray get() = root.certificate.encoded

    val mobileProfile: String get() {
        val rootId = UUID.nameUUIDFromBytes(certificate)
        val profileId = UUID.nameUUIDFromBytes("angin-listen-$rootId".toByteArray())
        val data = Base64.toBase64String(certificate)
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            <plist version="1.0"><dict>
            <key>PayloadType</key><string>Configuration</string>
            <key>PayloadIdentifier</key><string>io.github.ahyaniayas.anginscreen.listen.$rootId</string>
            <key>PayloadUUID</key><string>$profileId</string>
            <key>PayloadVersion</key><integer>1</integer>
            <key>PayloadDisplayName</key><string>Angin Screen Listen</string>
            <key>PayloadDescription</key><string>Mempercayai koneksi HTTPS lokal ke Angin Screen Listen di jaringan Wi-Fi yang sama.</string>
            <key>PayloadContent</key><array><dict>
            <key>PayloadType</key><string>com.apple.security.root</string>
            <key>PayloadIdentifier</key><string>io.github.ahyaniayas.anginscreen.listen.ca.$rootId</string>
            <key>PayloadUUID</key><string>$rootId</string>
            <key>PayloadVersion</key><integer>1</integer>
            <key>PayloadDisplayName</key><string>Angin Screen Listen</string>
            <key>PayloadCertificateFileName</key><string>angin-listen.cer</string>
            <key>PayloadContent</key><data>$data</data>
            </dict></array>
            </dict></plist>
        """.trimIndent()
    }

    fun isValidFor(address: String): Boolean =
        host == address && runCatching { leaf.checkValidity(Date(System.currentTimeMillis() + DAY)) }.isSuccess

    private data class Identity(val key: PrivateKey, val certificate: X509Certificate)

    private fun loadRoot(storeFile: File): Identity = synchronized(rootLock) {
        val keyStore = KeyStore.getInstance("PKCS12")
        val existing = runCatching {
            storeFile.inputStream().use { keyStore.load(it, password) }
            val cert = keyStore.getCertificate("root") as X509Certificate
            cert.checkValidity(Date(now + 32 * DAY))
            Identity(keyStore.getKey("root", password) as PrivateKey, cert)
        }.getOrNull()
        if (existing != null) return existing

        val keys = newKeys()
        val certificate = builder(rootName, rootName, keys, 3650).apply {
            addExtension(Extension.basicConstraints, true, BasicConstraints(true))
            addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign))
            addExtension(Extension.subjectKeyIdentifier, false, extensions.createSubjectKeyIdentifier(keys.public))
        }.signedWith(keys.private)
        keyStore.load(null, password)
        keyStore.setKeyEntry("root", keys.private, password, arrayOf(certificate))
        storeFile.parentFile?.mkdirs()
        val temp = File(storeFile.parentFile, "${storeFile.name}.tmp")
        temp.outputStream().use { output ->
            keyStore.store(output, password)
            output.fd.sync()
        }
        if (!temp.renameTo(storeFile)) {
            temp.copyTo(storeFile, overwrite = true)
            temp.delete()
        }
        return Identity(keys.private, certificate)
    }

    private fun leafCertificate(host: String): X509Certificate =
        builder(rootName, X500Name("CN=$host"), leafKeys, 30).apply {
            addExtension(Extension.basicConstraints, true, BasicConstraints(false))
            addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.digitalSignature or KeyUsage.keyEncipherment))
            addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))
            addExtension(Extension.subjectKeyIdentifier, false, extensions.createSubjectKeyIdentifier(leafKeys.public))
            addExtension(Extension.authorityKeyIdentifier, false, extensions.createAuthorityKeyIdentifier(root.certificate))
            addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.iPAddress, host)))
        }.signedWith(root.key)

    private fun builder(issuer: X500Name, subject: X500Name, keys: KeyPair, days: Int) =
        JcaX509v3CertificateBuilder(
            issuer, BigInteger(128, SecureRandom()).setBit(127),
            Date(now - DAY), Date(now + days * DAY), subject, keys.public,
        )

    private fun JcaX509v3CertificateBuilder.signedWith(key: PrivateKey): X509Certificate =
        JcaX509CertificateConverter().getCertificate(build(JcaContentSignerBuilder("SHA256withRSA").build(key)))

    private fun newKeys() = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private companion object {
        const val DAY = 86_400_000L
        val rootLock = Any()
    }
}
