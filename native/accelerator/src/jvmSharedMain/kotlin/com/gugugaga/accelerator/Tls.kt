package com.gugugaga.accelerator

import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager









internal fun trustManagerWithExtraCa(pem: List<String>): X509TrustManager? {
    if (pem.isEmpty()) return null
    val factory = CertificateFactory.getInstance("X.509")
    val extra = ArrayList<X509Certificate>()
    for (p in pem) {
        val parsed = try {
            factory.generateCertificates(ByteArrayInputStream(p.toByteArray(Charsets.US_ASCII))).filterIsInstance<X509Certificate>()
        } catch (e: Exception) {
            throw AccelException(AccelErrorCode.Internal, "tlsCa: not a PEM certificate", cause = e)
        }
        if (parsed.isEmpty()) throw AccelException(AccelErrorCode.Internal, "tlsCa: no certificate found in the PEM text")
        extra.addAll(parsed)
    }
    val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null, null)
        extra.forEachIndexed { i, c -> setCertificateEntry("gugu-extra-ca-$i", c) }
    }
    val system = x509(TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }.trustManagers)
    val added = x509(TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }.trustManagers)
    return object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = system.checkClientTrusted(chain, authType)

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            try {
                system.checkServerTrusted(chain, authType)
            } catch (first: CertificateException) {
                try {
                    added.checkServerTrusted(chain, authType)
                } catch (_: CertificateException) {
                    throw first
                }
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers + added.acceptedIssuers
    }
}

private fun x509(all: Array<TrustManager>): X509TrustManager =
    all.filterIsInstance<X509TrustManager>().firstOrNull() ?: throw AccelException(AccelErrorCode.Internal, "no X509 trust manager on this platform")
