/*
 * Filename: DeviceIdentity.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.sync.Identity
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import javax.net.ssl.KeyManager
import javax.net.ssl.KeyManagerFactory

private const val DAY_MS = 86_400_000L
private const val VALID_YEARS = 10
private const val SERIAL_BITS = 64
private val KEYSTORE_PASSWORD = "mind-sync".toCharArray()

/** The SHA-256 of the certificate, lowercase hexadecimal: the fingerprint that devices pin. */
fun fingerprintOf(certificate: X509Certificate): String =
    java.security.MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
        .joinToString("") { "%02x".format(it) }

/**
 * Who this device is on the network: a random id, a self-signed certificate and its key. They are made once and
 * kept in `<dataDir>/sync/`; the files are readable by the owner only. The device id is the name in the certificate.
 */
class DeviceIdentity private constructor(
    override val deviceId: String,
    override val name: String,
    private val key: PrivateKey,
    val certificate: X509Certificate,
) : Identity {
    override val fingerprint: String = fingerprintOf(certificate)

    /** The key and certificate, ready for an `SSLContext`. */
    fun keyManagers(): Array<KeyManager> {
        val store = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry("device", key, KEYSTORE_PASSWORD, arrayOf(certificate))
        }
        return KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(store, KEYSTORE_PASSWORD) }
            .keyManagers
    }

    /** The same device under another display name. */
    fun renamed(newName: String) = DeviceIdentity(deviceId, newName, key, certificate)

    companion object {
        /** Reads the identity of the data folder, or makes it the first time. */
        fun loadOrCreate(dataDir: String, name: String, ids: IdSource, nowMs: () -> Long): DeviceIdentity {
            val folder = File(dataDir, "sync").also { it.mkdirs() }
            val keyFile = File(folder, "identity.key")
            val certFile = File(folder, "identity.crt")
            if (!keyFile.isFile || !certFile.isFile) create(keyFile, certFile, ids.newId(), nowMs())
            val certificate = certFile.inputStream().use {
                CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
            }
            val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
            val deviceId = certificate.subjectX500Principal.name.removePrefix("CN=")
            return DeviceIdentity(deviceId, name, key, certificate)
        }

        private fun create(keyFile: File, certFile: File, deviceId: String, nowMs: Long) {
            val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
                .generateKeyPair()
            val subject = X500Name("CN=$deviceId")
            val builder = JcaX509v3CertificateBuilder(
                subject,
                BigInteger(SERIAL_BITS, SecureRandom()),
                Date(nowMs - DAY_MS),
                Date(nowMs + VALID_YEARS * 365 * DAY_MS),
                subject,
                pair.public,
            )
            val signer = JcaContentSignerBuilder("SHA256withECDSA").build(pair.private)
            val certificate = JcaX509CertificateConverter().getCertificate(builder.build(signer))
            writePrivate(keyFile, pair.private.encoded)
            writePrivate(certFile, certificate.encoded)
        }

        private fun writePrivate(file: File, bytes: ByteArray) {
            file.writeBytes(bytes)
            file.setReadable(false, false)
            file.setWritable(false, false)
            file.setReadable(true, true)
            file.setWritable(true, true)
        }
    }
}
