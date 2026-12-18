package app.pwhs.universalinstaller.transfer

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager
import java.net.Socket
import java.security.Principal

private const val ALIAS = "pureapps-receive-session"
private fun fingerprint(cert: X509Certificate) =
    MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) }

// Rotate the TV identity for every receive session. Only this entry is available to TLS.
internal fun receiverTls(): Pair<SSLContext, String> {
    val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
        // Android TLS passes the precomputed handshake digest to the EC signer.
        .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
        .build()
    val key = KeyPairGenerator.getInstance("EC", "AndroidKeyStore").apply { initialize(spec) }.generateKeyPair()
    val cert = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getCertificate(ALIAS) as X509Certificate
    val manager = object : X509ExtendedKeyManager() {
        override fun getPrivateKey(alias: String): PrivateKey? = key.private.takeIf { alias == ALIAS }
        override fun getCertificateChain(alias: String) = arrayOf(cert).takeIf { alias == ALIAS }
        override fun chooseServerAlias(type: String, issuers: Array<out Principal>?, socket: Socket?) = ALIAS.takeIf { type == "EC" }
        override fun getServerAliases(type: String, issuers: Array<out Principal>?) = arrayOf(ALIAS).takeIf { type == "EC" }
        override fun getClientAliases(type: String, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    }
    return SSLContext.getInstance("TLS").apply { init(arrayOf(manager), null, null) } to fingerprint(cert)
}

internal fun senderTls(pin: String): SSLContext {
    require(pin.matches(Regex("[a-f0-9]{12}|[a-f0-9]{64}")))
    val trust = object : X509TrustManager {
        override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) =
            throw CertificateException("Unexpected client")
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
            if (chain.isEmpty() || !fingerprint(chain.first()).startsWith(pin)) throw CertificateException("Different TV")
        }
    }
    return SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
}
