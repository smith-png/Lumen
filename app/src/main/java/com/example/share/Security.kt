package com.example.share

import android.annotation.SuppressLint
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

private const val KEY_ALIAS = "lumen_share"

internal fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

internal fun randomText(length: Int): String {
    val letters = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789"
    val random = SecureRandom()
    return String(CharArray(length) { letters[random.nextInt(letters.length)] })
}

/** A fresh self-signed certificate for one receive session, plus its fingerprint. */
internal fun serverIdentity(): Pair<SSLContext, String> {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    store.deleteEntry(KEY_ALIAS)
    KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
        initialize(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(
                    KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512,
                )
                .build(),
        )
        generateKeyPair()
    }
    val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
    keys.init(store, null)
    val context = SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
    val print = MessageDigest.getInstance("SHA-256").digest(store.getCertificate(KEY_ALIAS).encoded).hex()
    return context to print
}

/** Trusts exactly the certificate whose fingerprint was in the QR code, and nothing else. */
internal fun pinnedContext(fingerprint: String): SSLContext {
    @SuppressLint("CustomX509TrustManager")
    val trust = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            throw CertificateException("Not used")
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            val leaf = chain?.firstOrNull() ?: throw CertificateException("No certificate")
            val print = MessageDigest.getInstance("SHA-256").digest(leaf.encoded).hex()
            if (print != fingerprint) throw CertificateException("Certificate does not match the code")
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
    return SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
}
