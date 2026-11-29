/*
 * Filename: TlsContexts.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.net.Socket
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedTrustManager

/** The only protocol version the channel speaks. */
internal const val TLS_PROTOCOL = "TLSv1.3"

/**
 * Trusts nothing but the certificate with the fingerprint it was given: a client that connects to a device it paired
 * with knows the fingerprint it expects, and the system's chain of authorities plays no part.
 */
private class PinnedTrust(private val fingerprint: String?) : X509ExtendedTrustManager() {
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        if (fingerprint != null && (chain.isEmpty() || fingerprintOf(chain[0]) != fingerprint)) {
            throw CertificateException("The certificate is not the one that was paired.")
        }
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) =
        checkServerTrusted(chain, authType)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
        checkServerTrusted(chain, authType)

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) = Unit

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) = Unit

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/**
 * Accepts any certificate a client shows, as long as it shows one: the server learns the fingerprint from the
 * handshake and decides by it who the caller is (a stranger may only pair).
 */
private object AnyClient : X509ExtendedTrustManager() {
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
        throw CertificateException("A server never trusts a server.")

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) =
        checkServerTrusted(chain, authType)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
        checkServerTrusted(chain, authType)

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) = Unit

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) = Unit

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

private fun contextOf(identity: DeviceIdentity, trust: TrustManager): SSLContext =
    SSLContext.getInstance(TLS_PROTOCOL).apply { init(identity.keyManagers(), arrayOf(trust), null) }

/** The context of the server: it shows the certificate of the device and asks the client for its own. */
internal fun serverContext(identity: DeviceIdentity): SSLContext = contextOf(identity, AnyClient)

/**
 * The context of a client that only talks to the device whose certificate has [expectedFingerprint]. With `null` it
 * accepts any certificate: only for pairing with a typed code, where the proof of the secret ties it to the device.
 */
internal fun clientContext(identity: DeviceIdentity, expectedFingerprint: String?): SSLContext =
    contextOf(identity, PinnedTrust(expectedFingerprint))
