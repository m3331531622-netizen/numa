package com.numa.study.ui

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.*
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.*

internal fun encode(bytes: ByteArray): String =
    Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)

internal fun randomToken(): String = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })

private fun fingerprint(cert: X509Certificate) =
    encode(MessageDigest.getInstance("SHA-256").digest(cert.encoded))

internal class PeerTls {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val alias = "numa-lan-tls-v2"
    val pin: String
    val server: SSLServerSocketFactory

    init {
        if (!store.containsAlias(alias)) {
            val generator = KeyPairGenerator.getInstance("EC", "AndroidKeyStore")
            generator.initialize(KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1"))
                // Conscrypt passes the negotiated TLS transcript digest to NONEwithECDSA.
                .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_NONE)
                .setCertificateNotAfter(Date(System.currentTimeMillis() + 3650L * 86400000))
                .build())
            generator.generateKeyPair()
        }
        pin = fingerprint(store.getCertificate(alias) as X509Certificate)
        val key = store.getKey(alias, null) as PrivateKey
        val cert = store.getCertificate(alias) as X509Certificate
        val identity = object : X509ExtendedKeyManager() {
            override fun chooseServerAlias(type: String, issuers: Array<out Principal>?, socket: java.net.Socket?) =
                if (type == "EC") alias else null
            override fun chooseEngineServerAlias(type: String, issuers: Array<out Principal>?, engine: SSLEngine?) =
                if (type == "EC") alias else null
            override fun getPrivateKey(name: String?) = if (name == alias) key else null
            override fun getCertificateChain(name: String?) = if (name == alias) arrayOf(cert) else null
            override fun getServerAliases(type: String?, issuers: Array<out Principal>?) =
                if (type == "EC") arrayOf(alias) else null
            override fun getClientAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
            override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: java.net.Socket?): String? = null
        }
        server = SSLContext.getInstance("TLS").apply { init(arrayOf(identity), null, null) }.serverSocketFactory
    }
}

internal fun pinnedClient(pin: String): SSLSocketFactory {
    val trust = object : X509TrustManager {
        override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            throw CertificateException("Client certificates unsupported")
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            if (chain.isEmpty() || fingerprint(chain[0]) != pin) throw CertificateException("Device mismatch")
            chain[0].checkValidity()
        }
    }
    return SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }.socketFactory
}
